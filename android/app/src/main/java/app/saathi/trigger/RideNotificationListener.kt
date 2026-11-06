package app.saathi.trigger

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import app.saathi.R
import app.saathi.core.RIDE_APPS
import app.saathi.core.RideStatus
import app.saathi.core.RideStep
import app.saathi.core.readRide
import app.saathi.core.rideStep
import app.saathi.trip.TripService
import app.saathi.trip.TripState
import app.saathi.ui.PlateCheckActivity
import java.io.File

/** Picks up rides booked on Uber, Ola, Rapido or Namma Yatri from their notifications. No action from her. */
class RideNotificationListener : NotificationListenerService() {
    companion object {
        const val DEMO_CHANNEL = "demo_ride"
        const val PLATE_CHECK_ID = 40
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName && n.channelId != DEMO_CHANNEL) return
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        keepForDebugging("posted", sbn, title, text)
        val ride = readRide(sbn.packageName, title, text) ?: return
        Log.i("Saathi", "ride ${ride.app} ${ride.status} ${ride.plate}")
        val now = TripState.now
        when (rideStep(ride.status, now.onTrip, now.app, ride.app)) {
            RideStep.START_WAITING -> start(ride.app, ride.plate, ride.mode.name, waiting = true)
            RideStep.START_MOVING -> start(ride.app, ride.plate, ride.mode.name, waiting = false)
            RideStep.RIDE_STARTED -> send(TripService.ACTION_RIDE_STARTED)
            RideStep.RIDE_ENDED -> send(TripService.ACTION_STOP_TRIP)
            RideStep.RIDE_CANCELLED -> send(TripService.ACTION_RIDE_CANCELLED)
            RideStep.IGNORE -> Unit
        }
        if (ride.status == RideStatus.ARRIVED) askForPlate(ride.plate ?: now.plate)
        // The app found another driver for this booking: the plate to check is theirs now.
        if (ride.status == RideStatus.ASSIGNED && now.onTrip && now.app == ride.app && ride.plate != null && ride.plate != now.plate) {
            startForegroundService(TripService.intent(this, TripService.ACTION_SET_PLATE).putExtra(TripService.EXTRA_PLATE, ride.plate))
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val extras = sbn.notification?.extras ?: return
        keepForDebugging("removed", sbn, extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(), extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    /**
     * Debug builds only, on the phone only: what ride apps really post, so wording comes from real rides.
     * `adb shell run-as app.saathi cat files/ride-notes.log`
     */
    private fun keepForDebugging(event: String, sbn: StatusBarNotification, title: String?, text: String?) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 || sbn.packageName !in RIDE_APPS) return
        val n = sbn.notification ?: return
        runCatching {
            val f = File(filesDir, "ride-notes.log")
            if (f.length() > 200_000) f.delete()
            val ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0
            val sub = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            f.appendText("${System.currentTimeMillis() / 1000}\t$event\t${sbn.packageName}\tongoing=$ongoing\t${n.channelId}\t$title\t$text\t$sub\n")
        }
    }

    private fun send(action: String) {
        startForegroundService(TripService.intent(this, action))
    }

    private fun start(app: String, plate: String?, mode: String, waiting: Boolean) {
        startForegroundService(TripService.intent(this, TripService.ACTION_START_TRIP)
            .putExtra(TripService.EXTRA_MODE, mode).putExtra(TripService.EXTRA_PLATE, plate).putExtra(TripService.EXTRA_APP, app)
            .putExtra(TripService.EXTRA_WAITING, waiting))
    }

    private fun askForPlate(booked: String?) {
        val open = PendingIntent.getActivity(this, 41,
            Intent(this, PlateCheckActivity::class.java).putExtra(PlateCheckActivity.EXTRA_BOOKED, booked)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, "alert")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(getString(R.string.plate_notif_title))
            .setContentText(if (booked != null) getString(R.string.plate_notif_text, booked) else getString(R.string.plate_notif_text_booking))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.plate_title), open).build())
            .build()
        getSystemService(NotificationManager::class.java).notify(PLATE_CHECK_ID, n)
    }
}
