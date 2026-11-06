package app.saathi.core

/**
 * Has she reached where the trip was headed? [needed] fixes in a row within [radiusM] of [dest], and at least
 * [minTripS] into the trip, so a jittery first fix near a saved place doesn't end a trip that just began.
 * One fix outside the radius starts the count again.
 */
class Arrival(
    private val dest: Fix,
    private val radiusM: Double = 150.0,
    private val needed: Int = 2,
    private val minTripS: Long = 120,
) {
    private var inside = 0

    /** [tripStartS] is the trip's first fix time, on the same clock as [fix]. True once she has arrived. */
    fun add(fix: Fix, tripStartS: Long): Boolean {
        if (Geo.distanceM(fix, dest) > radiusM) { inside = 0; return false }
        inside++
        return inside >= needed && fix.t - tripStartS >= minTripS
    }
}

/**
 * Has she stayed at one of her saved places, wherever the trip was thought to be headed? She has to have left
 * where she started first, and to stay [dwellS], so waiting for a pickup or passing by in traffic doesn't end a trip.
 */
class ReachedPlace(
    private val places: List<SavedPlace>,
    private val radiusM: Double = 150.0,
    private val dwellS: Long = 180,
    private val leftStartM: Double = 500.0,
) {
    private var start: Fix? = null
    private var leftStart = false
    private var at: SavedPlace? = null
    private var since = 0L

    /** The place she has stayed at, once she has. */
    fun add(fix: Fix): SavedPlace? {
        val from = start ?: fix.also { start = it }
        if (Geo.distanceM(from, fix) > leftStartM) leftStart = true
        if (!leftStart) return null
        val here = places.map { it to Geo.distanceM(fix, it.fix) }.filter { it.second <= radiusM }.minByOrNull { it.second }?.first
        if (here?.label != at?.label) {
            at = here
            since = fix.t
        }
        return here?.takeIf { fix.t - since >= dwellS }
    }
}
