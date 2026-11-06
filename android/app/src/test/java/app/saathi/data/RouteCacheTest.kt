package app.saathi.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteCacheTest {
    private val day = 86_400L
    private val now = 100 * day
    private fun saved(ageDays: Long) = RouteCache.Entry(emptyList(), 600, now - ageDays * day)

    @Test
    fun routesGoAfterThirtyDays() {
        val all = mapOf("new" to saved(1), "edge" to saved(29), "old" to saved(30), "older" to saved(90))
        assertEquals(setOf("new", "edge"), RouteCache.withinLimit(all, now).keys)
    }
}
