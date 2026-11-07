package app.saathi.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.saathi.R
import app.saathi.data.RunState
import app.saathi.trip.TripService
import app.saathi.ui.setup.Feature
import app.saathi.ui.setup.FeatureAskContent
import app.saathi.ui.setup.missingFor
import app.saathi.ui.setup.rememberLivePerms
import app.saathi.ui.theme.Saathi
import app.saathi.ui.theme.SaathiTheme

/**
 * Asks for one feature at a time, at the moment she needs it (her first trip, Call Saathi, a Home line), instead
 * of every permission at once during setup. Shows each feature in [EXTRA_FEATURES] in turn; "Not now" moves on and
 * is never held against her. If it was opened by a trip start, the trip starts when she's through, whatever she chose.
 */
class FeatureAskActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_FEATURES = "features"
        private const val EXTRA_START_MODE = "start_mode"
        private const val EXTRA_START_PLATE = "start_plate"

        fun intent(ctx: Context, features: List<Feature>, startMode: String? = null, startPlate: String? = null): Intent =
            Intent(ctx, FeatureAskActivity::class.java)
                .putExtra(EXTRA_FEATURES, features.map { it.name }.toTypedArray())
                .putExtra(EXTRA_START_MODE, startMode).putExtra(EXTRA_START_PLATE, startPlate)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val features = intent.getStringArrayExtra(EXTRA_FEATURES).orEmpty().mapNotNull { runCatching { Feature.valueOf(it) }.getOrNull() }
        if (features.isEmpty()) { finishAll(); return }
        setContent {
            SaathiTheme {
                var index by rememberSaveable { mutableIntStateOf(0) }
                val live = rememberLivePerms()
                val feature = features[index.coerceIn(features.indices)]
                val on = missingFor(feature, live.granted).isEmpty()
                val last = index >= features.lastIndex
                fun next() {
                    RunState.markAsked(this, feature.name)
                    if (last) finishAll() else index++
                }
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
                    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
                        FeatureAskContent(feature, live.granted, live.refresh)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Saathi.colors.hair))
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                        if (on) FilledTonalButton(::next, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(20.dp)) {
                            Text(stringResource(if (last) R.string.feat_done else R.string.feat_continue), style = MaterialTheme.typography.titleMedium)
                        } else TextButton(::next, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.feat_not_now))
                        }
                    }
                }
            }
        }
    }

    /** Whatever she chose, a trip she started still starts: help works without any of this. */
    private fun finishAll() {
        intent.getStringExtra(EXTRA_START_MODE)?.let { mode ->
            startForegroundService(TripService.intent(this, TripService.ACTION_START_TRIP)
                .putExtra(TripService.EXTRA_MODE, mode).putExtra(TripService.EXTRA_PLATE, intent.getStringExtra(EXTRA_START_PLATE)))
        }
        finish()
    }
}
