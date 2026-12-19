package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.KeyValueStore

/**
 * Hill Rider's wallets, maps, cars and bests, kept in [store]. Each map has its own wallet,
 * cars, part unlocks and build limit, so a new map starts from scratch. A car can be cloned
 * over from another map with [cloneCar].
 */
class Garage(private val store: KeyValueStore) {

    init {
        refundOldUpgrades()
        refundBuildAreas()
        splitCarsPerMap()
    }

    /** Coins in the wallet of the map you're on. */
    val coins get() = coinsOn(map)

    /** Coins in [m]'s wallet. */
    fun coinsOn(m: HillMap) = store.getInt(key(COINS, m), 0)

    /** The map you're driving and building for. */
    val map: HillMap get() = HillMap.entries.getOrElse(store.getInt(MAP, 0)) { HillMap.MEADOW }.takeIf { unlocked(it) } ?: HillMap.MEADOW

    fun unlocked(m: HillMap) = m.rank <= reachedRank

    /** How far along [HillMap.ORDER] the player has unlocked. */
    private val reachedRank: Int
        get() {
            if (store.getInt(MAPS_REACHED_V2, -1) < 0) {
                if (store.getInt(MAPS_REACHED, -1) < 0) {
                    // Older saves kept the highest unlocked enum position, from before Mud moved
                    // ahead of Snow & ice: keep every map that was open then.
                    val old = store.getInt(MAPS_UNLOCKED, 0)
                    store.putInt(MAPS_REACHED, HillMap.OLD_ORDER.indexOfLast { it.ordinal <= old }.coerceAtLeast(0))
                }
                // Then the newer maps slotted in among the old: the furthest map you'd reached
                // stays open, and so does every map before it in the new order.
                val furthest = HillMap.OLD_ORDER.getOrElse(store.getInt(MAPS_REACHED, 0)) { HillMap.MEADOW }
                store.putInt(MAPS_REACHED_V2, furthest.rank)
            }
            return store.getInt(MAPS_REACHED_V2, 0)
        }

    fun selectMap(m: HillMap) {
        if (unlocked(m)) store.putInt(MAP, m.ordinal)
    }

    /** Meadow keeps the keys used before there were maps, so older saves carry over. */
    private fun key(name: String, m: HillMap = map) = if (m == HillMap.MEADOW) name else "${m.name.lowercase()}_$name"

    fun owns(part: Part, m: HillMap = map) = part.price == 0 || store.getInt(key("part_${part.name}", m), 0) == 1

    fun addCoins(amount: Int, m: HillMap = map) {
        if (amount > 0) store.putInt(key(COINS, m), coinsOn(m) + amount)
    }

    /*
     * Coins on the road can each be picked up once per map. They're kept as one bit per coin,
     * a group of coins to a key.
     */
    private fun coinKey(m: HillMap, id: Int) = "coins_taken_${m.name}_${id / HillRiderState.COINS_PER_GROUP}"
    private fun coinBit(id: Int) = 1 shl (id % HillRiderState.COINS_PER_GROUP)

    /** True once coin [id] on [m] has been picked up (on a run that paid out). */
    fun coinTaken(m: HillMap, id: Int) = store.getInt(coinKey(m, id), 0) and coinBit(id) != 0

    /** Pays out a finished run: its coins and run bonus, and marks its coins as taken for good. */
    fun payOut(rider: HillRiderState) {
        for (id in rider.pickedCoins) {
            if (id < 0) continue
            store.putInt(coinKey(rider.map, id), store.getInt(coinKey(rider.map, id), 0) or coinBit(id))
        }
        addCoins(rider.runEarnings, rider.map)
    }

    /** Buys [part] so it can be placed. Returns false if it can't be afforded. */
    fun unlock(part: Part): Boolean {
        if (owns(part)) return true
        if (!spend(part.price)) return false
        store.putInt(key("part_${part.name}"), 1)
        return true
    }

    /** The build grid is always full size; the build limit is what holds you back. */
    val columns get() = COLUMNS
    val rows get() = ROWS

    /** How many times the build limit has been raised. */
    val limitLevel get() = store.getInt(key(LIMIT), 0)

    /** Build points a car may use. */
    val buildLimit get() = START_LIMIT + LIMIT_STEP * limitLevel

    /** Price of the next build limit raise, or null at the top. */
    val nextLimitPrice: Int?
        get() = limitLevel.takeIf { it < MAX_LIMIT_LEVEL }?.let { 40 + 20 * it + 5 * it * it }

    fun raiseLimit(): Boolean {
        val price = nextLimitPrice ?: return false
        if (!spend(price)) return false
        store.putInt(key(LIMIT), limitLevel + 1)
        return true
    }

    /** Why [design] can't be driven, including going over the build limit. */
    fun problems(design: Design): List<String> = design.problems() + listOfNotNull(
        (design.cost - buildLimit).takeIf { it > 0 }?.let { "$it points over the build limit" },
        design.parts.map { it.part }.distinct().filterNot { owns(it) }.takeIf { it.isNotEmpty() }
            ?.let { locked -> "Not unlocked on ${map.title} yet: ${locked.joinToString { it.title }}" },
    )

    /** The saved car, if it's ready to drive. */
    fun drivable(): Design? = design.takeIf { problems(it).isEmpty() }

    /** Which car slot on this map is open in the garage and gets driven. */
    val selected get() = store.getInt(key(SLOT), 0).coerceIn(0, SLOTS - 1)

    /** True once something has been saved in [slot] on [m]. */
    fun hasCar(slot: Int, m: HillMap = map) = store.getInt(sizeKey(slot, m), -1) >= 0

    /**
     * Opens [slot]. An empty slot starts as a copy of the car you were on, so it's easy to
     * try a variation without losing the original.
     */
    fun select(slot: Int) {
        if (slot !in 0 until SLOTS || slot == selected) return
        if (!hasCar(slot)) saveDesign(design, slot)
        store.putInt(key(SLOT), slot)
    }

    /** The slot a car cloned onto this map lands in: the first empty one, else the open one. */
    val cloneTarget get() = (0 until SLOTS).firstOrNull { !hasCar(it) } ?: selected

    /**
     * Copies the car in [slot] on [from] onto this map, into [cloneTarget], and opens it. Its
     * best here starts again. Parts it uses may still need unlocking on this map.
     */
    fun cloneCar(from: HillMap, slot: Int) {
        if (from == map || !hasCar(slot, from)) return
        val target = cloneTarget
        saveDesign(design(slot, from), target)
        store.putInt(key("car_best_$target"), 0)
        store.putInt(key(SLOT), target)
    }

    /** The car you built in the open slot, or the starter car. */
    val design: Design get() = design(selected)

    /** The car saved in [slot] on [m], or the starter car. */
    fun design(slot: Int, m: HillMap = map): Design {
        val n = store.getInt(sizeKey(slot, m), -1)
        if (n < 0) return Design.STARTER
        return Design.decode(List(n) { store.getInt(cellKey(slot, it, m), 0) })
            .let { d -> Design.of(d.parts.filter { it.col < columns && it.row < rows }) }
    }

    fun saveDesign(design: Design, slot: Int = selected, m: HillMap = map) {
        val codes = design.encode()
        codes.forEachIndexed { i, c -> store.putInt(cellKey(slot, i, m), c) }
        store.putInt(sizeKey(slot, m), codes.size)
    }

    /** Furthest distance driven with the car in [slot] on [m]. */
    fun best(slot: Int, m: HillMap = map) = store.getInt(key("car_best_$slot", m), 0)

    /** Furthest distance driven on [m] with any car. */
    fun mapBest(m: HillMap) = store.getInt("map_best_${m.name}", 0)

    /**
     * Carries over a best distance from before there were maps (all of it was on the Meadow),
     * once, so it can unlock the next map.
     */
    fun importOldBest(distance: Int) {
        if (store.getInt(IMPORTED_BEST, 0) == 1) return
        store.putInt(IMPORTED_BEST, 1)
        if (distance > 0) recordRun(HillMap.MEADOW, -1, distance)
    }

    /** What a finished run achieved. */
    data class RunResult(val carBest: Boolean, val mapBest: Boolean, val unlockedMap: HillMap?)

    /** Records a run of [distance] metres with the car in [slot] on [m]. */
    fun recordRun(m: HillMap, slot: Int, distance: Int): RunResult {
        val carBest = slot in 0 until SLOTS && distance > best(slot, m)
        if (carBest) store.putInt(key("car_best_$slot", m), distance)
        val mapBest = distance > mapBest(m)
        if (mapBest) store.putInt("map_best_${m.name}", distance)
        val next = m.next?.takeIf { distance >= HillMap.UNLOCK_DISTANCE && !unlocked(it) }
        if (next != null) store.putInt(MAPS_REACHED_V2, next.rank)
        return RunResult(carBest, mapBest, next)
    }

    /**
     * Puts the open car on the road on the current map from the rider's next run. If the car
     * can't be driven here (say, its parts aren't unlocked on this map yet), the starter car
     * goes instead, with no car slot, and this returns false.
     */
    fun sendTo(rider: HillRiderState): Boolean {
        val car = drivable()
        rider.nextDesign = car ?: Design.STARTER
        rider.nextSlot = if (car != null) selected else NO_SLOT
        rider.nextMap = map
        rider.coinTaken = ::coinTaken
        return car != null
    }

    /** True if the rider's next run differs from what [sendTo] would set up. */
    fun changes(rider: HillRiderState): Boolean {
        sendTo(rider)
        return rider.nextDesign != rider.design || rider.nextSlot != rider.slot || rider.nextMap != rider.map
    }

    // ---- Dev tools: let debug builds put progress back so it can be played again ----

    /** The build limit on [m], whichever map is selected. */
    fun buildLimitOn(m: HillMap) = START_LIMIT + LIMIT_STEP * store.getInt(key(LIMIT, m), 0)

    /** Sets the wallet of the map you're on. */
    fun setCoins(amount: Int) = store.putInt(key(COINS), amount.coerceAtLeast(0))

    /** Clears the map best and every car best on [m]. */
    fun resetBests(m: HillMap) {
        store.putInt("map_best_${m.name}", 0)
        for (slot in 0 until SLOTS) store.putInt(key("car_best_$slot", m), 0)
    }

    /** Forgets the parts bought and the build limit raises on [m], without refunding them. */
    fun resetParts(m: HillMap) {
        Part.entries.forEach { store.putInt(key("part_${it.name}", m), 0) }
        store.putInt(key(LIMIT, m), 0)
    }

    /** Locks every map but the first again. Bests stay, but a new run is needed to unlock. */
    fun lockMaps() {
        store.putInt(MAPS_REACHED_V2, 0)
        store.putInt(MAPS_REACHED, 0)
        store.putInt(MAPS_UNLOCKED, 0)
    }

    // Slot 0 keeps the keys used before there were slots, so older saves carry over.
    private fun sizeKey(slot: Int, m: HillMap) = key(if (slot == 0) DESIGN_SIZE else "car${slot}_size", m)
    private fun cellKey(slot: Int, i: Int, m: HillMap) = key(if (slot == 0) "design_$i" else "car${slot}_$i", m)

    /**
     * Cars used to be shared by every map; they now live on the Meadow's keys. Maps that were
     * already open get a copy of them, once, so nobody loses a car they were driving there.
     * The wallet stays on the Meadow.
     */
    private fun splitCarsPerMap() {
        if (store.getInt(CARS_PER_MAP, 0) == 1) return
        store.putInt(CARS_PER_MAP, 1)
        val open = HillMap.entries.filter { it != HillMap.MEADOW && unlocked(it) }
        for (m in open) {
            for (slot in 0 until SLOTS) if (hasCar(slot, HillMap.MEADOW)) saveDesign(design(slot, HillMap.MEADOW), slot, m)
            store.putInt(key(SLOT, m), store.getInt(SLOT, 0))
        }
    }

    private fun spend(price: Int): Boolean {
        if (coins < price) return false
        store.putInt(key(COINS), coins - price)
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
        addCoins(refund, HillMap.MEADOW)
        store.putInt(REFUNDED, 1)
    }

    /** Bigger build areas used to be bought; the grid is now always full size. */
    private fun refundBuildAreas() {
        val level = store.getInt(OLD_AREA, 0)
        if (level <= 0) return
        addCoins(OLD_AREA_PRICES.take(level + 1).sum(), HillMap.MEADOW)
        store.putInt(OLD_AREA, 0)
    }

    companion object {
        private const val COINS = "coins"
        private const val OLD_AREA = "build_area"
        private const val LIMIT = "build_limit"
        private const val DESIGN_SIZE = "design_size"
        private const val SLOT = "car_slot"
        private const val MAP = "map"
        private const val MAPS_UNLOCKED = "maps_unlocked"
        private const val MAPS_REACHED = "maps_reached"
        /** Rank along [HillMap.ORDER] once the newer maps came in. */
        private const val MAPS_REACHED_V2 = "maps_reached_v2"
        private const val IMPORTED_BEST = "imported_old_best"
        private const val REFUNDED = "refunded_v1_garage"
        private const val CARS_PER_MAP = "cars_per_map_v1"

        const val COLUMNS = 12
        const val ROWS = 7
        const val START_LIMIT = 34
        const val LIMIT_STEP = 8
        const val MAX_LIMIT_LEVEL = 20
        /** How many cars you can keep. */
        const val SLOTS = 5
        /** The slot of a run in the starter car, used when your own car can't go. */
        const val NO_SLOT = -1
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
