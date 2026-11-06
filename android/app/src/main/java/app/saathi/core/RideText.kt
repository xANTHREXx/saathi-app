package app.saathi.core

enum class RideStatus { ASSIGNED, ARRIVED, STARTED, ENDED, CANCELLED }

/** What a ride-app notification means for the trip. */
enum class RideStep { IGNORE, START_WAITING, START_MOVING, RIDE_STARTED, RIDE_ENDED, RIDE_CANCELLED }

/** A ride can end or cancel only the trip it belongs to: a booking dropped on another app must not stop this one. */
fun rideStep(status: RideStatus, onTrip: Boolean, tripApp: String?, noteApp: String): RideStep {
    val thisRide = onTrip && (tripApp == null || tripApp == noteApp)
    return when (status) {
        RideStatus.ASSIGNED, RideStatus.ARRIVED -> if (onTrip) RideStep.IGNORE else RideStep.START_WAITING
        RideStatus.STARTED -> if (onTrip) RideStep.RIDE_STARTED else RideStep.START_MOVING
        RideStatus.ENDED -> if (thisRide) RideStep.RIDE_ENDED else RideStep.IGNORE
        RideStatus.CANCELLED -> if (thisRide) RideStep.RIDE_CANCELLED else RideStep.IGNORE
    }
}

data class RideNote(val app: String, val status: RideStatus, val plate: String?, val mode: Mode)

val RIDE_APPS = mapOf(
    "com.ubercab" to "Uber",
    "com.olacabs.customer" to "Ola",
    "com.rapido.passenger" to "Rapido",
    "in.juspay.nammayatri" to "Namma Yatri",
    "app.saathi" to "Uber", // demo notifications posted by the app itself
)

/**
 * Reads a ride-app notification on the phone, with no network: which app, what stage, the plate.
 * Gemini improves this when online; this keeps it working offline.
 */
fun readRide(pkg: String, title: String?, text: String?): RideNote? {
    val app = RIDE_APPS[pkg] ?: return null
    val all = listOfNotNull(title, text).joinToString(" ").lowercase()
    // A driver assigned to a ride booked for later: the trip hasn't begun, so it must not start one now.
    if ("scheduled trip" in all) return null
    // One driver dropped out and the app is finding another: still the same booking.
    if ("another driver" in all) return null
    val status = when {
        listOf(
            "ride cancelled", "ride canceled", "ride was cancelled", "ride was canceled",
            "trip cancelled", "trip canceled", "trip was cancelled", "trip was canceled",
            "booking cancelled", "booking canceled", "cancelled your ride", "canceled your ride", "cancel the ride",
            "no drivers found", "no driver found", "could not find a driver",
        ).any { it in all } -> RideStatus.CANCELLED
        listOf("trip completed", "ride completed", "trip ended", "trip finished", "rate your", "you have arrived at your destination").any { it in all } -> RideStatus.ENDED
        listOf("ride started", "ride has started", "trip started", "on trip", "enjoy your ride", "enjoy the ride").any { it in all } -> RideStatus.STARTED
        listOf("has arrived", "has reached", "is here", "waiting at pickup", "arrived at pickup").any { it in all } -> RideStatus.ARRIVED
        listOf("on the way", "is arriving", "is coming", "driver assigned", "captain assigned", "accepted your").any { it in all } -> RideStatus.ASSIGNED
        else -> return null
    }
    val mode = when {
        "auto" in all -> Mode.AUTO
        "bike" in all || "moto" in all -> Mode.BIKE
        else -> Mode.CAB
    }
    return RideNote(app, status, Plate.find(listOfNotNull(title, text).joinToString(" ")), mode)
}
