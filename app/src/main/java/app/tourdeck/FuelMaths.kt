package app.tourdeck

/** Mileage can only be known between two full tanks: everything filled after the first was burnt by the second. */
class FuelMaths(fills: List<Fill>) {
    val spent = fills.sumOf { it.cost }
    /** km per litre, by the id of the full fill that ended the stretch. */
    val mileage: Map<Long, Double>
    val averageMileage: Double?
    val costPerKm: Double?

    init {
        val found = LinkedHashMap<Long, Double>()
        var start: Fill? = null
        var litres = 0.0; var cost = 0.0
        var allKm = 0; var allLitres = 0.0; var allCost = 0.0
        for (fill in fills.sortedBy { it.odometerKm }) {
            val from = start
            if (from != null) {
                litres += fill.litres
                cost += fill.cost
            }
            if (!fill.full) continue
            if (from != null) {
                val km = fill.odometerKm - from.odometerKm
                if (km > 0 && litres > 0) {
                    found[fill.id] = km / litres
                    allKm += km; allLitres += litres; allCost += cost
                }
            }
            start = fill
            litres = 0.0; cost = 0.0
        }
        mileage = found
        averageMileage = if (allLitres > 0) allKm / allLitres else null
        costPerKm = if (allKm > 0) allCost / allKm else null
    }
}
