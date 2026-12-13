package app.saathi.alert

import android.app.Notification
import app.saathi.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.saathi.core.TripEvent
import app.saathi.data.Store
import app.saathi.trip.TripService
import app.saathi.trip.UiState
import app.saathi.ui.CheckInActivity
import app.saathi.ui.MainActivity
import app.saathi.ui.SpeakForMeActivity
import app.saathi.ui.clockTime
import app.saathi.ui.eventText
import app.saathi.ui.namesText
import app.saathi.ui.placeLabel
import app.saathi.ui.quantity
import app.saathi.ui.watchingText

object Notifier {
    const val GUARD_ID = 1
    const val CHECKIN_ID = 2
    const val ALERT_ID = 3
    const val PENDING_ID = 4
    const val DEST_ID = 5
    const val ON_IT_ID = 6
    const val CANT_WATCH_ID = 7
    const val UPDATE_ID = 8
    private const val UPDATE = "update"
    private const val DEST = "dest"
    private const val GUARD = "guard"
    private const val CHECKIN = "checkin"
    private const val ALERT = "alert"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(GUARD, ctx.getString(R.string.notif_channel_guard), NotificationManager.IMPORTANCE_LOW).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CHECKIN, ctx.getString(R.string.notif_channel_checkin), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(ALERT, ctx.getString(R.string.notif_channel_alert), NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        // "Going home?": shown at the top of the screen, but with no sound or buzz. It's a question, not an alarm.
        nm.createNotificationChannel(NotificationChannel(DEST, ctx.getString(R.string.notif_channel_dest), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        // A new version: worth a sound the first time, never at the top of the screen like a check-in.
        nm.createNotificationChannel(NotificationChannel(UPDATE, ctx.getString(R.string.notif_channel_update), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("demo_ride", "Demo ride-app notifications", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /**
     * Saathi guessed where she's going ([label], a saved place). Until she says yes it only watches for long stops;
     * "Somewhere else" drops the guess.
     */
    fun askDestination(ctx: Context, label: String) {
        val place = ctx.placeLabel(label)
        val n = Notification.Builder(ctx, DEST)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(ctx.getString(R.string.notif_dest_title, place))
            .setContentText(ctx.getString(R.string.notif_dest_text))
            .setStyle(Notification.BigTextStyle().bigText(ctx.getString(R.string.notif_dest_text)))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(ctx, MainActivity::class.java, 40))
            .addAction(action(ctx, ctx.getString(R.string.trip_dest_yes), service(ctx, TripService.ACTION_CONFIRM_DEST, 41)))
            .addAction(action(ctx, ctx.getString(R.string.notif_dest_other), service(ctx, TripService.ACTION_SET_DEST, 42)))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(DEST_ID, n)
    }

    /** Demo only: posts a notification worded like a ride app's, which the ride watcher picks up. */
    fun demoRide(ctx: Context, title: String, text: String) {
        val n = Notification.Builder(ctx, "demo_ride")
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title).setContentText(text)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(60 + (title.hashCode() and 0xF), n)
    }

    /** The persistent notification: usable from the lock screen. */
    fun guard(ctx: Context, s: UiState): Notification {
        val title = when {
            s.alertActive -> ctx.getString(R.string.notif_guard_alert, s.told.joinToString(", "))
            s.onTrip -> ctx.watchingText(s.mode, s.app) + (s.plate?.let { ", $it" } ?: "")
            else -> ctx.getString(R.string.notif_guard_ready)
        }
        // The power button is only promised when it is on.
        val powerOn = !s.onTrip && Store.settings(ctx).powerPresses > 0
        val checkAt = s.checkAtMs?.takeIf { !s.alertActive }
        val b = Notification.Builder(ctx, GUARD)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(
                if (checkAt != null) ctx.getString(R.string.check_running, ctx.clockTime(checkAt))
                else ctx.getString(if (powerOn) R.string.guard_text_power else R.string.guard_text_lock),
            )
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(ctx, MainActivity::class.java, 10))
            .addAction(action(ctx, ctx.getString(R.string.action_help), service(ctx, TripService.ACTION_HELP, 11)))
        // Only three actions show. With a timer running, its two controls take the place of Stop.
        if (checkAt != null) {
            b.addAction(action(ctx, ctx.getString(R.string.check_add), service(ctx, TripService.ACTION_CHECK_ADD, 14)))
            b.addAction(action(ctx, ctx.getString(R.string.check_cancel), service(ctx, TripService.ACTION_CHECK_CANCEL, 15)))
        } else {
            // Speak for me action is off until the feature is validated.
            // b.addAction(action(ctx, ctx.getString(R.string.tile_speak), activity(ctx, SpeakForMeActivity::class.java, 12)))
            if (s.onTrip) b.addAction(action(ctx, ctx.getString(R.string.notif_action_stop), service(ctx, TripService.ACTION_STOP_TRIP, 13)))
        }
        return b.build()
    }

    /** [event] is what the watcher noticed; null for a practice. */
    fun showCheckIn(ctx: Context, event: TripEvent?, practice: Boolean = false) {
        val full = activity(ctx, CheckInActivity::class.java, 20)
        val n = Notification.Builder(ctx, CHECKIN)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(ctx.getString(if (practice) R.string.notif_checkin_practice_title else R.string.checkin_title))
            .setContentText(
                if (practice) ctx.getString(R.string.notif_checkin_practice_text)
                else ctx.quantity(R.plurals.notif_checkin_text, AlertManager.CHECKIN_S.toInt(),
                    event?.let { ctx.eventText(it) }.orEmpty(), AlertManager.CHECKIN_S.toInt()),
            )
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(action(ctx, ctx.getString(R.string.im_okay), service(ctx, TripService.ACTION_OK, 21)))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(CHECKIN_ID, n)
    }

    fun showAlerted(ctx: Context, told: List<String>, failed: List<String>) {
        val text = buildList {
            add(if (told.isEmpty()) ctx.getString(R.string.notif_alert_none) else ctx.getString(R.string.notif_alert_told, told.joinToString(", ")))
            if (failed.isNotEmpty()) add(ctx.getString(R.string.notif_alert_failed, failed.joinToString(", ")))
            add(ctx.getString(R.string.notif_alert_no_112))
        }.joinToString(" ")
        val n = Notification.Builder(ctx, ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(ctx.getString(if (told.isEmpty()) R.string.alert_none_reached else R.string.raised_told))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(ctx, CheckInActivity::class.java, 30))
            .addAction(alertedOkayAction(ctx))
            .addAction(action(ctx, ctx.getString(R.string.call_112), PendingIntent.getActivity(ctx, 32, dial112(),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(ALERT_ID, n)
    }

    /**
     * The earphone button raised help: a few seconds to undo it without unlocking. Alum-before-send: this says
     * a text is coming, not that one went. Goes by itself when the window closes.
     */
    fun showPending(ctx: Context, windowMs: Long) {
        // The check-in channel: high priority but silent, so it doesn't make a sound in her bag.
        val n = Notification.Builder(ctx, CHECKIN)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(ctx.getString(R.string.notif_pending_title, (windowMs / 1000).toInt()))
            .setContentText(ctx.getString(R.string.notif_pending_text))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setTimeoutAfter(windowMs + 500)
            .addAction(action(ctx, ctx.getString(R.string.speak_dont_text), service(ctx, TripService.ACTION_CANCEL_PENDING, 33)))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(PENDING_ID, n)
    }

    /** A contact tapped "I'm on it": she hears it without opening the app. Silent, like a check-in's text. */
    fun showOnIt(ctx: Context, names: List<String>) {
        val n = Notification.Builder(ctx, CHECKIN)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(ctx.getString(R.string.told_on_it, ctx.namesText(names)))
            .setContentText(ctx.getString(R.string.notif_on_it_text))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(ctx, CheckInActivity::class.java, 34))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(ON_IT_ID, n)
    }

    /**
     * A ride started on its own, but location is off, so Saathi can't watch it. There's no screen to ask on, so this
     * opens the trip-watching ask. Quiet: it's a gap to fix, not an alarm.
     */
    fun showCantWatch(ctx: Context) {
        val pi = PendingIntent.getActivity(ctx, 43,
            app.saathi.ui.FeatureAskActivity.intent(ctx, listOf(app.saathi.ui.setup.Feature.WATCH)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, DEST)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(ctx.getString(R.string.notif_cant_watch_title))
            .setContentText(ctx.getString(R.string.notif_cant_watch_text))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(pi).setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(CANT_WATCH_ID, n)
    }

    /**
     * A newer Saathi is ready. Opens Home, which shows the update (the full screen for a mandatory one).
     * Re-posting the same release while it's still showing makes no sound.
     */
    fun showUpdate(ctx: Context, versionName: String, mandatory: Boolean) {
        val n = Notification.Builder(ctx, UPDATE)
            .setSmallIcon(R.drawable.ic_tile_help)
            .setContentTitle(ctx.getString(if (mandatory) R.string.notif_update_required_title else R.string.notif_update_title, versionName))
            .setContentText(ctx.getString(if (mandatory) R.string.notif_update_required_text else R.string.notif_update_text))
            .setStyle(Notification.BigTextStyle().bigText(
                ctx.getString(if (mandatory) R.string.notif_update_required_text else R.string.notif_update_text)))
            .setContentIntent(activity(ctx, MainActivity::class.java, 44))
            .setOnlyAlertOnce(true)
            .setAutoCancel(!mandatory)
            .setOngoing(mandatory)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(UPDATE_ID, n)
    }

    /** Opens the dialer with 112 filled in; she presses call. Apps can't place emergency calls themselves. */
    fun dial112(): Intent = Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:112")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun cancel(ctx: Context, id: Int) = ctx.getSystemService(NotificationManager::class.java).cancel(id)

    /**
     * I'm okay on the alerted notification takes back a text that already went out, so it needs the phone unlocked.
     * It opens the told screen, whose I'm okay asks her to unlock, on every Android version: one path to test, and
     * no reliance on Android honouring setAuthenticationRequired for a service, or letting a service open a screen.
     */
    private fun alertedOkayAction(ctx: Context): Notification.Action =
        action(ctx, ctx.getString(R.string.im_okay), activity(ctx, CheckInActivity::class.java, 34))

    private fun action(ctx: Context, title: String, pi: PendingIntent) =
        Notification.Action.Builder(null, title, pi).build()

    private fun activity(ctx: Context, cls: Class<*>, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code, Intent(ctx, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun service(ctx: Context, act: String, code: Int): PendingIntent =
        PendingIntent.getForegroundService(ctx, code, Intent(ctx, TripService::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
