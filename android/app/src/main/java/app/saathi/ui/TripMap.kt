package app.saathi.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import app.saathi.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.MaterialTheme
import app.saathi.trip.UiState
import app.saathi.ui.theme.Saathi
import app.saathi.ui.theme.ajrakhStar
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline

/**
 * The calm map above the trip sheet: her path so far and where she is. At night the tiles are
 * inverted and dimmed into the indigo ground. With no location yet, an empty indigo field.
 */
@Composable
fun TripMap(s: UiState, modifier: Modifier = Modifier) {
    val c = Saathi.colors
    val scheme = MaterialTheme.colorScheme
    val here = s.lastFix
    // The expected route draws itself in when it arrives while she's looking: a trip picked up on its own,
    // or its route found a moment later. Already there when the map first shows, it is simply there.
    val routeShown = s.onTrip && s.route.size > 1
    val wasShown = remember { booleanArrayOf(routeShown) }
    val draw = remember { Animatable(1f) }
    val drawMs = motionMs(700)
    LaunchedEffect(routeShown) {
        if (routeShown && !wasShown[0] && drawMs > 0) { draw.snapTo(0f); draw.animateTo(1f, tween(drawMs, easing = Arrive)) }
        wasShown[0] = routeShown
    }
    BoxWithConstraints(modifier.clipToBounds().background(scheme.surfaceContainerHigh)) {
        if (here == null) {
            Canvas(Modifier.size(64.dp).align(Alignment.Center).alpha(0.18f)) { ajrakhStar(c.starOn) }
        } else {
            // While she is watched, her line is the one bright thing on the map; afterwards it settles to ink.
            val line = if (s.onTrip) c.tripLine.toArgb() else c.fg3.toArgb()
            val casing = scheme.background.toArgb()
            val me = if (s.onTrip) c.tripLine.toArgb() else scheme.primary.toArgb()
            val alertColor = c.help.toArgb()
            AndroidView(
                factory = { ctx ->
                    Configuration.getInstance().userAgentValue = ctx.packageName
                    MapView(ctx).apply {
                        saathiStyle(c.isDark)
                        setMultiTouchControls(false)
                        isClickable = false
                        controller.setZoom(15.5)
                    }
                },
                update = { map ->
                    map.overlays.clear()
                    val dp = map.context.resources.displayMetrics.density
                    // The route Saathi expects, faint, in the same hue as her line.
                    if (routeShown) map.overlays += Polyline(map).apply {
                        // Reading draw.value here re-runs this block on every frame of the draw-in, then stops.
                        val upTo = if (draw.value >= 1f) s.route.size else (s.route.size * draw.value).toInt().coerceIn(2, s.route.size)
                        setPoints(s.route.take(upTo).map { GeoPoint(it.lat, it.lng) })
                        outlinePaint.apply { color = (line and 0x00FFFFFF) or 0x55000000; strokeWidth = 4f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                    }
                    val pts = s.trail.map { GeoPoint(it.lat, it.lng) }
                    if (pts.size > 1) {
                        // The watched stretch: one plain bright line on a casing of the ground colour, so it reads over any street.
                        map.overlays += Polyline(map).apply {
                            setPoints(pts)
                            outlinePaint.apply { color = casing; strokeWidth = 7.5f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                        }
                        map.overlays += Polyline(map).apply {
                            setPoints(pts)
                            outlinePaint.apply { color = line; strokeWidth = 4.5f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                        }
                    }
                    // Stars mark only where an alert was raised.
                    map.overlays += AlertStars(s.alertFixes.map { GeoPoint(it.lat, it.lng) }, alertColor)
                    val p = GeoPoint(here.lat, here.lng)
                    map.addYouMarker(p, me)
                    // Keep her in the upper half, clear of the sheet.
                    map.controller.setCenter(GeoPoint(here.lat - 0.0016, here.lng))
                    map.invalidate()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Let the map fall away into the sheet's ground.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to scheme.background.copy(alpha = 0.55f), 0.18f to scheme.background.copy(alpha = 0f),
            0.7f to scheme.background.copy(alpha = 0f), 1f to scheme.background,
        )))
        // Credit for the map, and for the route when Ola Maps drew it: both licences ask for it to be seen.
        if (here != null) Text(
            stringResource(if (routeShown) R.string.map_credit_route else R.string.map_credit),
            style = MaterialTheme.typography.labelSmall, color = c.fg2,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = maxHeight * 0.3f)
                // On its own ground, so it reads over streets and her route alike.
                .background(scheme.background.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
