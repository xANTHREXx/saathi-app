package app.saathi.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WrongLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.saathi.BuildConfig
import app.saathi.R
import app.saathi.data.Settings
import app.saathi.data.TelemetryManager
import app.saathi.ui.theme.Saathi
import app.saathi.ui.theme.ajrakhStar
import app.saathi.ui.theme.reduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The header art for What's New and the update screen: indigo cloth block-printed with faint ajrakh stars, and
 * one zari-gold trip line that draws itself from a start station to an arrival that fills in. No star is stamped
 * on the line: on a trip a star means an alert was raised. With Remove animations on it's shown finished.
 */
@Composable
internal fun StarCloth(modifier: Modifier = Modifier, badge: String? = null) {
    val c = Saathi.colors
    val still = reduceMotion()
    val line = remember { Animatable(if (still) 1f else 0f) }
    val arrive = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        delay(180)
        line.animateTo(1f, tween(1200, easing = Arrive))
        arrive.animateTo(1f, tween(MOVE_MS, easing = Arrive))
    }
    val ground = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(modifier.background(ground)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            // The cloth: a staggered lattice of small stars, inked a little darker where the line has passed.
            val step = 32.dp.toPx(); val r = 7.dp.toPx()
            val head = line.value * w * 1.1f
            var y = step * 0.5f; var row = 0
            while (y < h + step) {
                var x = if (row % 2 == 0) step * 0.5f else step
                while (x < w + step) {
                    val inked = ((head - x) / (step * 2)).coerceIn(0f, 1f)
                    ajrakhStar(c.starOff.copy(alpha = (c.starOff.alpha * (0.45f + 0.75f * inked)).coerceAtMost(1f)), Offset(x, y), r)
                    x += step
                }
                y += step * 0.87f; row++
            }
            // The trip: leaves bottom-left, bends once, settles at the arrival on the right.
            val trip = Path().apply {
                moveTo(w * 0.09f, h * 0.74f)
                cubicTo(w * 0.30f, h * 0.98f, w * 0.40f, h * 0.16f, w * 0.60f, h * 0.40f)
                cubicTo(w * 0.72f, h * 0.55f, w * 0.80f, h * 0.36f, w * 0.88f, h * 0.34f)
            }
            val measure = PathMeasure().apply { setPath(trip, false) }
            val drawn = Path()
            measure.getSegment(0f, measure.length * line.value, drawn, true)
            // A soft underlay so the line reads against the lattice.
            drawPath(drawn, ground, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
            drawPath(drawn, c.tripLine, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            // Stations: an open ring where it left, and an arrival ring that fills once the line reaches it.
            val ring = 7.dp.toPx()
            val start = Offset(w * 0.09f, h * 0.74f)
            drawCircle(ground, ring, start)
            drawCircle(c.tripLine, ring, start, style = Stroke(2.5.dp.toPx()))
            val end = Offset(w * 0.88f, h * 0.34f)
            val grow = 1f + 0.35f * (1f - arrive.value)
            drawCircle(ground, ring * 1.3f * grow, end)
            drawCircle(c.tripLine, ring * 1.3f * grow, end, style = Stroke(2.5.dp.toPx()))
            drawCircle(c.tripLine.copy(alpha = arrive.value), ring * 0.75f, end)
        }
        if (badge != null) Text(
            "v$badge",
            Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

private class NewThing(val icon: ImageVector, val title: Int, val body: Int)

private val newIn05 = listOf(
    NewThing(Icons.Rounded.Sms, R.string.whatsnew_reminders_title, R.string.whatsnew_reminders_body),
    NewThing(Icons.Rounded.WrongLocation, R.string.whatsnew_guess_title, R.string.whatsnew_guess_body),
    NewThing(Icons.Rounded.History, R.string.whatsnew_why_title, R.string.whatsnew_why_body),
    NewThing(Icons.Rounded.VerifiedUser, R.string.whatsnew_perms_title, R.string.whatsnew_perms_body),
)

/**
 * Once after an update, on Home: what changed, then the usage-stats default with its switch right there,
 * so turning it off is one tap. Any way she closes it counts as seen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(settings: Settings, onChange: (Settings) -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val c = Saathi.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDone, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            StarCloth(Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.large), badge = BuildConfig.VERSION_NAME)
            Text(
                stringResource(R.string.whatsnew_title), style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 20.dp).semantics { heading() },
            )
            Text(
                stringResource(R.string.whatsnew_sub), style = MaterialTheme.typography.bodyMedium, color = c.fg2,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            newIn05.forEachIndexed { i, thing ->
                Arrives(i) { NewRow(thing.icon, stringResource(thing.title), stringResource(thing.body)) }
            }
            Arrives(newIn05.size) {
                Column {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = c.hair)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(
                            value = settings.usageStats, role = Role.Switch,
                            onValueChange = { on ->
                                if (on) TelemetryManager.releaseHeld(ctx)
                                else { TelemetryManager.clearQueue(ctx); TelemetryManager.dropHeld(ctx) }
                                onChange(settings.copy(usageStats = on))
                            },
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Glyph(Icons.Rounded.Insights)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.whatsnew_usage_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.settings_usage_body), style = MaterialTheme.typography.bodyMedium, color = c.fg2,
                                modifier = Modifier.padding(top = 2.dp))
                        }
                        Switch(checked = settings.usageStats, onCheckedChange = null)
                    }
                }
            }
            Button(
                onClick = { scope.launch { state.hide() }.invokeOnCompletion { onDone() } },
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.whatsnew_done)) }
        }
    }
}

/** Rows rise in one after another, after the line has started drawing. Still when animations are off. */
@Composable
private fun Arrives(index: Int, content: @Composable () -> Unit) {
    val still = reduceMotion()
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        delay(420L + 90L * index)
        p.animateTo(1f, tween(UNFOLD_MS, easing = Arrive))
    }
    Box(Modifier.alpha(p.value).graphicsLayer { translationY = (1f - p.value) * 12.dp.toPx() }) { content() }
}

@Composable
private fun NewRow(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Glyph(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Saathi.colors.fg2, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun Glyph(icon: ImageVector) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp)) }
}
