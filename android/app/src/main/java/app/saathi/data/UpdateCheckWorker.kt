package app.saathi.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.saathi.BuildConfig
import app.saathi.alert.Notifier
import app.saathi.trip.TripState
import app.saathi.ui.updatePromptBlocked
import java.util.concurrent.TimeUnit

/**
 * Every 6 hours, with a network: asks the server for a newer release and, if there is one, says so in a
 * notification, so she hears about it without opening Saathi. Never during a trip, an alert or a check-in.
 * A mandatory release is posted again on each run until it's installed; an optional one once per version.
 */
class UpdateCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (updatePromptBlocked(TripState.ui.value)) return Result.success()
        AppUpdateManager.checkUpdate(ctx)
        notifyIfDue(ctx)
        return Result.success()
    }

    companion object {
        private const val NAME = "update-check"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** Posts (or clears) the update notification from what the last check found. */
        fun notifyIfDue(ctx: Context) {
            val release = AppUpdateManager.knownRelease(ctx)
            if (release == null) { Notifier.cancel(ctx, Notifier.UPDATE_ID); return }
            val prefs = ctx.getSharedPreferences("saathi_updater", Context.MODE_PRIVATE)
            val mandatory = AppUpdateManager.isRequired(BuildConfig.VERSION_CODE, release)
            if (!mandatory && prefs.getInt("notified_version", 0) >= release.versionCode) return
            Notifier.showUpdate(ctx, release.versionName, mandatory)
            prefs.edit().putInt("notified_version", release.versionCode).apply()
        }
    }
}
