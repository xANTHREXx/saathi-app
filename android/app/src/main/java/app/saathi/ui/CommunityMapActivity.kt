package app.saathi.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.saathi.R
import app.saathi.core.Fix
import app.saathi.core.Report
import app.saathi.core.areaNote
import app.saathi.data.Api
import app.saathi.trip.TripState
import app.saathi.ui.theme.Saathi
import app.saathi.ui.theme.SaathiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/**
 * Where women have reported trouble, as warmth on a quiet indigo map. Counts only; no names, no
 * exact places. The map runs edge to edge; everything else floats over it in the map-chip family.
 */
class CommunityMapActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Configuration.getInstance().userAgentValue = packageName
        setContent { SaathiTheme { CommunityMap(onBack = { finish() }) } }
    }

    @Composable
    private fun CommunityMap(onBack: () -> Unit) {
        val scheme = MaterialTheme.colorScheme
        val c = Saathi.colors
        var data by remember { mutableStateOf<Pair<Boolean, List<Api.Pt>>?>(null) }
        var failed by remember { mutableStateOf(false) }
        var attempt by remember { mutableStateOf(0) }
        var nightOnly by remember { mutableStateOf(true) }
        var map by remember { mutableStateOf<MapView?>(null) }
        LaunchedEffect(attempt) {
            failed = false
            data = withContext(Dispatchers.IO) { Api.communityPoints() }
            failed = data == null
        }
        DisposableEffect(Unit) { onDispose { map?.onDetach() } }

        val fix = TripState.now.lastFix
        val here = fix ?: Fix(12.9250, 77.6200, 0)
        val pts = data?.second?.filter { !nightOnly || it.band == 7 || it.band == 0 } ?: emptyList()
        val note = data?.second?.let { all -> areaNote(all.map { Report(it.lat, it.lng, it.band) }, here, nightOnly) }
        val loading = data == null && !failed
        val heat = c.help.toArgb()
        val me = scheme.primary.toArgb()

        Box(Modifier.fillMaxSize().background(scheme.surfaceContainerHigh)) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        saathiStyle(c.isDark)
                        setMultiTouchControls(true)
                        minZoomLevel = 9.0
                        controller.setZoom(14.0)
                        controller.setCenter(GeoPoint(here.lat, here.lng))
                    }.also { map = it }
                },
                update = { m ->
                    m.overlays.clear()
                    if (pts.isNotEmpty()) m.overlays += BandHeatOverlay(pts.map { GeoPoint(it.lat, it.lng) }, heat)
                    if (fix != null) m.addYouMarker(GeoPoint(fix.lat, fix.lng), me)
                    m.invalidate()
                },
                modifier = Modifier.fillMaxSize(),
            )

            // The title block: back, name, what the map is, and the one filter.
            MapPanel(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()) {
                Row(Modifier.padding(start = 4.dp, end = 18.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.map_back)) }
                    Text(stringResource(R.string.map_title), style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface, modifier = Modifier.weight(1f))
                    if (data?.first == true) Text(stringResource(R.string.map_sample), style = MaterialTheme.typography.labelSmall,
                        color = scheme.onPrimaryContainer,
                        modifier = Modifier.background(scheme.primaryContainer, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) {
                    Text(stringResource(R.string.map_sub), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(true to R.string.map_after_9, false to R.string.map_all_day).forEach { (night, label) ->
                            FilterChip(
                                selected = nightOnly == night, onClick = { nightOnly = night },
                                label = { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) },
                                shape = RoundedCornerShape(18.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primaryContainer, selectedLabelColor = scheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }
                }
                // Loading is a hairline under the panel, not a spinner over the map.
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = scheme.primary, trackColor = scheme.surfaceContainerHigh)
            }

            // The foot: legend and recentre, what is near her, the map credit.
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MapPanel(shape = RoundedCornerShape(18.dp)) {
                        Row(Modifier.height(36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.map_legend_less), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            // The three bands the map draws, as steps rather than a gradient, each with its contour edge.
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf(0.18f to 0.55f, 0.32f to 0.75f, 0.48f to 0.94f).forEach { (fill, edge) ->
                                    Box(Modifier.width(16.dp).height(10.dp).clip(RoundedCornerShape(3.dp))
                                        .background(c.help.copy(alpha = fill)).border(1.dp, c.help.copy(alpha = edge), RoundedCornerShape(3.dp)))
                                }
                            }
                            Text(stringResource(R.string.map_legend_more), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val label = stringResource(R.string.map_recenter)
                    IconButton(
                        { map?.controller?.animateTo(GeoPoint(here.lat, here.lng), 14.5, 450L) },
                        Modifier.size(48.dp).clip(CircleShape).background(scheme.surfaceContainerLow.copy(alpha = 0.97f))
                            .border(1.dp, c.hair, CircleShape),
                    ) { Icon(Icons.Rounded.MyLocation, label, tint = scheme.primary) }
                }
                when {
                    failed -> MapPanel(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.map_offline), style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface, modifier = Modifier.weight(1f))
                            TextButton({ attempt++ }) { Text(stringResource(R.string.map_retry)) }
                        }
                    }
                    note != null -> MapPanel(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Madder is the map's one warm colour, so the note wears it as a mark, not a ground.
                            Box(Modifier.size(10.dp).clip(CircleShape).background(c.help))
                            Text(LocalContext.current.areaNoteText(note), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        }
                    }
                }
                Text(
                    stringResource(R.string.map_credit), style = MaterialTheme.typography.labelSmall, color = c.fg2,
                    modifier = Modifier.background(scheme.background.copy(alpha = 0.72f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
