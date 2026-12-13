package app.saathi.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.saathi.BuildConfig
import app.saathi.R
import app.saathi.data.Api
import app.saathi.data.AppUpdateManager
import app.saathi.data.DownloadResult
import app.saathi.trip.TripState
import app.saathi.trip.UiState
import app.saathi.ui.setup.ProblemText
import app.saathi.ui.theme.Saathi
import app.saathi.ui.theme.SaathiMark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/** Help comes first: no update prompt while a trip, an alert, a check-in or a practice is running. */
internal fun updatePromptBlocked(ui: UiState): Boolean =
    ui.onTrip || ui.alertActive || ui.checkInEndsAtMs != null || ui.practice

/**
 * Home-only: checks for an update when Home is shown (and again once a trip/alert ends). An optional one is offered
 * in [UpdateDialog]; a mandatory one goes to [onRequired], and Home gives way to [UpdateRequired].
 */
@Composable
fun UpdatePrompt(onRequired: (Api.Release) -> Unit) {
    val ctx = LocalContext.current
    val ui by TripState.ui.collectAsState()
    val blocked = updatePromptBlocked(ui)
    var release by remember { mutableStateOf<Api.Release?>(null) }

    LaunchedEffect(blocked) {
        if (!blocked) AppUpdateManager.checkUpdate(ctx).getOrNull()?.let {
            if (AppUpdateManager.isRequired(BuildConfig.VERSION_CODE, it)) onRequired(it) else release = it
        }
    }

    release?.let { UpdateDialog(it, onDismiss = { release = null }) }
}

internal enum class Phase { OFFER, DOWNLOADING, READY }

/** Download, verify and install, shared by the dialog and the mandatory screen. */
internal class UpdateFlow(private val ctx: Context, private val release: Api.Release, private val scope: CoroutineScope) {
    var phase by mutableStateOf(Phase.OFFER)
    var progress by mutableFloatStateOf(0f)
    var file by mutableStateOf<File?>(null)
    var error by mutableStateOf<String?>(null)
    var canInstall by mutableStateOf(ctx.packageManager.canRequestPackageInstalls())
    var askedPermission by mutableStateOf(false)
    /** A download or install has failed at least once: the mandatory screen then offers the browser. */
    var failedOnce by mutableStateOf(false)
    val metered = AppUpdateManager.isMetered(ctx)

    fun install(apk: File) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            askedPermission = true
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
            }
        } else {
            runCatching { ctx.startActivity(AppUpdateManager.createInstallIntent(ctx, apk)) }
                .onFailure { error = ctx.getString(R.string.update_err_installer); failedOnce = true }
        }
    }

    fun download() {
        phase = Phase.DOWNLOADING
        error = null
        progress = 0f
        scope.launch {
            when (val result = AppUpdateManager.downloadApk(ctx, release) { progress = it }) {
                is DownloadResult.Verified -> {
                    file = result.file
                    phase = Phase.READY
                    install(result.file)
                }
                DownloadResult.Mismatch -> {
                    phase = Phase.OFFER
                    error = ctx.getString(R.string.update_err_mismatch); failedOnce = true
                }
                DownloadResult.Failed -> {
                    phase = Phase.OFFER
                    error = ctx.getString(R.string.update_err_failed); failedOnce = true
                }
            }
        }
    }

    fun primary() {
        when (phase) {
            Phase.OFFER -> download()
            Phase.READY -> { error = null; file?.let { install(it) } }
            Phase.DOWNLOADING -> Unit
        }
    }
}

@Composable
internal fun rememberUpdateFlow(release: Api.Release): UpdateFlow {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val flow = remember(release.apkSha256) { UpdateFlow(ctx, release, scope) }
    // A verified file from an earlier attempt (she left, or the permission screen restarted the app).
    LaunchedEffect(release.apkSha256) {
        val earlier = AppUpdateManager.verifiedFile(ctx, release)
        if (earlier != null && flow.phase == Phase.OFFER) { flow.file = earlier; flow.phase = Phase.READY }
    }
    // Back from the "install unknown apps" screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { flow.canInstall = ctx.packageManager.canRequestPackageInstalls() }
    return flow
}

/** Progress, the mobile-data note, the permission step and errors: the same lines in the dialog and the screen. */
@Composable
internal fun UpdateStatus(flow: UpdateFlow) {
    when (flow.phase) {
        Phase.DOWNLOADING -> {
            Text(stringResource(R.string.update_downloading, (flow.progress * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { flow.progress }, modifier = Modifier.fillMaxWidth())
        }
        Phase.OFFER -> if (flow.metered) {
            Text(stringResource(R.string.update_metered), style = MaterialTheme.typography.bodyMedium, color = Saathi.colors.fg2)
        }
        Phase.READY -> if (flow.askedPermission && !flow.canInstall) {
            ProblemText(stringResource(R.string.update_allow_install))
        }
    }
    flow.error?.let { ProblemText(it, Modifier.padding(top = 8.dp)) }
}

/**
 * An optional update. Always dismissable. It also dismisses itself if help-related state starts; a finished,
 * verified download stays on disk and is picked up again from Settings.
 */
@Composable
fun UpdateDialog(
    release: Api.Release,
    onDismiss: () -> Unit
) {
    val ui by TripState.ui.collectAsState()
    val blocked = updatePromptBlocked(ui)
    LaunchedEffect(blocked) { if (blocked) onDismiss() }
    if (!blocked) UpdateDialogContent(release, onDismiss)
}

@Composable
private fun UpdateDialogContent(release: Api.Release, onDismiss: () -> Unit) {
    val flow = rememberUpdateFlow(release)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (release.isMandatory) stringResource(R.string.update_important) else stringResource(R.string.update_available, release.versionName),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                if (release.changelog.isNotBlank()) {
                    Text(release.changelog, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                UpdateStatus(flow)
            }
        },
        confirmButton = {
            if (flow.phase != Phase.DOWNLOADING) Button(onClick = flow::primary, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (flow.phase == Phase.READY) R.string.update_install else R.string.update_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.update_later)) }
        }
    )
}

/**
 * A mandatory update, in place of Home. There's no Later, but help is never behind it: [help] (the Hold for help
 * row) is pinned at the bottom, and the help tile, power presses, check-ins and alerts all work as usual. Home
 * comes back on its own while a trip, an alert, a check-in or a practice runs (see MainActivity).
 */
@Composable
fun UpdateRequired(release: Api.Release, help: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val c = Saathi.colors
    val flow = rememberUpdateFlow(release)
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding(),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SaathiMark(20.dp); Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall)
            }
            StarCloth(
                Modifier.padding(top = 20.dp).fillMaxWidth().height(148.dp).clip(MaterialTheme.shapes.large),
                badge = release.versionName,
            )
            Text(
                stringResource(R.string.update_required_title), style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = 24.dp).semantics { heading() },
            )
            Text(
                stringResource(R.string.update_required_body), style = MaterialTheme.typography.bodyLarge, color = c.fg2,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (release.changelog.isNotBlank()) {
                Text(release.changelog, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            }
            Column(Modifier.padding(top = 16.dp)) { UpdateStatus(flow) }
            Button(
                onClick = flow::primary, enabled = flow.phase != Phase.DOWNLOADING,
                modifier = Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(stringResource(when (flow.phase) {
                    Phase.READY -> R.string.update_install
                    Phase.DOWNLOADING -> R.string.update_downloading_short
                    Phase.OFFER -> R.string.update_required_button
                }))
            }
            // If the in-app download keeps failing, the same trusted file through the browser.
            if (flow.failedOnce) TextButton(
                onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.apkUrl))) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.update_in_browser)) }
        }
        Text(
            stringResource(R.string.update_required_help), style = MaterialTheme.typography.bodySmall, color = c.fg2,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        Box(Modifier.padding(bottom = 16.dp)) { help() }
    }
}
