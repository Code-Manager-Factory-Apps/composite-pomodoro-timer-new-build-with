package com.ahmed.composite_pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Reschedules active timers and restores ongoing notifications after device reboot.
 * Any timer whose deadline passed while powered off triggers its completion alarm.
 */
class TimerBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        ) {
            return
        }

        val now = System.currentTimeMillis()
        val entries = TimerStore.getAllTimers(context)
        if (entries.isEmpty()) return

        for (entry in entries) {
            if (entry.status != TimerStore.STATUS_RUNNING) continue
            if (entry.endAtEpochMs > now) {
                TimerAlarmReceiver.scheduleAlarm(context, entry)
            } else {
                val completed = entry.copy(
                    status = TimerStore.STATUS_RINGING,
                    remainingMs = 0L,
                    completedAtEpochMs = entry.endAtEpochMs,
                    updatedAtEpochMs = now,
                )
                TimerStore.saveTimer(context, completed)
                try {
                    TimerAlarmSoundService.startAlarm(
                        context,
                        completed.id,
                        completed.title,
                        completed.isScreenBreak,
                    )
                } catch (_: Throwable) {
                    TimerAlarmSoundService.postFallbackAlarmNotification(
                        context,
                        completed.id,
                        completed.title,
                        completed.isScreenBreak,
                    )
                }
            }
        }

        try {
            TimerForegroundService.syncService(context)
        } catch (_: Throwable) {
            // Background FGS start can be refused; alarms remain scheduled.
        }
    }
}
