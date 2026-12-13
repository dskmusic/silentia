package com.dskmusic.silentia.audio

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dskmusic.silentia.MainActivity
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import java.util.Calendar

/** Recordatorio diario suave: una notificación a la hora elegida (nada sale del dispositivo). */
object ReminderScheduler {
    private const val REQ = 42

    fun pending(ctx: Context): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(ctx, REQ, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun nextTrigger(hour: Int, minute: Int): Long {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        runCatching { am.cancel(pi) }
        val p = SilentiaApp.prefs
        if (!p.reminderOn) return
        runCatching {
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, nextTrigger(p.reminderHour, p.reminderMin), AlarmManager.INTERVAL_DAY, pi)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        PlaybackService.createReminderChannel(ctx)
        val open = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val play = PendingIntent.getForegroundService(ctx, 3,
            Intent(ctx, PlaybackService::class.java).setAction(PlaybackService.ACTION_PLAY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, PlaybackService.CH_REMINDER)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(ctx.getString(R.string.reminder_notif_title))
            .setContentText(ctx.getString(R.string.reminder_notif_body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_play, ctx.getString(R.string.play), play)
            .build()
        runCatching { ctx.getSystemService(android.app.NotificationManager::class.java).notify(PlaybackService.REMINDER_ID, n) }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.reschedule(ctx)
    }
}
