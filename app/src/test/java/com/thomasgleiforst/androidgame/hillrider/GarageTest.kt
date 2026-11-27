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
    fun startsWithBuggyStandardAndNoCoins() {
        val g = Garage(MapStore())
        assertEquals(0, g.coins)
        assertEquals(Body.BUGGY, g.body)
        assertEquals(Tire.STANDARD, g.tire)
        assertEquals(CarSpec(), g.spec())
    }

    @Test
    fun upgradesCostCoinsAndImproveTheCar() {
        val g = Garage(MapStore())
        assertFalse(g.buyUpgrade(Upgrade.ENGINE))
        g.addCoins(1000)
        assertTrue(g.buyUpgrade(Upgrade.ENGINE))
        assertEquals(1000 - Upgrade.ENGINE.price(0), g.coins)
        assertEquals(1, g.level(Upgrade.ENGINE))
        assertTrue(g.spec().driveAccel > CarSpec().driveAccel)
        assertTrue(g.spec().maxSpeed > CarSpec().maxSpeed)
    }

    @Test
    fun upgradesStopAtMaxLevel() {
        val g = Garage(MapStore())
        g.addCoins(1_000_000)
        repeat(Upgrade.MAX_LEVEL) { assertTrue(g.buyUpgrade(Upgrade.AIR)) }
        assertNull(g.upgradePrice(Upgrade.AIR))
        assertFalse(g.buyUpgrade(Upgrade.AIR))
    }

    @Test
    fun partsAreBoughtOnceThenSelectable() {
        val store = MapStore()
        val g = Garage(store)
        assertFalse(g.choose(Body.MONSTER))
        g.addCoins(Body.PICKUP.price + Tire.OFFROAD.price)
        assertTrue(g.choose(Body.PICKUP))
        assertTrue(g.choose(Tire.OFFROAD))
        assertEquals(0, g.coins)
        assertTrue(g.choose(Body.BUGGY))
        assertTrue(g.choose(Body.PICKUP)) // already owned: free
        assertEquals(Body.PICKUP, Garage(store).body)
        assertEquals(Tire.OFFROAD, Garage(store).tire)
        assertTrue(g.spec().wheelRadius > Body.PICKUP.wheelRadius)
    }
}
