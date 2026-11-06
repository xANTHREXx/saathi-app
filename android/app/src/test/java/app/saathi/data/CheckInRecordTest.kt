package app.saathi.data

import app.saathi.core.EventKind
import app.saathi.core.TripEvent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckInRecordTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val stop = TripEvent(EventKind.LONG_STOP, "stopped 5 min", 1_792_600_000, 5)

    @Test
    fun recordsFromBeforeCheckInsStillLoad() {
        val old = """{"caseId":"SA-1","createdAt":1792600000,"mode":"AUTO","alertEntries":[{"at":1792600100,"told":["Amma"],"reason":"NO_RESPONSE"}]}"""
        val r = json.decodeFromString<TripRecord>(old)
        assertEquals(emptyList<CheckInEntry>(), r.checkIns)
        assertNull(r.alertEntries.single().cause)
    }

    @Test
    fun checkInsAndTheirCauseRoundTrip() {
        val r = TripRecord(
            caseId = "SA-2", createdAt = 1_792_600_000, mode = "AUTO",
            checkIns = listOf(CheckInEntry(1_792_600_300, stop, answeredAt = 1_792_600_305), CheckInEntry(1_792_600_900, stop, alerted = true)),
            alertEntries = listOf(AlertLogEntry(1_792_600_910, listOf("Amma"), reason = "NO_RESPONSE", cause = stop)),
        )
        assertEquals(r, json.decodeFromString<TripRecord>(json.encodeToString(r)))
    }
}
