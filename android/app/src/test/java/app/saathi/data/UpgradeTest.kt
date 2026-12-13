package app.saathi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradeTest {
    @Test fun `new install gets usage stats on and no What's New`() {
        val s = upgrade(Settings(), 5)
        assertTrue(s.usageStats)
        assertEquals(5, s.whatsNewSeen)
        assertFalse(whatsNewDue(s.copy(onboarded = true), 5))
    }

    @Test fun `older install never asked turns usage stats on`() {
        val before = Settings(onboarded = true, usageStats = false, consentAsked = false)
        val s = upgrade(before, 5)
        assertTrue(s.usageStats)
        assertTrue(s.usageDefaultSet)
    }

    @Test fun `older install that said no keeps its no`() {
        val s = upgrade(Settings(onboarded = true, usageStats = false, consentAsked = true), 5)
        assertFalse(s.usageStats)
    }

    @Test fun `usage default applies once, so turning it off later sticks`() {
        val once = upgrade(Settings(onboarded = true, usageStats = false), 5)
        val off = once.copy(usageStats = false)
        assertFalse(upgrade(off, 6).usageStats)
    }

    @Test fun `updated install sees What's New once`() {
        val s = upgrade(Settings(onboarded = true), 5)
        assertTrue(whatsNewDue(s, 5))
        assertFalse(whatsNewDue(s.copy(whatsNewSeen = 5), 5))
    }

    @Test fun `only a newer mandatory release is required`() {
        fun rel(code: Int, mandatory: Boolean) = Api.Release(code, "0.$code", "https://x", "a".repeat(64), "", mandatory)
        assertTrue(AppUpdateManager.isRequired(5, rel(6, true)))
        assertFalse(AppUpdateManager.isRequired(5, rel(6, false)))
        assertFalse(AppUpdateManager.isRequired(5, rel(5, true)))
        assertFalse(AppUpdateManager.isRequired(5, null))
    }
}
