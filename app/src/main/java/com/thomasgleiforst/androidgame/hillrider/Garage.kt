package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.KeyValueStore

/** Hill Rider's wallet, unlocked parts, build area and the car you built, kept in [store]. */
class Garage(private val store: KeyValueStore) {

    init {
        refundOldUpgrades()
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

    /** Build area size in grid squares. */
    val areaLevel get() = store.getInt(AREA, 0).coerceIn(0, AREAS.size - 1)
    val columns get() = AREAS[areaLevel].first
    val rows get() = AREAS[areaLevel].second

    /** Price of the next bigger build area, or null at the biggest. */
    val nextAreaPrice: Int? get() = AREA_PRICES.getOrNull(areaLevel + 1)

    fun buyArea(): Boolean {
        val price = nextAreaPrice ?: return false
        if (!spend(price)) return false
        store.putInt(AREA, areaLevel + 1)
        return true
    }

    /** The car you built, or the starter car. */
    val design: Design
        get() {
            val n = store.getInt(DESIGN_SIZE, -1)
            if (n < 0) return Design.STARTER
            return Design.decode(List(n) { store.getInt("design_$it", 0) })
                .let { d -> Design.of(d.parts.filter { it.col < columns && it.row < rows && owns(it.part) }) }
        }

    fun saveDesign(design: Design) {
        val codes = design.encode()
        codes.forEachIndexed { i, c -> store.putInt("design_$i", c) }
        store.putInt(DESIGN_SIZE, codes.size)
    }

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

    companion object {
        private const val COINS = "coins"
        private const val AREA = "build_area"
        private const val DESIGN_SIZE = "design_size"
        private const val REFUNDED = "refunded_v1_garage"

        val AREAS = listOf(6 to 4, 8 to 5, 10 to 6, 12 to 7)
        val AREA_PRICES = listOf(0, 120, 400, 900)

        private val OLD_PARTS = mapOf(
            "body_BUBBLE" to 150, "body_PICKUP" to 300, "body_COUPE" to 600, "body_MONSTER" to 1500,
            "tire_BOUNCY" to 200, "tire_OFFROAD" to 250, "tire_SLICKS" to 400,
        )
        private val OLD_UPGRADES = mapOf(
            "upgrade_ENGINE" to 60, "upgrade_FUEL" to 50, "upgrade_GRIP" to 50, "upgrade_AIR" to 40,
        )
    }
}
