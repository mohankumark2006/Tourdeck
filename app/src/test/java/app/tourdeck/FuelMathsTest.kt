package app.tourdeck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelMathsTest {
    private fun fill(id: Long, km: Int, litres: Double, cost: Double, full: Boolean = true) = Fill(0, km, litres, cost, full, id)

    @Test fun oneTankSaysNothingYet() {
        val m = FuelMaths(listOf(fill(1, 1000, 30.0, 3000.0)))
        assertNull(m.averageMileage); assertNull(m.costPerKm)
        assertEquals(3000.0, m.spent, 0.0)
    }

    @Test fun partFillsCountTowardsTheNextFullTank() {
        val m = FuelMaths(listOf(fill(1, 1000, 30.0, 3000.0), fill(2, 1200, 10.0, 1000.0, full = false), fill(3, 1600, 20.0, 2000.0)))
        assertEquals(mapOf(3L to 20.0), m.mileage)
        assertEquals(20.0, m.averageMileage!!, 0.0)
        assertEquals(5.0, m.costPerKm!!, 0.0)
    }

    @Test fun averageIsWeightedAndIgnoresAnUnfinishedStretch() {
        val m = FuelMaths(listOf(fill(1, 0, 9.0, 900.0, full = false), fill(2, 100, 5.0, 500.0), fill(3, 400, 10.0, 1000.0),
            fill(4, 500, 10.0, 1000.0), fill(5, 700, 5.0, 500.0, full = false)))
        assertEquals(30.0, m.mileage[3L]!!, 0.0)
        assertEquals(20.0, m.averageMileage!!, 0.0)
        assertEquals(3900.0, m.spent, 0.0)
    }
}
