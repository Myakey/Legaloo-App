package org.ambatujudge.legaloo.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.StudyLog
import org.ambatujudge.legaloo.ui.components.NotificationHelper
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One message style of the reminder. `{streak}` is replaced by the current streak. */
data class ReminderMessage(val label: String, val title: String, val body: String) {
    fun bodyFor(streak: Int): String = body.replace("{streak}", streak.toString())
}

object ReminderMessages {
    val all = listOf(
        ReminderMessage("Ramah", "Waktunya belajar hukum! 📚", "Lanjutkan pelajaranmu, tinggal sedikit lagi."),
        ReminderMessage("Pak Singa", "Pak Singa kangen kamu! 🦁", "Ayo kita lanjut, jangan putus streak {streak} harimu!"),
        ReminderMessage("Singkat", "Streak-mu menunggu 🔥", "Belajar 10 menit hari ini yuk."),
    )

    fun get(index: Int) = all.getOrElse(index) { all.first() }
}

/**
 * The saved reminder. [days] are 0 = Monday … 6 = Sunday (the order of the chips on the screen).
 * Times are the phone's local time, like any alarm.
 */
data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = 19,
    val minute: Int = 0,
    val days: Set<Int> = setOf(0, 1, 2, 3, 4),
    val messageIndex: Int = 0,
)

/**
 * The study reminder: saves the settings, and keeps exactly one alarm set for the next chosen day and time.
 * When it fires, [ReminderReceiver] shows the notification (unless the streak is already earned today) and sets the
 * next one. [BootReceiver] sets it again after a restart, a time change or an app update.
 *
 * Exact alarms are used when Android allows them; otherwise an inexact alarm (may come a few minutes late).
 */
object ReminderScheduler {
    private const val PREFS = "legaloo_reminder"
    private const val REQUEST_CODE = 4201

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): ReminderSettings {
        val p = prefs(context)
        val defaults = ReminderSettings()
        return ReminderSettings(
            enabled = p.getBoolean("enabled", defaults.enabled),
            hour = p.getInt("hour", defaults.hour),
            minute = p.getInt("minute", defaults.minute),
            days = p.getStringSet("days", null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: defaults.days,
            messageIndex = p.getInt("message", defaults.messageIndex),
        )
    }

    /** Saves [settings] and sets (or cancels) the alarm. Returns the next time it will ring, or null. */
    fun save(context: Context, settings: ReminderSettings): ZonedDateTime? {
        prefs(context).edit()
            .putBoolean("enabled", settings.enabled)
            .putInt("hour", settings.hour)
            .putInt("minute", settings.minute)
            .putStringSet("days", settings.days.map { it.toString() }.toSet())
            .putInt("message", settings.messageIndex)
            .apply()
        return reschedule(context)
    }

    /** Sets the alarm from the saved settings (cancels it when off or logged out). */
    fun reschedule(context: Context): ZonedDateTime? {
        val settings = load(context)
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return null
        val pending = pendingIntent(context)
        alarm.cancel(pending)
        if (!settings.enabled || settings.days.isEmpty()) return null
        val next = nextTrigger(settings, ZonedDateTime.now(ZoneId.systemDefault())) ?: return null
        val at = next.toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
        return next
    }

    /** Exact alarms need the "Alarms & reminders" permission on Android 12+. False means reminders may be late. */
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    /** The next chosen day at the chosen time strictly after [now], or null when no day is chosen. Pure, for tests. */
    fun nextTrigger(settings: ReminderSettings, now: ZonedDateTime): ZonedDateTime? {
        if (settings.days.isEmpty()) return null
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if ((date.dayOfWeek.value - 1) !in settings.days) continue
            val candidate = LocalDateTime.of(date, java.time.LocalTime.of(settings.hour, settings.minute)).atZone(now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** "Senin, 19.00" for the confirmation snackbar. */
    fun describe(time: ZonedDateTime): String {
        val day = when (time.dayOfWeek) {
            DayOfWeek.MONDAY -> "Senin"; DayOfWeek.TUESDAY -> "Selasa"; DayOfWeek.WEDNESDAY -> "Rabu"
            DayOfWeek.THURSDAY -> "Kamis"; DayOfWeek.FRIDAY -> "Jumat"; DayOfWeek.SATURDAY -> "Sabtu"
            else -> "Minggu"
        }
        return "%s, %02d.%02d".format(day, time.hour, time.minute)
    }
}

/**
 * The alarm went off: shows the reminder, unless the student is logged out or has already studied today (the
 * streak for today is earned), then sets the next alarm.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SessionStore.init(context)
        StudyLog.init(context)
        val settings = ReminderScheduler.load(context)
        if (settings.enabled && SessionStore.isLoggedIn && !StudyLog.studiedToday(context)) {
            val message = ReminderMessages.get(settings.messageIndex)
            NotificationHelper.show(context, message.title, message.bodyFor(StudyLog.streak(context)))
        }
        ReminderScheduler.reschedule(context)
    }
}

/** Alarms are cleared on restart, time change and app update: set the reminder again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> ReminderScheduler.reschedule(context)
        }
    }
}
