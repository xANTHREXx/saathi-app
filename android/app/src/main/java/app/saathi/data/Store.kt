package app.saathi.data

import android.content.Context
import app.saathi.core.Contact
import app.saathi.core.SavedPlace
import app.saathi.core.TripEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Settings(
    val name: String = "",
    val contacts: List<Contact> = emptyList(),
    val places: List<SavedPlace> = emptyList(),
    val phraseKey: String = "touched",
    /** Power-button presses that raise help; 0 is off. Off at first, since many phones use quick presses themselves. */
    val powerPresses: Int = 0,
    val communityConsent: Boolean = false,
    /** Whether she has been asked about community sharing. */
    val consentAsked: Boolean = false,
    val onboarded: Boolean = false,
    /** Send scrubbed crash reports. On unless she turns it off. */
    val crashReports: Boolean = true,
    /**
     * Send anonymous usage events. On from 0.5 unless she turns it off; anyone who said no on the
     * after-first-trip card before 0.5 keeps that no (see [upgrade]).
     */
    val usageStats: Boolean = true,
    /** [upgrade] has applied the 0.5 usage-stats default to this install. */
    val usageDefaultSet: Boolean = false,
    /** The newest versionCode whose What's New sheet she has seen. Set to the installed one during setup. */
    val whatsNewSeen: Int = 0,
    /** A test phone's data is kept out of real numbers. Null until set: debug builds count as test phones, release builds don't. */
    val testDevice: Boolean? = null,
    /** Home's "Two more things" card: she opened a message to her contacts about Saathi. We can't know it was sent. */
    val contactsToldAsked: Boolean = false,
    /** ...and the help tile was added to Quick Settings, or she said it is done. */
    val tileAsked: Boolean = false,
    /** She chose "Not now" on that card. */
    val readyCardDismissed: Boolean = false,
    /** Contacts already sent the "I've added you to Saathi" text from her SIM, by [app.saathi.core.introKey]. */
    val introduced: List<String> = emptyList(),
    /** During a trip, text her contacts when the battery reaches 5% or the phone is switched off. */
    val dyingPhoneText: Boolean = true,
    /** The "Check on me" length she picked last, in minutes. */
    val checkMinutes: Int = 20,
    /** Text her contacts when a trip reaches the saved place it was headed to. Off: a routine text every trip teaches them to skim. */
    val arrivalText: Boolean = false,
    /** On a trip, three quick presses of the earphone button ask for help (5 s to undo). Off until she turns it on. */
    val headsetHelp: Boolean = false,
)

/**
 * One-time changes when the app starts on a new version.
 * - Usage stats become on by default, except for anyone who was asked before and left them off.
 * - A phone still in setup counts as having seen What's New, so a fresh install never gets the sheet.
 */
fun upgrade(s: Settings, versionCode: Int): Settings {
    var out = s
    if (!out.usageDefaultSet) out = out.copy(usageStats = out.usageStats || !out.consentAsked, usageDefaultSet = true)
    if (!out.onboarded && out.whatsNewSeen < versionCode) out = out.copy(whatsNewSeen = versionCode)
    return out
}

/** What's New is due: she finished setup on an older version and hasn't seen this one's sheet. */
fun whatsNewDue(s: Settings, versionCode: Int): Boolean = s.onboarded && s.whatsNewSeen < versionCode

@Serializable
data class Evidence(val name: String, val sha256: String, val receivedAt: Long)

/**
 * One alert in a record's history: when it went out, who was told, whether it was her manual "Try again", and how
 * help was asked ([reason] is a [app.saathi.core.Reason] name; null on records from before it was kept).
 */
@Serializable
data class AlertLogEntry(
    val at: Long, val told: List<String>, val retry: Boolean = false, val reason: String? = null,
    /** For a check-in she didn't answer: what made Saathi ring. */
    val cause: TripEvent? = null,
    /** A reminder text while the alert was still going and no one had said they were on it. */
    val followUp: Boolean = false,
)

/**
 * [AlertLogEntry.reason] for contacts who tapped "I'm on it" on the live page; [AlertLogEntry.told] holds their names.
 * Nothing was sent to them: it's what they said back.
 */
const val ON_IT = "ON_IT"

/**
 * One time Saathi rang to ask "Are you okay?": what made it ring ([cause]), and how it ended, either when she said
 * okay ([answeredAt]) or that no answer came and her contacts were texted ([alerted]). Kept so she can see later why
 * her phone rang.
 */
@Serializable
data class CheckInEntry(val at: Long, val cause: TripEvent, val answeredAt: Long? = null, val alerted: Boolean = false)

/** [TripRecord.mode] for a check-in she answered with no trip running (the "Check on me" timer). */
const val CHECKIN_RECORD = "CHECKIN"

/**
 * [TripRecord.mode] for an alert raised with no trip running. It is a record of its own, so it isn't lost and isn't
 * attached to whatever trip comes next.
 */
const val ALERT_RECORD = "ALERT"

/** She texted these contacts "I've added you to Saathi", at [at] (epoch seconds). */
@Serializable
data class IntroRecord(val at: Long, val to: List<String>)

private val LEGACY_ALERT = Regex("""^([A-Z_]+) at (\d+): told ?(.*)$""")

/** Records from before 0.3 kept raw log lines ("NO_RESPONSE at 1792604360: told Chinu"); read them back as entries. */
fun legacyAlertEntry(line: String): AlertLogEntry? {
    val m = LEGACY_ALERT.matchEntire(line.trim()) ?: return null
    val told = m.groupValues[3].split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val retry = m.groupValues[1] == "RETRY"
    return AlertLogEntry(m.groupValues[2].toLong(), told, retry = retry, reason = m.groupValues[1].takeUnless { retry })
}

@Serializable
data class TripRecord(
    val caseId: String,
    val createdAt: Long,
    val mode: String,
    val app: String? = null,
    val plate: String? = null,
    val events: List<String> = emptyList(),
    val alerts: List<String> = emptyList(),
    /** The same events and alerts as data, so the trips list can word them in her language. Empty on older records. */
    val eventItems: List<TripEvent> = emptyList(),
    val alertEntries: List<AlertLogEntry> = emptyList(),
    /** Every time Saathi rang to check on her, with why and how it ended. Empty on records from before it was kept. */
    val checkIns: List<CheckInEntry> = emptyList(),
    val plateCheck: String? = null,
    val evidence: List<Evidence> = emptyList(),
    val seal: String? = null,
    val feltOff: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val endedAt: Long? = null,
    /** Saved-place labels the trip started at and was headed to, when known. */
    val from: String? = null,
    val to: String? = null,
)

/** Small JSON files in the app's private storage. */
object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    fun settings(ctx: Context): Settings =
        runCatching { json.decodeFromString<Settings>(file(ctx, "settings.json").readText()) }
            .getOrDefault(Settings())

    fun save(ctx: Context, s: Settings) = file(ctx, "settings.json").writeText(json.encodeToString(s))

    fun records(ctx: Context): List<TripRecord> =
        runCatching { json.decodeFromString<List<TripRecord>>(file(ctx, "records.json").readText()) }
            .getOrDefault(emptyList())

    fun saveRecord(ctx: Context, r: TripRecord) {
        val all = records(ctx).filterNot { it.caseId == r.caseId } + r
        file(ctx, "records.json").writeText(json.encodeToString(all))
    }

    fun intros(ctx: Context): List<IntroRecord> =
        runCatching { json.decodeFromString<List<IntroRecord>>(file(ctx, "intros.json").readText()) }.getOrDefault(emptyList())

    fun addIntro(ctx: Context, r: IntroRecord) = file(ctx, "intros.json").writeText(json.encodeToString(intros(ctx) + r))

    fun deleteRecord(ctx: Context, caseId: String) {
        file(ctx, "records.json").writeText(json.encodeToString(records(ctx).filterNot { it.caseId == caseId }))
    }

    private fun file(ctx: Context, name: String) = File(ctx.filesDir, name)
}
