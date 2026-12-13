package app.saathi

import android.app.Application
import app.saathi.data.CrashTracker
import app.saathi.data.RunState
import app.saathi.data.Store
import app.saathi.data.TelemetryManager
import app.saathi.data.TestDevice
import app.saathi.data.UpdateCheckWorker
import app.saathi.data.upgrade

class SaathiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before the service can write a new pulse over it: did the phone kill the last process mid-trip?
        runCatching { RunState.checkForStop(this) }
        // Before anything reads settings: one-time changes for a new version (usage stats default, What's New).
        runCatching {
            val before = Store.settings(this)
            val after = upgrade(before, BuildConfig.VERSION_CODE)
            if (after != before) {
                // Onboarding events held under the old "off until she agrees" promise are never sent.
                if (after.usageStats && !before.usageStats) TelemetryManager.dropHeld(this)
                Store.save(this, after)
            }
        }
        // Before anything can call the backend: says whether this is a test phone.
        TestDevice.init(this)
        // Register uncaught crash handler before anything else runs
        CrashTracker.install(this)
        // Flush any crashes recorded from previous run
        CrashTracker.flushPending(this)
        // Flush pending telemetry events if any
        TelemetryManager.flush(this)
        // The background update check. Posting is left to it: this process may have started for an alert.
        // Once this version is as new as the last one found, its "update ready" notification goes.
        runCatching {
            app.saathi.alert.Notifier.channels(this)
            UpdateCheckWorker.schedule(this)
            if (app.saathi.data.AppUpdateManager.knownRelease(this) == null) {
                app.saathi.alert.Notifier.cancel(this, app.saathi.alert.Notifier.UPDATE_ID)
            }
        }
    }
}
