package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    private val miles = DistanceUnit.Miles

    @Test fun theWayAheadInMiles() {
        val mile = 1609.344
        assertEquals("0 ft", distanceText(0.0, miles))
        assertEquals("330 ft", distanceText(100.0, miles))
        assertEquals("0.1 mi", distanceText(mile * 0.1, miles))
        assertEquals("1.0 mi", distanceText(mile, miles))
        assertEquals("62 mi", distanceText(100_000.0, miles))
        assertEquals("the same in kilometres as ever", "100 km", distanceText(100_000.0, DistanceUnit.Kilometres))
    }

    @Test fun whatWasRiddenIsRoundedDownInBothUnits() {
        assertEquals("0.9 mi", rideDistance(1609.0, miles))
        assertEquals("1.0 mi", rideDistance(1609.35, miles))
        assertEquals("7,736 mi", rideDistance(12_450_900.0, miles))
        assertEquals("1.6 km", rideDistance(1609.35, DistanceUnit.Kilometres))
    }

    @Test fun theVoiceSaysMilesAndFeet() {
        assertEquals("50 feet", spokenDistance(2.0, miles))
        assertEquals("350 feet", spokenDistance(100.0, miles))
        assertEquals("0.2 miles", spokenDistance(300.0, miles))
        assertEquals("1 mile", spokenDistance(1600.0, miles))
        assertEquals("1.5 miles", spokenDistance(2414.0, miles))
        assertEquals("2 miles", spokenDistance(3219.0, miles))
    }

    @Test fun warmthInBothUnits() {
        val f = TemperatureUnit.Fahrenheit
        assertEquals("32°F", temperature(0.0, f))
        assertEquals("212°F", temperature(100.0, f))
        assertEquals("-40°F", temperature(-40.0, f))
        assertEquals("76°F", temperature(24.4, f))
        assertEquals("24°C", temperature(24.4, TemperatureUnit.Celsius))
    }
}
