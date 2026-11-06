package app.saathi.core

/**
 * Where a trip is probably headed, so the watcher can check for detours without her typing anything.
 * Guesses only when it's fairly sure: a wrong guess means a false "Are you okay?", which costs her trust.
 */
object Destination {
    const val NEAR_M = 300.0

    /** The saved place she's at, if any. */
    fun origin(at: Fix, places: List<SavedPlace>): SavedPlace? =
        places.map { it to Geo.distanceM(at, it.fix) }.filter { it.second <= NEAR_M }.minByOrNull { it.second }?.first

    /**
     * The place she usually goes from here: at least twice, and most of the trips that left here. Otherwise none,
     * and she can pick one from the trip notification. Having two saved places isn't enough: a ride from home could
     * be going anywhere. [past] holds where earlier trips left from and where they ended ([wentTo]), null if neither.
     */
    fun guess(at: Fix, places: List<SavedPlace>, past: List<Pair<String?, String?>>): SavedPlace? {
        val from = origin(at, places) ?: return null
        val others = places.filter { it.label != from.label }
        val fromHere = past.filter { it.first == from.label }
        val counts = fromHere.mapNotNull { it.second }.groupingBy { it }.eachCount()
        val (label, n) = counts.filterKeys { k -> others.any { it.label == k } }.maxByOrNull { it.value } ?: return null
        return if (n >= 2 && n * 2 > fromHere.size) others.first { it.label == label } else null
    }

    /** The saved place a trip ended at. Where it ended, not where it was guessed to be going. */
    fun wentTo(lat: Double?, lng: Double?, places: List<SavedPlace>): String? =
        if (lat == null || lng == null) null else origin(Fix(lat, lng, 0), places)?.label

    fun cacheKey(from: String, to: String, mode: Mode) = "$from→$to:${mode.name}"
}
