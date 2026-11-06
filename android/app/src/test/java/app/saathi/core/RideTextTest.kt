package app.saathi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RideTextTest {
    @Test
    fun assignedFromUber() {
        val r = readRide("com.ubercab", "Ravi is on the way", "Auto KA 05 AB 1234 · arriving in 4 min")
        assertEquals(RideStatus.ASSIGNED, r?.status)
        assertEquals("KA05AB1234", r?.plate)
        assertEquals(Mode.AUTO, r?.mode)
        assertEquals("Uber", r?.app)
    }

    @Test
    fun arrivedFromOla() {
        val r = readRide("com.olacabs.customer", "Your cab has arrived", "KA 01 CD 5678 is waiting at pickup")
        assertEquals(RideStatus.ARRIVED, r?.status)
        assertEquals(Mode.CAB, r?.mode)
        assertEquals("Ola", r?.app)
    }

    @Test
    fun startedAndEnded() {
        assertEquals(RideStatus.STARTED, readRide("com.rapido.passenger", "Ride started", "Enjoy your ride")?.status)
        assertEquals(RideStatus.ENDED, readRide("com.ubercab", "Trip completed", "Rate your driver")?.status)
    }

    // Namma Yatri's wording, from the templates documented in its open-source rider backend (Tools/Notifications.hs).
    private val namma = "in.juspay.nammayatri"

    @Test
    fun driverOnTheWayFromNammaYatri() {
        val r = readRide(namma, "Driver On The Way!", "Driver is on the way")
        assertEquals(RideStatus.ASSIGNED, r?.status)
        assertEquals("Namma Yatri", r?.app)
    }

    @Test
    fun driverAssignedFromNammaYatri() {
        assertEquals(RideStatus.ASSIGNED, readRide(namma, "Driver assigned!", "Ravi will be your driver for this trip")?.status)
    }

    @Test
    fun driverReachedFromNammaYatriCarriesThePlate() {
        val r = readRide(namma, "Driver Has Reached!", "Use OTP 4821 to verify the ride with Vehicle No. KA01AB1234")
        assertEquals(RideStatus.ARRIVED, r?.status)
        assertEquals("KA01AB1234", r?.plate)
    }

    @Test
    fun rideStartedFromNammaYatri() {
        val r = readRide(namma, "Your Auto ride has started!", "Your Auto ride with Ravi has started. Enjoy the ride!")
        assertEquals(RideStatus.STARTED, r?.status)
        assertEquals(Mode.AUTO, r?.mode)
    }

    @Test
    fun tripFinishedFromNammaYatriEndsTheTrip() {
        assertEquals(RideStatus.ENDED, readRide(namma, "Trip finished!", "Hope you enjoyed your trip with Ravi. Total Fare 120")?.status)
    }

    @Test
    fun aScheduledRideDoesNotStartATripNow() {
        assertEquals(null, readRide(namma, "Driver assigned!", "Ravi will be your driver for your scheduled trip starting at 9:00 AM"))
    }

    @Test
    fun someoneElsesRideDoesNotStartATrip() {
        assertEquals(null, readRide(namma, "Follow Ride", "Priya wants you to follow their ride"))
    }

    @Test
    fun cancelledWordingsAreRead() {
        listOf(
            "Ride cancelled!" to "The driver had to cancel the ride for 9:00 AM",
            "Sorry, No drivers found!" to "Your ride was cancelled as we could not find a driver",
            "You have cancelled your ride!" to "You have cancelled your ride for 9:00 AM",
        ).forEach { (title, text) -> assertEquals(title, RideStatus.CANCELLED, readRide(namma, title, text)?.status) }
        assertEquals(RideStatus.CANCELLED, readRide("com.ubercab", "Your trip was canceled", "Sorry about that")?.status)
    }

    @Test
    fun aReassignedDriverIsNotACancelledRide() {
        assertEquals(null, readRide(namma, "Ride cancelled! We are allocating another driver", "The driver had to cancel the ride for 9:00 AM"))
    }

    @Test
    fun ridePromoAboutCancellingIsIgnored() {
        assertEquals(null, readRide("com.ubercab", "Free cancellation on rentals", "Book a rental today"))
    }

    @Test
    fun aRideBeingBookedWaitsForPickup() {
        assertEquals(RideStep.START_WAITING, rideStep(RideStatus.ASSIGNED, onTrip = false, tripApp = null, noteApp = "Uber"))
        assertEquals(RideStep.START_WAITING, rideStep(RideStatus.ARRIVED, onTrip = false, tripApp = null, noteApp = "Uber"))
        assertEquals(RideStep.IGNORE, rideStep(RideStatus.ASSIGNED, onTrip = true, tripApp = "Uber", noteApp = "Uber"))
    }

    @Test
    fun rideStartedTellsARunningTrip() {
        assertEquals(RideStep.START_MOVING, rideStep(RideStatus.STARTED, onTrip = false, tripApp = null, noteApp = "Uber"))
        assertEquals(RideStep.RIDE_STARTED, rideStep(RideStatus.STARTED, onTrip = true, tripApp = "Uber", noteApp = "Uber"))
    }

    @Test
    fun anotherAppCannotEndOrCancelThisTrip() {
        assertEquals(RideStep.IGNORE, rideStep(RideStatus.ENDED, onTrip = true, tripApp = "Namma Yatri", noteApp = "Uber"))
        assertEquals(RideStep.IGNORE, rideStep(RideStatus.CANCELLED, onTrip = true, tripApp = "Namma Yatri", noteApp = "Uber"))
        assertEquals(RideStep.RIDE_ENDED, rideStep(RideStatus.ENDED, onTrip = true, tripApp = "Uber", noteApp = "Uber"))
        assertEquals(RideStep.RIDE_CANCELLED, rideStep(RideStatus.CANCELLED, onTrip = true, tripApp = "Uber", noteApp = "Uber"))
    }

    @Test
    fun aTripSheStartedHerselfStillEndsWithTheRide() {
        assertEquals(RideStep.RIDE_ENDED, rideStep(RideStatus.ENDED, onTrip = true, tripApp = null, noteApp = "Uber"))
    }

    @Test
    fun nothingToEndOrCancelWithNoTrip() {
        assertEquals(RideStep.IGNORE, rideStep(RideStatus.ENDED, onTrip = false, tripApp = null, noteApp = "Uber"))
        assertEquals(RideStep.IGNORE, rideStep(RideStatus.CANCELLED, onTrip = false, tripApp = null, noteApp = "Uber"))
    }

    @Test
    fun otherAppsIgnored() {
        assertEquals(null, readRide("com.whatsapp", "Ravi is on the way", "KA 05 AB 1234"))
    }

    @Test
    fun unrelatedRideAppNotificationIgnored() {
        assertEquals(null, readRide("com.ubercab", "50% off your next ride", "Use code SAVE50"))
    }
}
