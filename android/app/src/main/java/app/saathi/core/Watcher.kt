package app.saathi.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Plain rules that decide when to check in on her. No AI, no network.
 * One event per kind until [reset] (she said "I'm okay").
 *
 * A wrong check-in costs her trust and, if she misses it, texts her contacts. So a booked ride isn't watched until
 * it moves, a different road isn't a detour unless it leads away from where she's going, and running late isn't
 * a concern while she's still getting closer.
 */
class Watcher(
    private val mode: Mode,
    private var route: List<Fix>,
    private var durationS: Long?,
    private var startedAt: Long,
    waitingForPickup: Boolean = false,
) {
    private val stopAfterS = if (mode == Mode.BUS || mode == Mode.TRAIN) 600L else 300L
    private val stopRadiusM = 50.0
    private val offRouteM = 300.0
    private val awayM = 1000.0
    private val awayForS = 180L
    private val stuckOffRouteS = 240L
    private val progressM = 200.0
    private val noProgressS = 300L
    private val pickupMovedM = 150.0
    private val pickupMovedFixes = 2
    private val maxWaitS = 45 * 60L

    private val fired = mutableSetOf<EventKind>()
    private var anchor: Fix? = null
    private var awaySince: Long? = null

    /** Booked, and the ride hasn't moved yet: standing at the pickup says nothing about her. */
    var waiting = waitingForPickup
        private set
    private var pickup: Fix? = null
    private var movedFixes = 0
    private var rideStartedAt: Long? = null

    private var closestM: Double? = null
    private var progressMarkM: Double? = null
    private var progressAt: Long? = null

    fun add(fix: Fix): TripEvent? {
        if (waiting && !leftPickup(fix)) return null
        trackProgress(fix)
        longStop(fix)?.let { return it }
        offRoute(fix)?.let { return it }
        return late(fix)
    }

    fun reset() {
        fired.clear()
        anchor = null
        clearRouteProgress()
    }

    /**
     * The expected route arrived, or she changed where she's going. Late is counted from [from], or from when the
     * ride began if that's later; a stop already under way keeps counting.
     */
    fun plan(route: List<Fix>, durationS: Long?, from: Long) {
        this.route = route
        this.durationS = durationS
        this.startedAt = max(from, rideStartedAt ?: from)
        clearRouteProgress()
        fired -= setOf(EventKind.OFF_ROUTE, EventKind.LATE)
    }

    /** The ride app says it began, or she has moved off. Watching and the late clock start here. */
    fun rideStarted(at: Long) {
        if (!waiting) return
        waiting = false
        rideStartedAt = at
        startedAt = at
        anchor = null
    }

    /** A ride still not moving this long after booking was cancelled somewhere Saathi couldn't read. */
    fun waitedOut(now: Long): Boolean = waiting && pickup?.let { now - it.t >= maxWaitS } == true

    /** Two fixes in a row, so one GPS jump indoors doesn't count as the ride leaving. */
    private fun leftPickup(fix: Fix): Boolean {
        val from = pickup ?: fix.also { pickup = it }
        movedFixes = if (Geo.distanceM(from, fix) > pickupMovedM) movedFixes + 1 else 0
        if (movedFixes < pickupMovedFixes) return false
        rideStarted(fix.t)
        return true
    }

    private fun clearRouteProgress() {
        awaySince = null
        closestM = null
        progressMarkM = null
        progressAt = null
    }

    private fun trackProgress(fix: Fix) {
        val dest = route.lastOrNull() ?: return
        val d = Geo.distanceM(fix, dest)
        closestM = minOf(closestM ?: d, d)
        val mark = progressMarkM
        if (mark == null || d <= mark - progressM) {
            progressMarkM = d
            progressAt = fix.t
        }
    }

    private fun longStop(fix: Fix): TripEvent? {
        val a = anchor
        if (a == null || Geo.distanceM(a, fix) > stopRadiusM) {
            anchor = fix
            return null
        }
        val stoppedS = fix.t - a.t
        if (stoppedS < stopAfterS || EventKind.LONG_STOP in fired) return null
        fired += EventKind.LONG_STOP
        return TripEvent(EventKind.LONG_STOP, "stopped ${stoppedS / 60} min", fix.t, (stoppedS / 60).toInt())
    }

    /**
     * Off the expected road, and either well farther from where she's going than she has already been, and staying
     * so, or no closer for a while (pulled into a side road). Another road that keeps getting closer is just another road.
     */
    private fun offRoute(fix: Fix): TripEvent? {
        val dest = route.lastOrNull() ?: return null
        val d = Geo.distanceToRouteM(fix, route)
        val fartherM = Geo.distanceM(fix, dest) - (closestM ?: return null)
        val headingAway = d > offRouteM && fartherM >= awayM
        if (!headingAway) awaySince = null
        val awayLongEnough = headingAway && fix.t - (awaySince ?: fix.t.also { awaySince = it }) >= awayForS
        val goingNowhere = d > offRouteM && progressAt?.let { fix.t - it >= stuckOffRouteS } == true
        if (!(awayLongEnough || goingNowhere) || EventKind.OFF_ROUTE in fired) return null
        fired += EventKind.OFF_ROUTE
        val rounded = (d / 50).roundToInt() * 50
        return TripEvent(EventKind.OFF_ROUTE, "$rounded m off route", fix.t, rounded)
    }

    /** Past the arrival time and no closer for a while. Slow but still getting closer is traffic. */
    private fun late(fix: Fix): TripEvent? {
        val dur = durationS ?: return null
        val due = startedAt + dur
        val grace = max(600L, dur / 4)
        if (fix.t <= due + grace || EventKind.LATE in fired) return null
        val lastProgress = progressAt ?: return null
        if (fix.t - lastProgress < noProgressS) return null
        fired += EventKind.LATE
        return TripEvent(EventKind.LATE, "${(fix.t - due) / 60} min past arrival time", fix.t, ((fix.t - due) / 60).toInt())
    }
}
