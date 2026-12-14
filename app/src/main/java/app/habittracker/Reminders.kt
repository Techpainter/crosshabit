package app.habittracker

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.ZoneId

/**
 * Meldingen op Android. Eén plek waar meldingen ontstaan: [herplanMeldingen].
 * Die wist de geplande wekker en zet hem opnieuw op het eerstvolgende moment uit de planning.
 * Android-eisen voor betrouwbaarheid: exacte wekker (als toegestaan, anders hooguit ~10 min later),
 * opnieuw plannen na herstart/update/tijdzonewissel, en toestemming voor meldingen (Android 13+).
 * Er is geen iOS-achtige limiet: er staat steeds maar één wekker gepland.
 */
object Reminders {
    const val CHANNEL = "herinneringen_v3"
    private val OLD_CHANNELS = listOf("herinneringen_rustig", "herinneringen_geluid", "herinneringen_stil_v2", "herinneringen_geluid_v2")
    const val ACTION_TICK = "app.habittracker.TICK"
    const val ACTION_TEST = "app.habittracker.TEST"
    const val ACTION_DONE = "app.habittracker.DONE"
    const val ACTION_SNOOZE = "app.habittracker.SNOOZE"
    const val ACTION_DISMISS = "app.habittracker.DISMISS"       // melding weggeveegd
    const val ACTION_CANCEL = "app.habittracker.CANCEL"         // "Annuleer": rest van vandaag voor deze habit
    const val EXTRA_HABIT = "habit"
    const val EXTRA_DATE = "date"
    private const val TAG = "habit"
    private const val TEST_TAG = "test"
    val zone: ZoneId get() = ZoneId.systemDefault()


    /** Wist de geplande wekker en plant opnieuw op basis van de habits. Aanroepen na elke relevante wijziging. */
    @Synchronized fun herplanMeldingen(ctx: Context) {
        AppStore.init(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        syncShown(ctx)
        val next = Planner.nextAt(AppStore.dbRaw, AppStore.rt, System.currentTimeMillis(), zone) ?: return
        try {
            if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)     // ook in diepe slaap, hooguit enkele minuten later
        } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi) }
    }

    /** Wekker gaat af (of app geopend): toon wat nu aan de beurt is, zonder inhalen, en plan opnieuw. */
    @Synchronized fun deliver(ctx: Context) {
        AppStore.init(ctx)
        val due = Planner.due(AppStore.dbRaw, AppStore.rt, System.currentTimeMillis(), zone)
        AppStore.save()
        due.forEach { post(ctx, slotKey(it.habitId, it.time), it.title, it.body, date = it.date) }
        herplanMeldingen(ctx)
        AppStore.bump()
    }

    fun canPost(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        OLD_CHANNELS.forEach { nm.deleteNotificationChannel(it) }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, trl(AppStore.dbRaw.lang, "reminders"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = trl(AppStore.dbRaw.lang, "reminders_for_your_habits"); setShowBadge(false)
        })
    }
    private fun actionIntent(ctx: Context, action: String, habitId: String, date: String?): PendingIntent =
        PendingIntent.getBroadcast(ctx, (action + habitId).hashCode(), Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra(EXTRA_HABIT, habitId).putExtra(EXTRA_DATE, date),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Eén melding per habit per tijdstip: "habitId|tijd". */
    fun slotKey(habitId: String, time: String?) = "$habitId|${time ?: ""}"
    private fun post(ctx: Context, habitId: String, title: String, body: String, test: Boolean = false, date: String? = null) {   // habitId = slotsleutel
        if (!canPost(ctx)) return                                    // geen toestemming: stil overslaan (Instellingen toont hoe je het aanzet)
        channels(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // alleen de naam van de habit: geen extra tekst of ondertitel
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif).setContentTitle(title).setContentIntent(open).setAutoCancel(true)
            .apply { if (body.isNotEmpty()) setContentText(body) }
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (!test) b.setDeleteIntent(actionIntent(ctx, ACTION_DISMISS, habitId, date))          // wegvegen = alleen deze melding weg
            .addAction(0, trl(AppStore.dbRaw.lang, "done"), actionIntent(ctx, ACTION_DONE, habitId, date))
            .addAction(0, trl(AppStore.dbRaw.lang, "in_1_hour"), actionIntent(ctx, ACTION_SNOOZE, habitId, date))
            .addAction(0, trl(AppStore.dbRaw.lang, "cancel_2"), actionIntent(ctx, ACTION_CANCEL, habitId, date))
        try { NotificationManagerCompat.from(ctx).notify(if (test) TEST_TAG else TAG, habitId.hashCode(), b.build()) } catch (e: SecurityException) { }
    }
    /** Meldingen die niet meer gelden (afgevinkt, weggeklikt, pauze) verdwijnen ook van het scherm. */
    private fun syncShown(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val live = AppStore.rt.shown.map { slotKey(it.habitId, it.time).hashCode() }.toSet()
        for (s in nm.activeNotifications) if (s.tag == TAG && (s.id !in live || AppStore.dbRaw.settings.paused)) nm.cancel(TAG, s.id)
    }
    fun cancel(ctx: Context, slot: String) = NotificationManagerCompat.from(ctx).cancel(TAG, slot.hashCode())

    /** "Test geluid": testmelding met het meldingsgeluid. Werkt ook tijdens pauze. */
    fun testNotice(ctx: Context) = post(ctx, "test", "CrossHabit", "", test = true)
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = Reminders.deliver(ctx)
}
/** Herstart, update, klok of tijdzone gewijzigd, toestemming voor exacte wekkers gewijzigd: opnieuw plannen. */
class SystemReceiver : BroadcastReceiver() {
    /** 5.8 (AUD-012): alleen de systeemacties uit het manifest; andere aanroepen doen niets. */
    override fun onReceive(ctx: Context, intent: Intent) { if (intent.action in ACTIONS) Reminders.deliver(ctx) }
    companion object {
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
    }
}
/** Knoppen in de melding. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        AppStore.init(ctx)
        val slot = intent.getStringExtra(Reminders.EXTRA_HABIT) ?: return
        val id = slot.substringBefore('|'); val time = if ('|' in slot) slot.substringAfter('|').ifEmpty { null } else AppStore.dbRaw.habit(id)?.time
        val db = AppStore.dbRaw; val rt = AppStore.rt; val now = System.currentTimeMillis(); val today = dayKey(now, Reminders.zone)
        // de dag van de melding zelf (een melding van 23:50 die je na middernacht afvinkt, hoort bij gisteren)
        val date = intent.getStringExtra(Reminders.EXTRA_DATE)?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) && it <= today } ?: today
        when (intent.action) {
            Reminders.ACTION_DONE -> { if (db.habit(id) != null && !db.hasCheck(id, date, time)) db.toggleCheck(id, date, time, real = true); Planner.dismiss(rt, id, time) }
            // eenmalig een uur later; de standaardtijd van de habit verandert nooit
            Reminders.ACTION_SNOOZE -> Planner.snoozeFrom(db, rt, id, now + SNOOZE, time, Reminders.zone, date, today)
            Reminders.ACTION_CANCEL -> { Planner.cancelDay(rt, id, date); cancelHabit(ctx, id) }
            Reminders.ACTION_DISMISS -> Planner.dismiss(rt, id, time)
        }
        AppStore.save(); Reminders.cancel(ctx, slot); Reminders.herplanMeldingen(ctx); AppStore.bump()
    }
    /** Alle meldingen van deze habit (elk tijdstip) uit de meldingenbalk. */
    private fun cancelHabit(ctx: Context, habitId: String) {
        AppStore.dbRaw.habit(habitId)?.times?.forEach { Reminders.cancel(ctx, Reminders.slotKey(habitId, it)) }
    }
}

/** Kort, zacht doorstreepgeluid (300 ms) en lichte trilling bij afvinken. Geen geluid als het uit staat, tijdens pauze of als de telefoon op stil of trillen staat; het volume volgt het systeemvolume. */
object Feedback {
    private var pool: SoundPool? = null
    private var pencil = 0
    fun init(ctx: Context) {
        if (pool != null) return
        pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        pencil = pool!!.load(ctx.applicationContext, R.raw.pencil, 1)
    }
    fun pencil(ctx: Context) {
        if (!AppStore.dbRaw.settings.sound || AppStore.dbRaw.settings.paused) return   // uit te zetten in Instellingen
        val am = ctx.getSystemService(AudioManager::class.java)
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        pool?.play(pencil, 0.5f, 0.5f, 1, 0, 1f)   // zacht pengeluid
    }
    fun haptic(view: View) {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }
}
