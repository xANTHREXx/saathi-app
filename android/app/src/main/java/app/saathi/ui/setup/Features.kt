package app.saathi.ui.setup

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.saathi.R
import app.saathi.core.Oem
import app.saathi.data.RunState
import app.saathi.trip.deviceOem
import app.saathi.ui.theme.Saathi

/**
 * What she gets, rather than what Android calls it. Each feature asks for its permissions only when she first needs
 * it, on a screen that leads with the value ([title], [value]) and an illustration ([art]), then says what Saathi
 * never does ([never]). [off] is the calm line Home shows while it's off.
 */
enum class Feature(
    val perms: List<Perm>,
    @StringRes val title: Int,
    @StringRes val value: Int,
    @StringRes val never: Int,
    @StringRes val off: Int,
    @DrawableRes val art: Int,
) {
    /** Asked in setup, right after she adds her people: the least an alert needs. */
    ALERTS(listOf(Perm.SMS, Perm.NOTIFICATIONS),
        R.string.feat_alerts_title, R.string.feat_alerts_value, R.string.feat_alerts_never, R.string.feat_alerts_off, R.drawable.feat_alerts),
    /** Asked the first time she starts a trip. */
    WATCH(listOf(Perm.LOCATION, Perm.LOCATION_ALWAYS, Perm.BACKGROUND, Perm.KEEP_RUNNING),
        R.string.feat_watch_title, R.string.feat_watch_value, R.string.feat_watch_never, R.string.feat_watch_off, R.drawable.feat_watch),
    /** Asked straight after trip watching: a check-in she can't see doesn't help. */
    LOCK_SCREEN(listOf(Perm.NOTIFICATIONS, Perm.LOCK_SCREEN),
        R.string.feat_lock_title, R.string.feat_lock_value, R.string.feat_lock_never, R.string.feat_lock_off, R.drawable.feat_lock),
    /** Offered from Home once trips are watched. */
    RIDES(listOf(Perm.RIDES),
        R.string.feat_rides_title, R.string.feat_rides_value, R.string.feat_rides_never, R.string.feat_rides_off, R.drawable.feat_rides),
    /** Asked when she first talks to Call Saathi. */
    VOICE(listOf(Perm.MICROPHONE),
        R.string.feat_voice_title, R.string.feat_voice_value, R.string.feat_voice_never, R.string.feat_voice_off, R.drawable.feat_voice),
}

/** The permissions this feature still needs on this phone, in the order she's asked. Empty when it's on. */
internal fun missingFor(f: Feature, granted: Map<Perm, Boolean>, sdk: Int = Build.VERSION.SDK_INT, oem: Oem = deviceOem()): List<Perm> {
    val visible = visiblePerms(sdk, oem)
    return f.perms.filter { it in visible && granted[it] != true }
}

/** The first feature Home should offer to turn on, most important first; null when all of them are on. Voice is never nagged. */
internal fun firstOffFeature(granted: Map<Perm, Boolean>, sdk: Int = Build.VERSION.SDK_INT, oem: Oem = deviceOem()): Feature? =
    listOf(Feature.ALERTS, Feature.WATCH, Feature.LOCK_SCREEN, Feature.RIDES).firstOrNull { missingFor(it, granted, sdk, oem).isNotEmpty() }

/**
 * One feature's ask: the illustration, what she gets, each permission it needs with a tick once allowed, and one
 * button that opens the next Android prompt. A phone maker's own switch shows its steps in place. What Saathi never
 * does comes last, quietly. The host adds "Not now" / "Continue".
 */
@Composable
internal fun FeatureAskContent(feature: Feature, granted: Map<Perm, Boolean>, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val c = Saathi.colors
    val ask = rememberPermAsker(onRefresh)
    val needed = feature.perms.filter { it in visiblePerms() }
    val missing = missingFor(feature, granted)
    val next = missing.firstOrNull()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painterResource(feature.art), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(MaterialTheme.shapes.large),
        )
        Text(stringResource(feature.title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(feature.value), style = MaterialTheme.typography.bodyLarge, color = c.fg2)

        // What it takes, step by step, so each Android prompt arrives expected.
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            needed.forEachIndexed { i, perm ->
                val on = granted[perm] == true
                Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), tint = c.ok)
                    else Text("${i + 1}", style = MaterialTheme.typography.labelMedium,
                        color = if (perm == next) MaterialTheme.colorScheme.onPrimary else c.fg2,
                        modifier = Modifier.size(20.dp).clip(CircleShape)
                            .background(if (perm == next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(top = 1.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(perm.title), style = MaterialTheme.typography.bodyMedium,
                        color = if (on) c.fg2 else MaterialTheme.colorScheme.onBackground)
                }
            }
        }

        when (next) {
            null -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = c.ok)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.feat_all_set), style = MaterialTheme.typography.titleMedium, color = c.ok)
            }
            // Android can't tell whether her phone maker's switch is on, so its steps show here and she says when it's done.
            Perm.KEEP_RUNNING -> KeepRunningCard(deviceOem(), false, onOpen = { ask(Perm.KEEP_RUNNING) }, onDone = {
                RunState.setBackgroundDone(ctx, true)
                onRefresh()
            })
            else -> {
                // "Allow all the time" lives in Settings, not a dialog: say what to tap before sending her there.
                if (next == Perm.LOCATION_ALWAYS) Text(stringResource(R.string.feat_always_hint),
                    style = MaterialTheme.typography.bodyMedium, color = c.fg2)
                Button(
                    onClick = { ask(next) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        if (next == missing.first() && missing.size == needed.size) stringResource(R.string.feat_turn_on)
                        else stringResource(R.string.feat_next, stringResource(next.title)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        Text(stringResource(feature.never), style = MaterialTheme.typography.bodySmall, color = c.fg2, modifier = Modifier.padding(top = 4.dp))
    }
}
