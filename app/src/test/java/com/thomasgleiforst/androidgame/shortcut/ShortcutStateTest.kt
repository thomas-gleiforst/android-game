package com.thomasgleiforst.androidgame.shortcut

import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.CELLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.COLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.index
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.neighbour
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Ground
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Paved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShortcutStateTest {
    private fun game(seed: Int = 1) = ShortcutState(Random(seed))

    private fun ShortcutState.run(seconds: Float) = repeat((seconds * 20).toInt()) { update(0.05f) }

    private fun ShortcutState.isOpen(cell: Int) = cell >= 0 && groundAt(cell) == Ground.GRASS && buildingAt(cell) == null && !hasRoad(cell)

    /** A two by two block of open grass, by its top left square. */
    private fun ShortcutState.block(): Int = (0 until CELLS).first { c ->
        c % COLS < COLS - 1 && c / COLS < ShortcutState.ROWS - 1 && listOf(c, c + 1, c + COLS, c + COLS + 1).all { isOpen(it) }
    }

    @Test
    fun driversFindTheirOwnWayOverTheGrassAndWearATrack() {
        val s = game()
        s.run(30f)
        assertTrue(s.score > 0)
        assertEquals(ShortcutState.HEARTS, s.hearts)
        assertTrue((0 until CELLS).any { c -> (0 until 8).any { s.track(c, it) > 0f } })
        s.run(14f)
        assertTrue("busy grass turns into a cheap track", (0 until CELLS).any { s.isWorn(it) && s.price(it) == ShortcutState.WORN_PRICE })
    }

    @Test
    fun aRoadMakesTheTripFaster() {
        val s = game()
        val home = s.buildings.first { !it.isPlace }
        s.update(0.05f)
        val before = s.tripTime(home)
        val bot = ShortcutBot(s, think = 1f)
        bot.play(maxSeconds = 3f)
        assertTrue("$before to ${s.tripTime(home)}", s.tripTime(home) < before * 0.6f)
    }

    @Test
    fun pavingCostsPerSquareAndErasingGivesItAllBack() {
        val s = game()
        val c = s.block()
        assertEquals(Paved.DONE, s.pave(c, c + 1))
        assertEquals(ShortcutState.START_ASPHALT - 4, s.asphalt)
        assertEquals(Paved.ALREADY, s.pave(c + 1, c))
        assertEquals(Paved.DONE, s.pave(c + 1, c + 1 + COLS))
        assertEquals(ShortcutState.START_ASPHALT - 6, s.asphalt)
        // Joining two squares that both have a road is free.
        assertEquals(Paved.DONE, s.pave(c, c + 1 + COLS))
        assertEquals(ShortcutState.START_ASPHALT - 6, s.asphalt)
        assertTrue(s.erase(c + 1))
        assertEquals(ShortcutState.START_ASPHALT - 4, s.asphalt)
        // Taking up one of the last two takes up the other, which would lead nowhere.
        assertTrue(s.erase(c))
        assertEquals(ShortcutState.START_ASPHALT, s.asphalt)
        assertFalse(s.hasRoad(c + 1 + COLS))
        assertFalse(s.erase(c))
    }

    @Test
    fun diagonalsDontCross() {
        val s = game()
        val c = s.block()
        assertEquals(Paved.DONE, s.pave(c, c + COLS + 1))
        assertEquals(Paved.BLOCKED, s.pave(c + 1, c + COLS))
        assertEquals(Paved.BLOCKED, s.pave(c, c + 2))
    }

    @Test
    fun aRoadThatCostsTooMuchIsntBuilt() {
        val s = game()
        var refused = false
        for (c in 0 until CELLS) for (d in 0 until 4) {
            val n = neighbour(c, d)
            if (n < 0) continue
            val before = s.asphalt
            val cost = s.price(c) + s.price(n)
            when (s.pave(c, n)) {
                Paved.DONE -> assertEquals(before - cost, s.asphalt)
                Paved.TOO_DEAR -> { refused = true; assertTrue(cost > before); assertEquals(before, s.asphalt) }
                else -> assertEquals(before, s.asphalt)
            }
        }
        assertTrue(refused)
    }

    @Test
    fun roundaboutsGoOnJunctionsOnly() {
        val s = game()
        val c = s.block()
        s.pave(c, c + 1)
        assertFalse(s.toggleRoundabout(c))
        s.pave(c, c + COLS)
        s.pave(c, c + COLS + 1)
        assertTrue(s.toggleRoundabout(c))
        assertEquals(0, s.kits)
        assertTrue("taken off again", s.toggleRoundabout(c))
        assertEquals(1, s.kits)
        s.toggleRoundabout(c)
        s.erase(c)
        assertEquals("comes back with the road", 1, s.kits)
    }

    @Test
    fun aDayEndsWithADeliveryAndAChoice() {
        val s = game()
        s.run(ShortcutState.DAY + 1f)
        assertEquals(2, s.day)
        assertEquals(ShortcutState.START_ASPHALT + ShortcutState.DELIVERY, s.asphalt)
        assertEquals(2, s.offers.toSet().size)
        val score = s.score
        s.run(5f)
        assertEquals("the town waits for the choice", score, s.score)
        assertEquals(0f, s.dayTime, 0f)
        s.choose(s.offers[0])
        s.run(1f)
        assertTrue(s.dayTime > 0f)
    }

    @Test
    fun unhappyDriversEndTheGame() {
        val s = game(3)
        var t = 0
        while (!s.isGameOver && t++ < 60_000) {
            if (s.offers.isNotEmpty()) s.choose(s.offers[0])
            s.update(0.05f)
        }
        assertTrue(s.isGameOver)
        assertTrue(s.lastGiveUp >= 0)
        assertFalse(s.offerResume)
    }

    @Test
    fun everyHomeCanAlwaysReachItsPlace() {
        for (seed in 0 until 4) {
            val s = game(seed)
            ShortcutBot(s).play(maxSeconds = 400f) {
                for (b in s.buildings) if (!b.isPlace) assertTrue("seed $seed", s.tripTime(b) < 1_000f)
            }
        }
    }

    @Test
    fun carsKeepApartOnRoads() {
        val s = game(2)
        ShortcutBot(s).play(maxSeconds = 300f) {
            for ((_, queue) in s.cars.filter { it.to >= 0 }.groupBy { it.from to it.to }) {
                queue.sortedBy { it.pos }.zipWithNext { a, b -> assertTrue("${b.pos - a.pos}", b.pos - a.pos > 0.2f) }
            }
        }
    }

    @Test
    fun aSavedTownCarriesOnTheSame() {
        val s = game(5)
        ShortcutBot(s).play(maxSeconds = 130f)
        val copy = game(6)
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.saveToString(), copy.saveToString())
        assertTrue(copy.hasProgress)
        copy.run(10f)
        assertNotEquals(s.saveToString(), copy.saveToString())
        assertFalse(copy.loadFromString("1 2 3"))
        assertEquals(1, copy.day)
    }

    @Test
    fun pavingBeatsDoingNothing() {
        fun average(think: Float) = (0 until 6).map { ShortcutBot(game(it), think).play(maxSeconds = 900f) }.average()
        assertTrue(average(4f) > average(1e9f) * 2)
    }
}
