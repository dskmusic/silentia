package com.dskmusic.silentia.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.sin

/**
 * Preescucha ligera para el buscador de tono y la calibración: un tono (o ruido rosa) directo
 * por AudioTrack, sin servicio ni temporizador. Entrada siempre suave (fundido de ataque).
 */
object TonePlayer {
    @Volatile var playing: Boolean = false
        private set
    @Volatile private var freq: Float = 4000f
    @Volatile private var gainTarget: Float = 0.3f
    @Volatile private var noiseMode: Boolean = false

    private var track: AudioTrack? = null
    private var thread: Thread? = null
    private val gen = Generator(424242L)
    private val layer = SoundLayer("preview", LayerKind.NOISE, color = 1, volume = 1f)

    @Synchronized
    fun startTone(f: Float, gain: Float) = start(f, gain, noise = false)

    @Synchronized
    fun startNoise(gain: Float) = start(freq, gain, noise = true)

    private fun start(f: Float, gain: Float, noise: Boolean) {
        stopInternal()
        freq = f; gainTarget = gain.coerceIn(0f, 1f); noiseMode = noise
        val ch = AudioFormat.CHANNEL_OUT_STEREO
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, ch, AudioFormat.ENCODING_PCM_16BIT)
        val t = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SAMPLE_RATE).setChannelMask(ch).build())
                .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) { Log.e("Silentia", "preview track", e); return }
        track = t
        playing = true
        t.play()
        thread = Thread({ pump(t) }, "silentia-preview").also { it.start() }
    }

    fun setFreq(f: Float) { freq = f.coerceIn(20f, 18000f) }
    fun setGain(g: Float) { gainTarget = g.coerceIn(0f, 1f) }

    private fun pump(t: AudioTrack) {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        val frames = 1024
        val buf = ShortArray(frames * 2)
        val scratch = FloatArray(2)
        var phase = 0.0
        var gainSm = 0f
        try {
            while (playing) {
                for (i in 0 until frames) {
                    gainSm += (gainTarget - gainSm) * 0.002f
                    val v: Float = if (noiseMode) {
                        gen.next(layer, scratch); scratch[0]
                    } else {
                        phase += 2.0 * PI * freq / SAMPLE_RATE
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        sin(phase).toFloat() * 0.8f
                    }
                    val s = (v.coerceIn(-1f, 1f) * gainSm * 32767f).toInt().toShort()
                    buf[i * 2] = s; buf[i * 2 + 1] = s
                }
                var off = 0
                while (off < buf.size && playing) {
                    val w = t.write(buf, off, buf.size - off)
                    if (w < 0) { playing = false; break }
                    off += w
                }
            }
        } catch (e: Exception) { Log.e("Silentia", "preview pump", e) }
    }

    private fun stopInternal() {
        playing = false
        thread?.let { runCatching { it.join(600) } }
        thread = null
        track?.let { runCatching { it.pause(); it.flush() }; runCatching { it.release() } }
        track = null
    }

    @Synchronized
    fun stop() = stopInternal()
}
