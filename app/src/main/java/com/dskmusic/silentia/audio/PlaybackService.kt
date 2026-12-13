package com.dskmusic.silentia.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.dskmusic.silentia.MainActivity
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp

/**
 * Reproducción en primer plano: mantiene vivo el proceso con la pantalla apagada, muestra los
 * controles en la notificación/pantalla de bloqueo, respeta el foco de audio (llamadas y otras
 * apps) y pausa si se desconectan los auriculares. El temporizador y el fundido de salida
 * viven en el bucle de síntesis.
 */
class PlaybackService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var naturalEnd = false
    private var thread: Thread? = null
    private var track: AudioTrack? = null
    private var lock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeOnGain = false
    private var noisyRegistered = false

    @Volatile private var totalLimitFrames = 0L
    @Volatile private var fadeInFrames = 0L
    @Volatile private var fadeOutFrames = 0L
    @Volatile private var sleepRampActive = false
    private var startElapsedMs = 0L
    private var statsDone = true
    private var highSinceFrame = -1L
    private var highWarned = false
    private var lastNotifAt = 0L
    private var lastRemainingShown = -2

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { pauseInternal(fromFocus = false) }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                AudioController.mixer.ducked = false
                if (resumeOnGain && AudioController.state.value == PlayState.PAUSED) resumePlay()
                else updateSession()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> AudioController.mixer.ducked = true
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { AudioController.mixer.ducked = false; pauseInternal(fromFocus = true) }
            AudioManager.AUDIOFOCUS_LOSS -> pauseInternal(fromFocus = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        // Sin MediaSession: android.media.session.MediaSession ya no está en los stubs de API 36;
        // los controles de la notificación bastan para la pantalla de bloqueo.
    }

    override fun onDestroy() {
        running = false; paused = false
        if (noisyRegistered) { runCatching { unregisterReceiver(noisyReceiver) }; noisyRegistered = false }
        runCatching { thread?.join(800) }
        thread = null
        releaseTrack()
        abandonFocus()
        releaseLock()
        AudioController.state.value = PlayState.STOPPED
        AudioController.remainingSec.intValue = -1
        super.onDestroy()
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            ACTION_PAUSE -> pauseInternal(fromFocus = false)
            ACTION_STOP -> { stopPlayback(); return START_NOT_STICKY }
            ACTION_PLAY -> if (thread != null && running) resumePlay() else startPlayback()
            else -> if (i == null) { stopSelf(); return START_NOT_STICKY }
        }
        return START_NOT_STICKY
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PLAYER, getString(R.string.notif_ch_player), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_REMINDER, getString(R.string.notif_ch_reminder), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun timerConfig(): Triple<Long, Long, Boolean> {
        val p = SilentiaApp.prefs
        val totalSec = when (val m = p.timerMin) {
            -2 -> 45 * 60L                       // hasta que me duerma: 45 min de rampa a silencio
            else -> if (m > 0) m * 60L else 0L
        }
        val fadeOut = if (totalSec > 0) p.fadeOutSec.coerceIn(0, 600).toLong() else 0L
        return Triple(totalSec * SAMPLE_RATE, fadeOut * SAMPLE_RATE, p.timerMin == -2)
    }

    private fun requestFocus() {
        val am = getSystemService(AudioManager::class.java) ?: return
        if (focusRequest == null) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(focusListener, android.os.Handler(android.os.Looper.getMainLooper()))
                .setAcceptsDelayedFocusGain(true)
                .build()
        }
        runCatching { am.requestAudioFocus(focusRequest!!) }
    }

    private fun abandonFocus() {
        runCatching { focusRequest?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) } }
    }

    private fun acquireLock() {
        if (lock == null) {
            lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "silentia:play").apply { setReferenceCounted(false) }
        }
        val (total, _, _) = timerConfig()
        val timeoutMs = if (total > 0) total * 1000 / SAMPLE_RATE + 120_000 else 8L * 60 * 60 * 1000
        runCatching { lock?.acquire(timeoutMs) }
    }

    private fun releaseLock() { runCatching { if (lock?.isHeld == true) lock?.release() } }

    private fun releaseTrack() {
        track?.let { runCatching { it.pause(); it.flush() }; runCatching { it.release() } }
        track = null
    }

    private fun buildTrack(): AudioTrack? {
        val ch = AudioFormat.CHANNEL_OUT_STEREO
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, ch, AudioFormat.ENCODING_PCM_16BIT)
        return try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SAMPLE_RATE).setChannelMask(ch).build())
                .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE * 4)) // ~1 s de margen contra underruns
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) { Log.e("Silentia", "track", e); null }
    }

    private fun startPlayback() {
        requestFocus()
        val (total, fadeOut, ramp) = timerConfig()
        totalLimitFrames = total; fadeOutFrames = fadeOut; sleepRampActive = ramp
        fadeInFrames = (SilentiaApp.prefs.fadeInSec.coerceIn(1f, 5f) * SAMPLE_RATE).toLong()
        AudioController.mixer.reset()
        AudioController.mixer.breathLevel = 1f
        AudioController.sleepRamp.value = ramp
        startElapsedMs = SystemClock.elapsedRealtime()
        statsDone = false; highWarned = false; highSinceFrame = -1; lastRemainingShown = -2
        if (!noisyRegistered) {
            runCatching { registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)) }
            noisyRegistered = true
        }
        acquireLock()
        val t = buildTrack() ?: run {
            AudioController.notice.value = getString(R.string.err_generic)
            stopSelf(); return
        }
        track = t; running = true; paused = false; naturalEnd = false
        AudioController.state.value = PlayState.PLAYING
        val n = buildNotif()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(NOTIF_ID, n)
        }.onFailure { Log.e("Silentia", "startForeground", it) }
        updateSession()
        t.play()
        thread = Thread({ pump(t) }, "silentia-player").also { it.start() }
    }

    private fun resumePlay() {
        if (thread == null || !running) { startPlayback(); return }
        requestFocus()
        paused = false; resumeOnGain = false
        runCatching { track?.play() }
        AudioController.state.value = PlayState.PLAYING
        updateSession(); showNotif()
    }

    private fun pauseInternal(fromFocus: Boolean) {
        if (!running || paused) { if (running) showNotif(); return }
        paused = true; resumeOnGain = fromFocus
        runCatching { track?.pause() }
        AudioController.state.value = PlayState.PAUSED
        updateSession(); showNotif()
    }

    private fun stopPlayback() = teardown(fromPump = false)

    private fun finishStats() {
        if (statsDone) return
        statsDone = true
        val mins = (SystemClock.elapsedRealtime() - startElapsedMs) / 60000f
        if (mins > 0.1f) runCatching { SilentiaApp.prefs.addSession(mins) }
    }

    private fun teardown(fromPump: Boolean) {
        running = false; paused = false; naturalEnd = false
        finishStats()
        AudioController.state.value = PlayState.STOPPED
        AudioController.remainingSec.intValue = -1
        AudioController.sleepRamp.value = false
        AudioController.mixer.ducked = false
        AudioController.mixer.breathLevel = 1f
        abandonFocus()
        releaseLock()
        if (noisyRegistered) { runCatching { unregisterReceiver(noisyReceiver) }; noisyRegistered = false }
        if (!fromPump) { runCatching { thread?.join(800) } }
        thread = null
        releaseTrack()
        updateSession()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun pump(t: AudioTrack) {
        // Prioridad de hilo de audio: sin ella el sistema puede hambrientar al bucle y se oyen cortes.
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        val chunk = 1024
        val fbuf = FloatArray(chunk * 2)
        val sbuf = ShortArray(chunk * 2)
        var pos = 0L
        try {
            while (running) {
                if (paused) { Thread.sleep(80); continue }
                val total = totalLimitFrames
                if (total > 0 && pos >= total) { naturalEnd = true; break }
                if (sleepRampActive && total > 0) {
                    AudioController.mixer.breathLevel = (1f - 0.92f * (pos.toFloat() / total.toFloat())).coerceIn(0.06f, 1f)
                }
                AudioController.mixer.render(chunk, fbuf, fadeInFrames, fadeOutFrames, total)
                for (i in fbuf.indices) sbuf[i] = (fbuf[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                var off = 0; var ok = true
                while (off < sbuf.size && running && !paused) {
                    val w = t.write(sbuf, off, sbuf.size - off)
                    if (w < 0) { ok = false; break }
                    off += w
                }
                if (!ok) { Log.e("Silentia", "track write failed"); break }
                if (paused || !running) continue
                pos += chunk
                val remSec = if (total > 0) ((total - pos).coerceAtLeast(0) / SAMPLE_RATE).toInt() else -1
                if (remSec != lastRemainingShown) {
                    lastRemainingShown = remSec
                    AudioController.remainingSec.intValue = remSec
                }
                val m = AudioController.mixer
                if (m.masterTarget > 0.8f) {
                    if (highSinceFrame < 0) highSinceFrame = pos
                    if (!highWarned && pos - highSinceFrame > SAMPLE_RATE * 30L * 60) {
                        highWarned = true
                        AudioController.notice.value = getString(R.string.warn_high_volume)
                    }
                } else highSinceFrame = -1
                val now = SystemClock.elapsedRealtime()
                if (now - lastNotifAt > 5000) { lastNotifAt = now; showNotif() }
            }
        } catch (e: Exception) {
            if (running) Log.e("Silentia", "player", e)
        }
        if (naturalEnd) teardown(fromPump = true)
    }

    private fun actionIntent(action: String, code: Int, foreground: Boolean): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (foreground) PendingIntent.getForegroundService(this, code, intent, flags)
        else PendingIntent.getService(this, code, intent, flags)
    }

    private fun buildNotif(): Notification {
        val playingNow = AudioController.state.value == PlayState.PLAYING
        val label = AudioController.lastPresetLabel
        val text = getString(if (playingNow) R.string.notif_playing else R.string.notif_paused) + if (label.isNullOrBlank()) "" else " · $label"
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(this, CH_PLAYER)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(
                if (playingNow) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                getString(if (playingNow) R.string.pause else R.string.play),
                actionIntent(if (playingNow) ACTION_PAUSE else ACTION_PLAY, 1, !playingNow),
            )
            .addAction(R.drawable.ic_stat, getString(R.string.stop), actionIntent(ACTION_STOP, 2, false))
        b.setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1))
        return b.build()
    }

    private fun showNotif() {
        if (!running) return
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotif()) }
    }

    private fun updateSession() {
        // La notificación se reconstruye en showNotif() ante cada cambio de estado.
    }

    companion object {
        const val ACTION_PLAY = "com.dskmusic.silentia.action.PLAY"
        const val ACTION_PAUSE = "com.dskmusic.silentia.action.PAUSE"
        const val ACTION_STOP = "com.dskmusic.silentia.action.STOP"
        const val CH_PLAYER = "player"
        const val CH_REMINDER = "reminder"
        private const val NOTIF_ID = 10
        const val REMINDER_ID = 11

        fun createReminderChannel(c: Context) {
            c.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CH_REMINDER, c.getString(R.string.notif_ch_reminder), NotificationManager.IMPORTANCE_DEFAULT))
        }
    }
}
