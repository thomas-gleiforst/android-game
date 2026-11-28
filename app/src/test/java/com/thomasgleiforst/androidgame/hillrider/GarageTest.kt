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
        assertEquals(6, g.columns)
        assertEquals(4, g.rows)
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
    fun buildAreaGrowsUntilTheBiggest() {
        val g = Garage(MapStore())
        g.addCoins(1_000_000)
        while (g.nextAreaPrice != null) assertTrue(g.buyArea())
        assertNull(g.nextAreaPrice)
        assertFalse(g.buyArea())
        assertEquals(12, g.columns)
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
    fun encodeRoundTrip() {
        for (d in Designs.all.values) assertEquals(d, Design.decode(d.encode()))
    }
}
