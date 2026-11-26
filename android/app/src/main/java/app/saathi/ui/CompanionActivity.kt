package app.saathi.ui

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import app.saathi.alert.AlertManager
import androidx.compose.ui.res.stringResource
import app.saathi.R
import app.saathi.core.Reason
import app.saathi.core.languagesFor
import app.saathi.data.Api
import app.saathi.trip.TripState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The companion call: she talks out loud, Saathi answers like an elder sister, names landmarks,
 * gives one next step, and raises the alert when she asks for help. Push-to-talk, or type.
 */
class CompanionActivity : ComponentActivity() {
    private val lines = mutableStateListOf<Pair<String, String>>() // role to text
    private val listening = mutableStateOf(false)
    private val offline = mutableStateOf(false)
    private val typed = mutableStateOf("")
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private lateinit var lang: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        AlertManager.init(this)
        val p = TripState.now.place
        lang = languagesFor(p.countryCode ?: "IN", p.state).let { if (it.first() == "hi-IN") "hi-IN" else it.first() }
        tts = TextToSpeech(this) { ok ->
            if (ok == TextToSpeech.SUCCESS) say("I'm here. Talk to me normally, out loud.")
        }
        if (SpeechRecognizer.isRecognitionAvailable(this)) recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    listening.value = false
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { send(it) }
                }
                override fun onError(error: Int) { listening.value = false }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        setContent { app.saathi.ui.theme.SaathiTheme(dark = true) {
            Column(Modifier.fillMaxSize().background(Color(0xFF0D1222)).systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.companion_title), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(if (offline.value) R.string.companion_offline else R.string.companion_online),
                    color = if (offline.value) Color(0xFF8FA2E8) else Color(0xFFAAB2CC))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lines) { (role, text) ->
                        Text(text, color = if (role == "saathi") Color(0xFF8FA2E8) else Color.White, fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth().padding(start = if (role == "saathi") 0.dp else 40.dp))
                    }
                }
                if (TripState.now.alertActive) Text(stringResource(R.string.companion_told, TripState.now.told.joinToString(", ")), color = Color(0xFFFFDAD5))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(typed.value, { typed.value = it }, Modifier.weight(1f), singleLine = true,
                        label = { Text(stringResource(R.string.companion_type), color = Color(0xFFAAB2CC)) })
                    Button(onClick = { if (typed.value.isNotBlank()) { send(typed.value); typed.value = "" } }) { Text(stringResource(R.string.companion_send)) }
                }
                Box(
                    Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (listening.value) Color(0xFF25336B) else Color(0xFF2E3F86))
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = { startListening(); tryAwaitRelease(); recognizer?.stopListening() })
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(if (listening.value) R.string.companion_listening else R.string.companion_hold), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { AlertManager.raise(Reason.COMPANION) }, Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC7372F))) { Text(stringResource(R.string.action_help)) }
                    // Speak for me button is off until the feature is validated.
                    // Button(onClick = { startActivity(Intent(this@CompanionActivity, SpeakForMeActivity::class.java)) }, Modifier.weight(1f),
                    //     colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8FA2E8), contentColor = Color(0xFF0D1222))) { Text(stringResource(R.string.tile_speak)) }
                    Button(onClick = { finish() }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF252F52))) { Text(stringResource(R.string.companion_end)) }
                }
            }
        } }
    }

    private fun startListening() {
        // The first time she holds to talk, say what the microphone is for, on its own screen; typing still works.
        if (!app.saathi.ui.setup.granted(this, app.saathi.ui.setup.Perm.MICROPHONE)) {
            startActivity(FeatureAskActivity.intent(this, listOf(app.saathi.ui.setup.Feature.VOICE)))
            return
        }
        val r = recognizer ?: return
        listening.value = true
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang))
    }

    private fun send(text: String) {
        lines += "her" to text
        val history = lines.toList()
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { Api.companion(text, lang, history) }
            if (r == null) {
                offline.value = true
                if (app.saathi.core.asksForHelp(text)) AlertManager.raise(Reason.COMPANION)
                return@launch
            }
            offline.value = false
            lines += "saathi" to r.reply
            say(r.reply)
            if (r.raiseAlert) AlertManager.raise(Reason.COMPANION)
        }
    }

    private fun say(text: String) {
        val t = tts ?: return
        t.setLanguage(Locale.forLanguageTag(lang))
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply")
    }

    override fun onDestroy() {
        tts?.shutdown(); recognizer?.destroy()
        super.onDestroy()
    }
}
