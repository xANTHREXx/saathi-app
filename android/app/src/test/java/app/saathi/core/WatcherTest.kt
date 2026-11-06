package app.saathi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatcherTest {
    // A straight route north, about 2 km long.
    private val route = listOf(Fix(12.9000, 77.6000, 0), Fix(12.9180, 77.6000, 0))
    private val spot = Fix(12.9050, 77.6000, 0)

    private fun stationary(fromT: Long, count: Int): List<Fix> =
        (0 until count).map { i ->
            // jitter of a few metres, as GPS does
            val j = if (i % 2 == 0) 0.00005 else -0.00005
            Fix(spot.lat + j, spot.lng, fromT + i * 10L)
        }

    private fun feed(w: Watcher, fixes: List<Fix>): List<TripEvent> = fixes.mapNotNull { w.add(it) }

    @Test
    fun longStopAutoFiresAt300s() {
        val w = Watcher(Mode.AUTO, route, durationS = null, startedAt = 0)
        val events = feed(w, stationary(0, 30))
        assertEquals(0, events.size)
        val last = w.add(Fix(spot.lat, spot.lng, 300))
        assertEquals(EventKind.LONG_STOP, last?.kind)
    }

    @Test
    fun longStopBusNeeds600s() {
        val w = Watcher(Mode.BUS, route, durationS = null, startedAt = 0)
        assertEquals(0, feed(w, stationary(0, 31)).size)
        val events = feed(w, stationary(310, 30))
        assertEquals(listOf(EventKind.LONG_STOP), events.map { it.kind })
    }

    // Metres east of the route, in degrees of longitude here.
    private fun east(m: Double) = m / (111_320.0 * Math.cos(Math.toRadians(12.9)))

    /** Leaves the route and drives south, away from where the route ends, 100 m every 10 s. */
    private fun headingAway(fromT: Long = 0, count: Int): List<Fix> =
        (0 until count).map { Fix(12.8990 - it * 0.0009, 77.6000 + east(400.0), fromT + it * 10L) }

    @Test
    fun anotherRoadThatKeepsGettingCloserIsNoDetour() {
        // A parallel road 1.5 km east of the expected one, all the way to the same place: traffic, not a detour.
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val parallel = (0..20).map { Fix(12.9000 + it * 0.0009, 77.6000 + east(1500.0), it * 30L) }
        assertEquals(0, feed(w, parallel).size)
    }

    @Test
    fun headingAwayFromTheDestinationIsADetour() {
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val events = feed(w, headingAway(count = 40))
        assertEquals(listOf(EventKind.OFF_ROUTE), events.map { it.kind })
    }

    @Test
    fun aShortLoopBackIsNoDetour() {
        // A one-way loop: 500 m the wrong way, then back towards the route, in under 4 minutes.
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val out = (0..5).map { Fix(12.8990 - it * 0.0009, 77.6000 + east(400.0), it * 20L) }
        val back = (0..5).map { Fix(12.8945 + it * 0.0009, 77.6000 + east(400.0), 110 + it * 20L) }
        assertEquals(0, feed(w, out + back).size)
    }

    @Test
    fun beingBrieflyFartherAwayDoesNotCount() {
        // 1.2 km back for under 3 minutes, then closer again.
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val out = (0..12).map { Fix(12.8990 - it * 0.0009, 77.6000 + east(400.0), it * 10L) }
        val back = (0..12).map { Fix(12.8882 + it * 0.0009, 77.6000 + east(400.0), 125 + it * 8L) }
        assertEquals(0, feed(w, out + back).size)
    }

    @Test
    fun pulledIntoASideRoadAndGoingNowhereIsADetour() {
        // Off the road but no farther from the destination: circling a side road, 600 m from the route.
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val side = (0..30).map { i ->
            val wiggle = if (i % 2 == 0) 0.0006 else -0.0006
            Fix(12.9050 + wiggle, 77.6000 + east(600.0), i * 10L)
        }
        val events = feed(w, side)
        assertEquals(listOf(EventKind.OFF_ROUTE), events.map { it.kind })
        assertEquals(true, events.single().at in 240L..250L)
    }

    @Test
    fun stuckInTrafficOnTheExpectedRoadIsNoDetour() {
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        val crawl = (0..30).map { i ->
            val wiggle = if (i % 2 == 0) 0.0006 else -0.0006
            Fix(12.9050 + wiggle, 77.6000, i * 10L)
        }
        assertEquals(0, feed(w, crawl).size)
    }

    @Test
    fun lateWhileStillGettingCloserIsTraffic() {
        val w = Watcher(Mode.AUTO, route, durationS = 600, startedAt = 0)
        // 2 km crawled in 30 minutes, well past 600 s + 600 s grace, a little closer every minute.
        val crawl = (0..30).map { Fix(12.9000 + it * 0.0006, 77.6000, it * 60L) }
        assertEquals(0, feed(w, crawl).size)
    }

    @Test
    fun lateAndNoLongerGettingCloserFiresOnce() {
        val w = Watcher(Mode.AUTO, route, durationS = 600, startedAt = 0)
        // Circling a block 2 km out, moving enough not to count as stopped, past due and no closer for 5 minutes.
        val circling = (0..150).map { i ->
            val off = if (i % 2 == 0) 0.001 else -0.001
            Fix(12.9000, 77.6000 + off, i * 10L)
        }
        val events = feed(w, circling)
        assertEquals(listOf(EventKind.LATE), events.map { it.kind })
    }

    @Test
    fun waitingForThePickupNeverRaisesACheckIn() {
        // Driver assigned, 20 minutes away, she stands still. Past the long-stop and the late-arrival limits.
        val w = Watcher(Mode.AUTO, route, durationS = 60, startedAt = 0, waitingForPickup = true)
        val waiting = (0..120).map { Fix(spot.lat, spot.lng, it * 10L) }
        assertEquals(0, feed(w, waiting).size)
        assertEquals(true, w.waiting)
    }

    @Test
    fun rideStartedNotificationStartsTheWatching() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0, waitingForPickup = true)
        assertEquals(0, feed(w, (0..60).map { Fix(spot.lat, spot.lng, it * 10L) }).size)
        w.rideStarted(600)
        assertEquals(false, w.waiting)
        assertEquals(0, feed(w, (0..29).map { Fix(spot.lat, spot.lng, 600 + it * 10L) }).size)
        assertEquals(EventKind.LONG_STOP, w.add(Fix(spot.lat, spot.lng, 900))?.kind)
    }

    @Test
    fun movingOffStartsTheWatchingWithoutANotification() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0, waitingForPickup = true)
        assertNull(w.add(Fix(spot.lat, spot.lng, 0)))
        assertNull(w.add(Fix(spot.lat + 0.002, spot.lng, 600))) // 220 m: one fix could be a GPS jump
        assertEquals(true, w.waiting)
        assertNull(w.add(Fix(spot.lat + 0.003, spot.lng, 610)))
        assertEquals(false, w.waiting)
    }

    @Test
    fun oneGpsJumpDoesNotEndTheWait() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0, waitingForPickup = true)
        w.add(Fix(spot.lat, spot.lng, 0))
        w.add(Fix(spot.lat + 0.003, spot.lng, 10))
        w.add(Fix(spot.lat, spot.lng, 20))
        w.add(Fix(spot.lat + 0.003, spot.lng, 30))
        assertEquals(true, w.waiting)
    }

    @Test
    fun lateCountsFromTheRideNotFromTheBooking() {
        val w = Watcher(Mode.AUTO, route, durationS = 600, startedAt = 0, waitingForPickup = true)
        w.add(Fix(12.9000, 77.6000, 0))
        w.rideStarted(1800)
        // Due at 1800 + 600 + 600 grace. Booked 40 minutes ago, but the ride itself is on time.
        assertEquals(0, feed(w, (0..30).map { i ->
            val off = if (i % 2 == 0) 0.001 else -0.001
            Fix(12.9000, 77.6000 + off, 1800 + i * 40L)
        }).size)
    }

    @Test
    fun aRouteThatArrivesLateKeepsTheRideClock() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0, waitingForPickup = true)
        w.rideStarted(1800)
        w.plan(route, durationS = 600, from = 0)
        assertEquals(0, feed(w, (0..30).map { i ->
            val off = if (i % 2 == 0) 0.001 else -0.001
            Fix(12.9000, 77.6000 + off, 1800 + i * 40L)
        }).size)
    }

    @Test
    fun aRideThatNeverCameIsGivenUpOn() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0, waitingForPickup = true)
        w.add(Fix(spot.lat, spot.lng, 0))
        assertEquals(false, w.waitedOut(44 * 60))
        assertEquals(true, w.waitedOut(45 * 60))
        w.rideStarted(46 * 60)
        assertEquals(false, w.waitedOut(90 * 60))
    }

    @Test
    fun aTripSheStartedHerselfIsWatchedFromTheStart() {
        val w = Watcher(Mode.AUTO, emptyList(), durationS = null, startedAt = 0)
        assertEquals(false, w.waiting)
        assertEquals(1, feed(w, stationary(0, 31)).size)
    }

    @Test
    fun noRepeatUntilReset() {
        val w = Watcher(Mode.AUTO, route, durationS = null, startedAt = 0)
        assertEquals(1, feed(w, stationary(0, 31)).size)
        assertEquals(0, feed(w, stationary(310, 20)).size)
        w.reset()
        assertEquals(0, feed(w, stationary(510, 30)).size)
        assertEquals(EventKind.LONG_STOP, w.add(Fix(spot.lat, spot.lng, 810))?.kind)
    }

    @Test
    fun noRouteStillDetectsLongStop() {
        val w = Watcher(Mode.WALK, emptyList(), durationS = null, startedAt = 0)
        val events = feed(w, stationary(0, 31))
        assertEquals(listOf(EventKind.LONG_STOP), events.map { it.kind })
    }

    @Test
    fun detailIsPlainEnglish() {
        val w = Watcher(Mode.AUTO, route, durationS = null, startedAt = 0)
        val e = feed(w, stationary(0, 31)).single()
        assertEquals("stopped 5 min", e.detail)
    }

    @Test
    fun longStopCarriesItsMinutes() {
        val w = Watcher(Mode.AUTO, route, durationS = null, startedAt = 0)
        val e = feed(w, stationary(0, 31)).single()
        assertEquals(5, e.value)
    }

    @Test
    fun planMidTripTurnsOnRouteChecks() {
        val w = Watcher(Mode.CAB, emptyList(), durationS = null, startedAt = 0)
        assertEquals(0, feed(w, headingAway(count = 40)).size)
        w.plan(route, durationS = null, from = 400)
        val later = headingAway(fromT = 400, count = 40)
        assertEquals(listOf(EventKind.OFF_ROUTE), feed(w, later).map { it.kind })
    }

    @Test
    fun afterImOkayTheDetourIsMeasuredAfresh() {
        val w = Watcher(Mode.CAB, route, durationS = null, startedAt = 0)
        assertEquals(1, feed(w, headingAway(count = 40)).size)
        w.reset()
        // She said she's okay and the ride carries on from here: a fresh start, not an immediate repeat.
        val last = headingAway(count = 40).last()
        val onward = (1..10).map { Fix(last.lat - it * 0.0005, last.lng, last.t + it * 10L) }
        assertEquals(0, feed(w, onward).size)
    }
}
