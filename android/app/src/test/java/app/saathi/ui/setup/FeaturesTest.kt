package app.saathi.ui.setup

import app.saathi.core.Oem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeaturesTest {
    private fun all(on: Boolean) = Perm.values().associateWith { on }

    @Test
    fun alertsNeedOnlyTextsAndNotifications() {
        assertEquals(listOf(Perm.SMS, Perm.NOTIFICATIONS), missingFor(Feature.ALERTS, all(false), sdk = 34, oem = Oem.OTHER))
    }

    @Test
    fun olderAndroidHasNoNotificationOrLockScreenPrompt() {
        assertEquals(listOf(Perm.SMS), missingFor(Feature.ALERTS, all(false), sdk = 31, oem = Oem.OTHER))
        assertEquals(emptyList<Perm>(), missingFor(Feature.LOCK_SCREEN, all(false), sdk = 31, oem = Oem.OTHER))
    }

    @Test
    fun watchingAsksInOrderAndShowsTheMakerSwitchOnlyWhereItExists() {
        assertEquals(listOf(Perm.LOCATION, Perm.LOCATION_ALWAYS, Perm.BACKGROUND),
            missingFor(Feature.WATCH, all(false), sdk = 34, oem = Oem.OTHER))
        assertEquals(listOf(Perm.LOCATION, Perm.LOCATION_ALWAYS, Perm.BACKGROUND, Perm.KEEP_RUNNING),
            missingFor(Feature.WATCH, all(false), sdk = 34, oem = Oem.XIAOMI))
    }

    @Test
    fun homeOffersTheMostImportantOffFeatureAndNeverNagsAboutVoice() {
        assertEquals(Feature.ALERTS, firstOffFeature(all(false), sdk = 34, oem = Oem.OTHER))
        val alertsOn = all(false) + mapOf(Perm.SMS to true, Perm.NOTIFICATIONS to true)
        assertEquals(Feature.WATCH, firstOffFeature(alertsOn, sdk = 34, oem = Oem.OTHER))
        assertNull(firstOffFeature(all(true) + (Perm.MICROPHONE to false), sdk = 34, oem = Oem.OTHER))
    }
}
