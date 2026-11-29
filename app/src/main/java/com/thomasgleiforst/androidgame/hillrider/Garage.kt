package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.KeyValueStore

/** Hill Rider's wallet, unlocked parts, build limit and the car you built, kept in [store]. */
class Garage(private val store: KeyValueStore) {

    init {
        refundOldUpgrades()
        refundBuildAreas()
    }

    val coins get() = store.getInt(COINS, 0)

    fun owns(part: Part) = part.price == 0 || store.getInt("part_${part.name}", 0) == 1

    fun addCoins(amount: Int) {
        if (amount > 0) store.putInt(COINS, coins + amount)
    }

    /** Buys [part] so it can be placed. Returns false if it can't be afforded. */
    fun unlock(part: Part): Boolean {
        if (owns(part)) return true
        if (!spend(part.price)) return false
        store.putInt("part_${part.name}", 1)
        return true
    }

    /** The build grid is always full size; the build limit is what holds you back. */
    val columns get() = COLUMNS
    val rows get() = ROWS

    /** How many times the build limit has been raised. */
    val limitLevel get() = store.getInt(LIMIT, 0)

    /** Build points a car may use. */
    val buildLimit get() = START_LIMIT + LIMIT_STEP * limitLevel

    /** Price of the next build limit raise, or null at the top. */
    val nextLimitPrice: Int?
        get() = limitLevel.takeIf { it < MAX_LIMIT_LEVEL }?.let { 50 + 30 * it + 10 * it * it }

    fun raiseLimit(): Boolean {
        val price = nextLimitPrice ?: return false
        if (!spend(price)) return false
        store.putInt(LIMIT, limitLevel + 1)
        return true
    }

    /** Why [design] can't be driven, including going over the build limit. */
    fun problems(design: Design): List<String> = design.problems() + listOfNotNull(
        (design.cost - buildLimit).takeIf { it > 0 }?.let { "$it points over the build limit" }
    )

    /** The saved car, if it's ready to drive. */
    fun drivable(): Design? = design.takeIf { problems(it).isEmpty() }

    /** Which car slot is open in the garage and gets driven. */
    val selected get() = store.getInt(SLOT, 0).coerceIn(0, SLOTS - 1)

    /** True once something has been saved in [slot]. */
    fun hasCar(slot: Int) = store.getInt(sizeKey(slot), -1) >= 0

    /**
     * Opens [slot]. An empty slot starts as a copy of the car you were on, so it's easy to
     * try a variation without losing the original.
     */
    fun select(slot: Int) {
        if (slot !in 0 until SLOTS || slot == selected) return
        if (!hasCar(slot)) saveDesign(design, slot)
        store.putInt(SLOT, slot)
    }

    /** The car you built in the open slot, or the starter car. */
    val design: Design get() = design(selected)

    /** The car saved in [slot], or the starter car. */
    fun design(slot: Int): Design {
        val n = store.getInt(sizeKey(slot), -1)
        if (n < 0) return Design.STARTER
        return Design.decode(List(n) { store.getInt(cellKey(slot, it), 0) })
            .let { d -> Design.of(d.parts.filter { it.col < columns && it.row < rows && owns(it.part) }) }
    }

    fun saveDesign(design: Design, slot: Int = selected) {
        val codes = design.encode()
        codes.forEachIndexed { i, c -> store.putInt(cellKey(slot, i), c) }
        store.putInt(sizeKey(slot), codes.size)
    }

    /** Furthest distance driven with the car in [slot]. */
    fun best(slot: Int) = store.getInt("car_best_$slot", 0)

    /** Records a run of [distance] metres for [slot]. Returns true if it beat that car's best. */
    fun submitBest(slot: Int, distance: Int): Boolean {
        if (slot !in 0 until SLOTS || distance <= best(slot)) return false
        store.putInt("car_best_$slot", distance)
        return true
    }

    /** Puts the open car on the road from the rider's next run, if it's ready to drive. */
    fun sendTo(rider: HillRiderState): Boolean {
        val car = drivable() ?: return false
        rider.nextDesign = car
        rider.nextSlot = selected
        return true
    }

    // Slot 0 keeps the keys used before there were slots, so older saves carry over.
    private fun sizeKey(slot: Int) = if (slot == 0) DESIGN_SIZE else "car${slot}_size"
    private fun cellKey(slot: Int, i: Int) = if (slot == 0) "design_$i" else "car${slot}_$i"

    private fun spend(price: Int): Boolean {
        if (coins < price) return false
        store.putInt(COINS, coins - price)
        return true
    }

    /**
     * The garage used to sell upgrades, bodies and tyres. Those are gone, so anything bought
     * there goes back into the wallet, once.
     */
    private fun refundOldUpgrades() {
        if (store.getInt(REFUNDED, 0) == 1) return
        var refund = 0
        for ((name, price) in OLD_PARTS) {
            if (store.getInt(name, 0) == 1) {
                refund += price
                store.putInt(name, 0)
            }
        }
        for ((name, base) in OLD_UPGRADES) {
            val level = store.getInt(name, 0)
            for (l in 0 until level) refund += base * (l + 1) * (l + 1)
            if (level > 0) store.putInt(name, 0)
        }
        addCoins(refund)
        store.putInt(REFUNDED, 1)
    }

    /** Bigger build areas used to be bought; the grid is now always full size. */
    private fun refundBuildAreas() {
        val level = store.getInt(OLD_AREA, 0)
        if (level <= 0) return
        addCoins(OLD_AREA_PRICES.take(level + 1).sum())
        store.putInt(OLD_AREA, 0)
    }

    companion object {
        private const val COINS = "coins"
        private const val OLD_AREA = "build_area"
        private const val LIMIT = "build_limit"
        private const val DESIGN_SIZE = "design_size"
        private const val SLOT = "car_slot"
        private const val REFUNDED = "refunded_v1_garage"

        const val COLUMNS = 12
        const val ROWS = 7
        const val START_LIMIT = 34
        const val LIMIT_STEP = 8
        const val MAX_LIMIT_LEVEL = 20
        /** How many cars you can keep. */
        const val SLOTS = 5
        private val OLD_AREA_PRICES = listOf(0, 120, 400, 900)

        private val OLD_PARTS = mapOf(
            "body_BUBBLE" to 150, "body_PICKUP" to 300, "body_COUPE" to 600, "body_MONSTER" to 1500,
            "tire_BOUNCY" to 200, "tire_OFFROAD" to 250, "tire_SLICKS" to 400,
        )
        private val OLD_UPGRADES = mapOf(
            "upgrade_ENGINE" to 60, "upgrade_FUEL" to 50, "upgrade_GRIP" to 50, "upgrade_AIR" to 40,
        )
    }
}
