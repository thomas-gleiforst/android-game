package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageTest {

    private class MapStore : KeyValueStore {
        val map = mutableMapOf<String, Int>()
        override fun getInt(key: String, default: Int) = map[key] ?: default
        override fun putInt(key: String, value: Int) { map[key] = value }
    }

    @Test
    fun startsWithTheStarterCarAndNoCoins() {
        val g = Garage(MapStore())
        assertEquals(0, g.coins)
        assertEquals(Design.STARTER, g.design)
        assertTrue(Design.STARTER.problems().isEmpty())
        assertEquals(Design.STARTER, g.drivable())
    }

    @Test
    fun partsCostCoinsOnce() {
        val g = Garage(MapStore())
        assertTrue(g.owns(Part.BLOCK))
        assertFalse(g.owns(Part.SPRING))
        assertFalse(g.unlock(Part.SPRING))
        g.addCoins(Part.SPRING.price)
        assertTrue(g.unlock(Part.SPRING))
        assertEquals(0, g.coins)
        assertTrue(g.owns(Part.SPRING))
        assertTrue(g.unlock(Part.SPRING)) // already owned: free
    }

    @Test
    fun buildLimitRisesWithCoins() {
        val g = Garage(MapStore())
        assertEquals(Garage.START_LIMIT, g.buildLimit)
        assertTrue(Design.STARTER.cost <= g.buildLimit)
        assertFalse(g.raiseLimit())
        g.addCoins(1_000_000)
        val first = g.nextLimitPrice!!
        assertTrue(g.raiseLimit())
        assertEquals(Garage.START_LIMIT + Garage.LIMIT_STEP, g.buildLimit)
        assertTrue(g.nextLimitPrice!! > first)
        while (g.nextLimitPrice != null) assertTrue(g.raiseLimit())
        assertFalse(g.raiseLimit())
    }

    @Test
    fun carsOverTheLimitCantBeDriven() {
        val g = Garage(MapStore())
        val heavy = Design.STARTER.with(Placed(4, 1, Part.ENGINE)).with(Placed(4, 2, Part.ENGINE))
        assertTrue(heavy.problems().isEmpty())
        assertTrue(heavy.cost > g.buildLimit)
        assertTrue(g.problems(heavy).any { "build limit" in it })
        g.saveDesign(heavy)
        assertNull(g.drivable())
        g.addCoins(1000)
        while (g.problems(heavy).isNotEmpty()) assertTrue(g.raiseLimit())
        assertEquals(heavy, g.drivable())
    }

    @Test
    fun designIsKept() {
        val store = MapStore()
        val g = Garage(store)
        g.addCoins(1000)
        g.unlock(Part.WEDGE)
        val d = Design.STARTER.with(Placed(5, 2, Part.WEDGE, turn = 3)).without(4, 1)
        g.saveDesign(d)
        assertEquals(d, Garage(store).design)
    }

    @Test
    fun oldPurchasesAreRefundedOnce() {
        val store = MapStore()
        store.map["coins"] = 10
        store.map["body_PICKUP"] = 1
        store.map["upgrade_ENGINE"] = 2 // 60 + 240
        assertEquals(10 + 300 + 300, Garage(store).coins)
        assertEquals(610, Garage(store).coins)
        store.map["build_area"] = 2 // 120 + 400
        assertEquals(1130, Garage(store).coins)
        assertEquals(1130, Garage(store).coins)
    }

    @Test
    fun loosePartsAndMissingPiecesAreReported() {
        assertEquals(listOf("Place the driver"), Design.STARTER.without(2, 2).problems().take(1))
        val floating = Design.STARTER.with(Placed(5, 3, Part.BLOCK))
        assertEquals(setOf(Placed(5, 3, Part.BLOCK)), floating.loose())
        assertTrue(floating.problems().any { "attached" in it })
        // Two wheels side by side don't hold each other on.
        val wheelOnWheel = Design.STARTER.with(Placed(6, 0, Part.SMALL_WHEEL))
        assertEquals(1, wheelOnWheel.loose().size)
        assertTrue(Design.STARTER.without(3, 1).problems().contains("Add an engine"))
    }

    @Test
    fun onlyOneDriver() {
        val d = Design.STARTER.with(Placed(4, 2, Part.SEAT))
        assertEquals(1, d.parts.count { it.part == Part.SEAT })
        assertEquals(Part.SEAT, d.at(4, 2)?.part)
    }

    @Test
    fun wheelsUnderSpringsAreSprung() {
        val b = Blueprint(Designs.sprung)
        assertEquals(2, b.hubs.count { it.sprung })
        assertEquals(P(0f, 1f), b.hubs.first().axis)
        assertEquals(0, Blueprint(Design.STARTER).hubs.count { it.sprung })
    }

    @Test
    fun flexJointsOnlyLinkSideways() {
        // Something on top of a flex joint isn't held on by it.
        val d = Designs.bendy.with(Placed(4, 2, Part.BLOCK))
        assertEquals(setOf(Placed(4, 2, Part.BLOCK)), d.loose())
        // Without the joint, the car is one rigid piece.
        assertEquals(1, Blueprint(Designs.bendy.with(Placed(4, 1, Part.BLOCK))).segments.size)
    }

    @Test
    fun encodeRoundTrip() {
        for (d in Designs.all.values) assertEquals(d, Design.decode(d.encode()))
    }

    @Test
    fun carsAreKeptInSeparateSlots() {
        val store = MapStore()
        val g = Garage(store)
        val first = Design.STARTER.without(0, 0)
        g.saveDesign(first)
        assertFalse(g.hasCar(2))
        g.select(2)
        assertEquals(2, g.selected)
        // A new slot starts as a copy of the car you were on.
        assertEquals(first, g.design)
        g.saveDesign(Design.STARTER)
        assertEquals(Design.STARTER, g.design)
        assertEquals(first, g.design(0))
        g.select(0)
        assertEquals(first, Garage(store).design)
    }

    @Test
    fun oldSavesBecomeCarOne() {
        val store = MapStore()
        val old = Design.STARTER.without(0, 0)
        Garage(store).saveDesign(old)
        val g = Garage(store)
        assertEquals(0, g.selected)
        assertEquals(old, g.design(0))
    }

    @Test
    fun eachCarHasItsOwnBest() {
        val store = MapStore()
        val g = Garage(store)
        assertTrue(g.recordRun(HillMap.MEADOW, 0, 120).carBest)
        assertFalse(g.recordRun(HillMap.MEADOW, 0, 80).carBest)
        assertTrue(g.recordRun(HillMap.MEADOW, 1, 60).carBest)
        assertEquals(120, Garage(store).best(0))
        assertEquals(60, g.best(1))
        assertEquals(0, g.best(2))
    }

    @Test
    fun theRunRemembersWhichCarItUses() {
        val g = Garage(MapStore())
        g.select(3)
        val rider = HillRiderState()
        assertTrue(g.sendTo(rider))
        rider.reset()
        assertEquals(3, rider.slot)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(rider.saveToString()))
        assertEquals(3, copy.slot)
        assertEquals(3, copy.nextSlot)
    }

    @Test
    fun reachingTheDistanceUnlocksTheNextMap() {
        // Meadow, then Mud, then Moon.
        val g = Garage(MapStore())
        assertTrue(g.unlocked(HillMap.MEADOW))
        assertFalse(g.unlocked(HillMap.MUD))
        g.selectMap(HillMap.MUD)
        assertEquals(HillMap.MEADOW, g.map)
        assertNull(g.recordRun(HillMap.MEADOW, 0, 999).unlockedMap)
        assertEquals(HillMap.MUD, g.recordRun(HillMap.MEADOW, 0, 1000).unlockedMap)
        assertNull(g.recordRun(HillMap.MEADOW, 0, 1200).unlockedMap)
        assertFalse(g.unlocked(HillMap.MOON))
        assertEquals(HillMap.MOON, g.recordRun(HillMap.MUD, 0, 1001).unlockedMap)
        g.selectMap(HillMap.MOON)
        assertEquals(HillMap.MOON, g.map)
        assertEquals(HillMap.ICE, HillMap.MOON.next)
        assertEquals(HillMap.GAUNTLET, HillMap.RAMPS.next)
        assertEquals(HillMap.entries.toSet(), HillMap.ORDER.toSet())
    }

    @Test
    fun newMapsBeforeYourFurthestMapOpenUp() {
        // Reached Potholes in the old order (Meadow, Mud, Snow & ice, Potholes, Ramps).
        val g = Garage(MapStore().apply { putInt("maps_reached", 3) })
        for (m in listOf(HillMap.MEADOW, HillMap.MUD, HillMap.MOON, HillMap.ICE, HillMap.ROAD_TRIP, HillMap.CAVE, HillMap.POTHOLES)) {
            assertTrue(m.title, g.unlocked(m))
        }
        assertFalse(g.unlocked(HillMap.COASTER))
        assertFalse(g.unlocked(HillMap.RAMPS))
        // Reached Ramps: everything but the Gauntlet, which Ramps unlocks.
        val ramps = Garage(MapStore().apply { putInt("maps_reached", 4) })
        assertTrue(ramps.unlocked(HillMap.COASTER))
        assertFalse(ramps.unlocked(HillMap.GAUNTLET))
        assertEquals(HillMap.GAUNTLET, ramps.recordRun(HillMap.RAMPS, 0, 1000).unlockedMap)
        assertTrue(ramps.unlocked(HillMap.GAUNTLET))
    }

    @Test
    fun mapsOpenBeforeMudMovedStayOpen() {
        // Saves from when Snow & ice came before Mud kept the highest open map's enum position.
        val onlyIce = MapStore().apply { putInt("maps_unlocked", HillMap.ICE.ordinal) }
        val g = Garage(onlyIce)
        assertTrue(g.unlocked(HillMap.ICE))
        assertTrue(g.unlocked(HillMap.MUD))
        assertFalse(g.unlocked(HillMap.POTHOLES))
        val both = Garage(MapStore().apply { putInt("maps_unlocked", HillMap.MUD.ordinal) })
        assertTrue(both.unlocked(HillMap.ICE) && both.unlocked(HillMap.MUD))
        assertFalse(Garage(MapStore()).unlocked(HillMap.MUD))
    }

    @Test
    fun oldBestsCountForTheMeadowOnce() {
        val g = Garage(MapStore())
        g.importOldBest(1500)
        assertTrue(g.unlocked(HillMap.MUD))
        assertEquals(1500, g.mapBest(HillMap.MEADOW))
        g.importOldBest(3000)
        assertEquals(1500, g.mapBest(HillMap.MEADOW))
    }

    @Test
    fun partsAndBuildLimitAreUnlockedPerMap() {
        val g = Garage(MapStore())
        g.addCoins(10_000)
        assertTrue(g.unlock(Part.SPRING))
        assertTrue(g.raiseLimit())
        val sprung = Design.STARTER.with(Placed(0, 3, Part.SPRING))
        g.saveDesign(sprung)
        g.recordRun(HillMap.MEADOW, 0, 1000)
        g.selectMap(HillMap.MUD)
        assertFalse(g.owns(Part.SPRING))
        assertEquals(0, g.limitLevel)
        // A cloned car can't go in the mud until its parts are bought there too.
        g.cloneCar(HillMap.MEADOW, 0)
        assertEquals(sprung, g.design)
        assertTrue(g.problems(sprung).any { "Spring" in it })
        val rider = HillRiderState()
        assertFalse(g.sendTo(rider))
        assertEquals(Design.STARTER, rider.nextDesign)
        assertEquals(Garage.NO_SLOT, rider.nextSlot)
        assertEquals(HillMap.MUD, rider.nextMap)
        g.addCoins(Part.SPRING.price)
        assertTrue(g.unlock(Part.SPRING))
        assertTrue(g.problems(sprung).none { "Not unlocked" in it })
        g.selectMap(HillMap.MEADOW)
        assertTrue(g.owns(Part.SPRING))
        assertEquals(1, g.limitLevel)
    }

    @Test
    fun bestsAreKeptPerMap() {
        val g = Garage(MapStore())
        g.recordRun(HillMap.MEADOW, 0, 1200)
        assertTrue(g.recordRun(HillMap.ICE, 0, 300).carBest)
        assertEquals(1200, g.best(0, HillMap.MEADOW))
        assertEquals(300, g.best(0, HillMap.ICE))
        assertEquals(300, g.mapBest(HillMap.ICE))
    }

    @Test
    fun devToolsPutProgressBack() {
        val g = Garage(MapStore())
        g.addCoins(5000)
        assertTrue(g.unlock(Part.SPRING))
        assertTrue(g.raiseLimit())
        g.recordRun(HillMap.MEADOW, 0, HillMap.UNLOCK_DISTANCE)
        val second = HillMap.MEADOW.next!!
        assertTrue(g.unlocked(second))
        g.selectMap(second)
        g.addCoins(Part.SPRING.price)
        assertTrue(g.unlock(Part.SPRING))

        g.resetBests(HillMap.MEADOW)
        assertEquals(0, g.mapBest(HillMap.MEADOW))
        assertEquals(0, g.best(0, HillMap.MEADOW))

        g.resetParts(HillMap.MEADOW)
        assertFalse(g.owns(Part.SPRING, HillMap.MEADOW))
        assertTrue(g.owns(Part.SPRING, second)) // other maps keep theirs
        assertEquals(Garage.START_LIMIT, g.buildLimitOn(HillMap.MEADOW))

        g.lockMaps()
        assertFalse(g.unlocked(second))
        assertEquals(HillMap.MEADOW, g.map)

        g.setCoins(0)
        assertEquals(0, g.coins)
    }

    @Test
    fun eachMapHasItsOwnWallet() {
        val g = Garage(MapStore())
        g.addCoins(500)
        g.recordRun(HillMap.MEADOW, 0, HillMap.UNLOCK_DISTANCE)
        g.selectMap(HillMap.MUD)
        assertEquals(0, g.coins)
        g.addCoins(70)
        assertFalse(g.unlock(Part.SPRING))
        assertEquals(70, g.coinsOn(HillMap.MUD))
        assertEquals(500, g.coinsOn(HillMap.MEADOW))
        g.selectMap(HillMap.MEADOW)
        assertEquals(500, g.coins)
    }

    @Test
    fun runsPayTheMapTheyWereOn() {
        val g = Garage(MapStore())
        g.recordRun(HillMap.MEADOW, 0, HillMap.UNLOCK_DISTANCE)
        g.selectMap(HillMap.MUD)
        val rider = HillRiderState()
        g.sendTo(rider)
        rider.reset()
        g.selectMap(HillMap.MEADOW) // switched map before the run paid out
        val before = g.coinsOn(HillMap.MEADOW)
        rider.gas = true
        repeat(240) { rider.update(1f / 60f) }
        assertTrue(rider.runEarnings > 0)
        g.payOut(rider)
        assertEquals(before, g.coinsOn(HillMap.MEADOW))
        assertEquals(rider.runEarnings, g.coinsOn(HillMap.MUD))
    }

    @Test
    fun carsStayOnTheirMapUntilCloned() {
        val g = Garage(MapStore())
        val a = Design.STARTER.with(Placed(0, 3, Part.BLOCK))
        val b = Design.STARTER.with(Placed(1, 3, Part.BLOCK))
        g.saveDesign(a)
        g.select(2)
        g.saveDesign(b)
        g.recordRun(HillMap.MEADOW, 2, 1000)
        g.selectMap(HillMap.MUD)
        assertEquals(Design.STARTER, g.design)
        assertEquals(0, g.selected)
        assertFalse(g.hasCar(0))
        assertEquals(0, g.cloneTarget)
        g.cloneCar(HillMap.MEADOW, 2)
        assertEquals(b, g.design)
        assertEquals(0, g.selected)
        assertEquals(0, g.best(0))
        assertEquals(1, g.cloneTarget)
        // Editing the clone leaves the original alone.
        g.saveDesign(a)
        assertEquals(b, g.design(2, HillMap.MEADOW))
        g.selectMap(HillMap.MEADOW)
        assertEquals(2, g.selected)
        assertEquals(b, g.design)
    }

    @Test
    fun cloningIntoFullGarageReplacesTheOpenCar() {
        val g = Garage(MapStore())
        g.saveDesign(Design.STARTER.with(Placed(0, 3, Part.BLOCK)))
        g.recordRun(HillMap.MEADOW, 0, 1000)
        g.selectMap(HillMap.MUD)
        g.saveDesign(Design.STARTER)
        for (slot in 0 until Garage.SLOTS) g.select(slot)
        g.select(3)
        g.recordRun(HillMap.MUD, 3, 400)
        assertEquals(3, g.cloneTarget)
        g.cloneCar(HillMap.MEADOW, 0)
        assertEquals(Design.STARTER.with(Placed(0, 3, Part.BLOCK)), g.design)
        assertEquals(0, g.best(3))
    }

    @Test
    fun olderSavesKeepTheirCarsOnMapsAlreadyOpen() {
        val store = MapStore()
        val old = Design.STARTER.with(Placed(0, 3, Part.BLOCK))
        // A save from when cars and coins were shared, with the Mud open and car 2 selected.
        Garage(store).apply {
            select(1)
            saveDesign(old)
            addCoins(15_000)
            recordRun(HillMap.MEADOW, 1, 1000)
        }
        store.map.remove("cars_per_map_v1")
        val g = Garage(store)
        assertEquals(15_000, g.coinsOn(HillMap.MEADOW))
        assertEquals(0, g.coinsOn(HillMap.MUD))
        g.selectMap(HillMap.MUD)
        assertEquals(1, g.selected)
        assertEquals(old, g.design)
        // Maps opened later start empty.
        g.recordRun(HillMap.MUD, 1, 1000)
        g.selectMap(HillMap.MOON)
        assertFalse(g.hasCar(1))
        assertEquals(Design.STARTER, g.design)
    }
}
