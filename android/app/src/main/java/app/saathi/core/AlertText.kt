package app.saathi.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How help was asked for. [SHORTCUT] is the "Saathi Help" launcher entry (back-tap, long-press); [HEADSET] the earphone button. */
enum class Reason { NO_RESPONSE, POWER_BUTTON, NOTIFICATION, WIDGET_SOS, HOLD, SPEAK_FOR_ME, COMPANION, PLATE_MISMATCH, QS_TILE, SHORTCUT, HEADSET }

private fun phrase(r: Reason) = when (r) {
    Reason.NO_RESPONSE -> "hasn't answered a check-in"
    Reason.POWER_BUTTON, Reason.NOTIFICATION, Reason.WIDGET_SOS, Reason.HOLD, Reason.QS_TILE,
    Reason.SHORTCUT, Reason.HEADSET -> "asked for help"
    Reason.SPEAK_FOR_ME -> "used Speak for me"
    Reason.COMPANION -> "asked for help on a call"
    Reason.PLATE_MISMATCH -> "says the vehicle plate doesn't match the booking"
}

private const val SMS_MAX = 320
private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** The alert SMS. Plain words, under 320 characters, always a map link when there is a fix. */
fun alertText(
    name: String,
    reason: Reason,
    plate: String?,
    event: TripEvent?,
    place: String?,
    fix: Fix?,
    fixAgeS: Long,
    liveUrl: String?,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    fun build(withPlace: Boolean): String = buildString {
        append("Saathi alert: $name ${phrase(reason)}.")
        plate?.let { append(" Vehicle $it.") }
        val what = listOfNotNull(event?.detail, place?.takeIf { withPlace }?.let { "near $it" })
        if (what.isNotEmpty()) append(" Trip: ${what.joinToString(" ")}.")
        fix?.let { append(locationPart(it, fixAgeS, zone)) }
        liveUrl?.let { append(" Live: $it") }
    }
    val full = build(withPlace = true)
    return if (full.length <= SMS_MAX) full else build(withPlace = false).take(SMS_MAX)
}

/** " Location at 9:41 PM: <map link>", marked "(last known)" when the fix is over 2 minutes old. */
private fun locationPart(fix: Fix, fixAgeS: Long, zone: ZoneId): String {
    val time = clock.format(Instant.ofEpochSecond(fix.t).atZone(zone))
    val stale = if (fixAgeS > 120) " (last known)" else ""
    return " Location at $time$stale: https://maps.google.com/?q=" + String.format(Locale.US, "%.5f,%.5f", fix.lat, fix.lng)
}

fun okText(name: String) = "Saathi: false alarm, $name is fine."

/**
 * A reminder while the alert is still going and no one has said they're on it: a single text is easy to miss.
 * Starts "Saathi alert" like the first one, with her newest location.
 */
fun followUpText(name: String, minutes: Int, fix: Fix?, fixAgeS: Long, liveUrl: String?, zone: ZoneId = ZoneId.systemDefault()): String {
    fun build(withLive: Boolean) = buildString {
        append("Saathi alert, reminder: $name still hasn't said she's okay, $minutes min after her alert. Please call her.")
        fix?.let { append(locationPart(it, fixAgeS, zone)) }
        if (withLive) liveUrl?.let { append(" Live: $it") }
    }
    val full = build(withLive = true)
    return if (full.length <= SMS_MAX) full else build(withLive = false).take(SMS_MAX)
}

/** Low battery during a trip. Not an alert: it explains a silence that may follow. */
fun batteryText(name: String, percent: Int, fix: Fix?, fixAgeS: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    buildString {
        append("Saathi: $name's phone battery is at $percent% during a trip.")
        fix?.let { append(locationPart(it, fixAgeS, zone)) }
        append(" If her phone goes quiet, this may be why.")
    }.take(SMS_MAX)

/** Her phone is shutting down during a trip: the last thing it can say. */
fun offText(name: String, batteryDied: Boolean, fix: Fix?, fixAgeS: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    buildString {
        append(if (batteryDied) "Saathi: $name's phone ran out of battery during a trip."
               else "Saathi: $name's phone was switched off during a trip.")
        fix?.let { append(locationPart(it, fixAgeS, zone)) }
    }.take(SMS_MAX)

/** She reached a saved place. Says where and when, nothing more: arriving is not a promise about anything else. */
fun arrivedText(name: String, place: String, atS: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val where = when (val p = place.trim()) {
        "", "Other", "other" -> "a saved place"
        "Home", "Work", "College" -> p.lowercase() // "reached home", "reached work"
        else -> p
    }
    return "Saathi: $name reached $where at ${clock.format(Instant.ofEpochSecond(atS).atZone(zone))}.".take(SMS_MAX)
}

/** What other Saathi users' rides say about a vehicle: [rides] counted, [noneRaised] true only when no ride reported anything. */
data class VehicleNote(val rides: Int, val noneRaised: Boolean, val sample: Boolean)

/**
 * What other Saathi users' rides say about this vehicle, for her only. Counts, never names, and never "safe":
 * a ride where nothing was reported doesn't prove anything. Reports below the flag threshold aren't shown,
 * but then it doesn't claim "none" either. The screen words it in her language.
 * Null when there's nothing to say or the vehicle is flagged (the flag warning covers that).
 */
fun vehicleNote(rides: Int, reports: Int, flagged: Boolean, sample: Boolean): VehicleNote? {
    if (flagged || rides <= 0) return null
    return VehicleNote(rides, noneRaised = reports == 0, sample = sample)
}
