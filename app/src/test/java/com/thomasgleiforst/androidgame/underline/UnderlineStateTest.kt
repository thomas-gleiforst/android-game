package com.thomasgleiforst.androidgame.underline

import com.thomasgleiforst.androidgame.underline.UnderlineState.Kind
import com.thomasgleiforst.androidgame.underline.UnderlineState.Person
import com.thomasgleiforst.androidgame.underline.UnderlineState.Phase
import com.thomasgleiforst.androidgame.underline.UnderlineState.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

class UnderlineStateTest {
    private val HOME = Kind.HOME.ordinal
    private val OFFICE = Kind.OFFICE.ordinal
    private val SHOP = Kind.SHOP.ordinal
    private val PARK = Kind.PARK.ordinal

    /** Four stations in a row, 2 apart, and a park two below the third. */
    private fun row(vararg crowd: Person, river: List<Pair<Float, Float>> = emptyList()) = UnderlineState(Random(1)).apply {
        stage(
            Station(0, 2, Kind.HOME), Station(2, 2, Kind.OFFICE), Station(4, 2, Kind.SHOP), Station(6, 2, Kind.HOME), Station(4, 4, Kind.PARK),
            riverAt = river, crowd = crowd.toList(),
        )
    }

    private fun UnderlineState.finishDay() {
        open()
        var guard = 0
        while (phase == Phase.RUSH && !isGameOver && guard++ < 10_000) update(0.05f)
    }

    @Test fun `new cities have room between stations and the river`() {
        for (seed in 0 until 40) {
            val s = UnderlineState(Random(seed))
            assertEquals(4, s.stations.size)
            for (a in s.stations) {
                for (b in s.stations) if (a !== b) assertTrue(max(abs(a.x - b.x), abs(a.y - b.y)) >= 2)
                assertTrue(s.river.zipWithNext().all { (p, q) -> UnderlineState.gap(a.x.toFloat(), a.y.toFloat(), p, q) > 0.5f })
            }
            assertEquals(UnderlineState.crowdOn(1), s.people.size)
            assertTrue(s.people.all { s.stations[it.station].kind.ordinal != it.kind })
            assertFalse(s.hasProgress)
        }
    }

    @Test fun `dragging extends, retracts, joins in between and closes a loop`() {
        val s = row()
        assertTrue(s.connect(0, 1))
        assertEquals(1, s.lines[0].trains)
        assertTrue(s.connect(1, 3))
        assertEquals(listOf(0, 1, 3), s.lines[0].stops)
        // From a stop in the middle the new one joins next to it, where it costs least.
        assertTrue(s.connect(1, 2))
        assertEquals(listOf(0, 1, 2, 3), s.lines[0].stops)
        assertEquals(6, s.trackUsed)
        assertTrue(s.connect(3, 2)) // Back along the line.
        assertEquals(listOf(0, 1, 2), s.lines[0].stops)
        assertTrue(s.connect(2, 4))
        assertTrue(s.connect(4, 0))
        assertTrue(s.lines[0].loop)
        assertEquals(4, s.lines[0].legs)
        s.tapStation(4); s.tapStation(2)
        assertFalse(s.lines[0].loop)
        assertEquals(listOf(0, 1), s.lines[0].stops)
    }

    @Test fun `a drag away from the line starts the next one`() {
        val s = row()
        s.connect(0, 1)
        assertTrue(s.connect(2, 4))
        assertEquals(1, s.selected)
        assertEquals(listOf(2, 4), s.lines[1].stops)
        s.select(0)
        assertFalse(s.connect(3, 4))
        assertTrue(s.note.isNotEmpty())
    }

    @Test fun `edits that need too much track are refused, and undo goes back`() {
        val s = UnderlineState(Random(1))
        s.stage(Station(0, 0, Kind.HOME), Station(7, 0, Kind.OFFICE), Station(0, 9, Kind.SHOP))
        s.mark(); assertTrue(s.connect(0, 1)); s.settle()
        s.mark(); assertFalse(s.connect(1, 2)); s.settle()
        assertTrue(s.note, s.note.startsWith("That needs"))
        assertEquals(listOf(0, 1), s.lines[0].stops)
        s.undo()
        assertTrue(s.lines[0].stops.isEmpty())
        assertEquals(0, s.lines[0].trains)
        assertFalse(s.canUndo)
    }

    @Test fun `crossing the river costs extra`() {
        val s = row(river = listOf(-2f to 3f, 9f to 3f))
        assertEquals(2, s.legCost(1, 2))
        assertEquals(2 + UnderlineState.RIVER_COST, s.legCost(2, 4))
    }

    @Test fun `people change lines to get there`() {
        val s = row(Person(0, PARK, 0f), Person(4, HOME, 1f), Person(0, OFFICE, 2f))
        s.connect(0, 1); s.connect(1, 2)
        assertFalse(s.canTravel(0, PARK))
        assertEquals(2, s.withoutRoute)
        s.select(1); s.connect(2, 4)
        assertEquals(0, s.withoutRoute)
        s.finishDay()
        assertEquals(3, s.delivered)
        assertEquals(0, s.missed)
        assertEquals(3 * UnderlineState.POINTS + UnderlineState.PERFECT_POINTS, s.score)
        assertEquals(Phase.REWARD, s.phase)
        assertEquals(3, s.offers.size)
    }

    @Test fun `people without a way there end up angry, and too many end the run`() {
        val s = row(*Array(UnderlineState.MAX_ANGRY - 1) { Person(4, SHOP, 0f) })
        s.connect(0, 1)
        s.finishDay()
        assertEquals(UnderlineState.MAX_ANGRY - 1, s.angry)
        assertFalse(s.isGameOver)
        val t = row(*Array(UnderlineState.MAX_ANGRY) { Person(4, SHOP, 0f) })
        t.connect(0, 1)
        t.finishDay()
        assertTrue(t.isGameOver)
    }

    @Test fun `boosting speeds a line up and drains the battery`() {
        fun day(boost: Boolean) = row(Person(0, SHOP, 0f)).apply {
            connect(0, 1); connect(1, 2); open()
            if (boost) boosting = 0
            while (phase == Phase.RUSH) update(0.02f)
        }
        val slow = day(false)
        val quick = day(true)
        assertTrue("${quick.time} vs ${slow.time}", quick.time < slow.time * 0.7f)
        assertTrue(quick.power < quick.battery)
        assertEquals(slow.battery, slow.power)
    }

    @Test fun `trains never carry more than their seats`() {
        val s = row(*Array(20) { Person(0, OFFICE, 0f) })
        s.connect(0, 1); s.open()
        while (s.phase == Phase.RUSH && !s.isGameOver) {
            s.update(0.05f)
            assertTrue(s.trains.all { it.riders.size <= s.seats })
        }
        assertEquals(20, s.delivered + s.missed)
    }

    @Test fun `saves come back mid day and play on the same`() {
        val bot = UnderlineBot(3)
        val s = bot.play(maxDays = 4)
        assertEquals(5, s.day)
        val line = s.lines.indexOfFirst { it.stops.size > 1 }
        s.select(line)
        s.open()
        repeat(200) { s.update(0.05f) }
        val copy = UnderlineState(Random(9))
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.saveToString(), copy.saveToString())
        while (s.phase == Phase.RUSH && !s.isGameOver) { s.update(0.05f); copy.update(0.05f) }
        assertEquals(s.score, copy.score)
        assertEquals(s.angry, copy.angry)
        assertFalse(copy.loadFromString("1 2 3"))
        assertEquals(1, copy.day)
    }

    @Test fun `every upgrade does what it says and the next day is ready`() {
        val seen = mutableSetOf<UnderlineState.Reward>()
        for (seed in 0 until 12) {
            val s = UnderlineBot(seed).play(maxDays = 3)
            if (s.isGameOver) continue
            while (s.phase == Phase.PLAN) s.open()
            while (s.phase == Phase.RUSH && !s.isGameOver) s.update(0.1f)
            if (s.phase != Phase.REWARD) continue
            for (offer in s.offers) {
                val c = UnderlineState(Random(seed)).also { it.loadFromString(s.saveToString()) }
                c.choose(offer)
                seen += offer
                assertEquals(s.day + 1, c.day)
                assertEquals(Phase.PLAN, c.phase)
                assertTrue(c.people.isNotEmpty())
                when (offer) {
                    UnderlineState.Reward.TRACK -> assertEquals(s.track + UnderlineState.REWARD_TRACK + UnderlineState.STATION_TRACK, c.track)
                    UnderlineState.Reward.TRAIN -> assertEquals(s.spareTrains + 1, c.spareTrains)
                    UnderlineState.Reward.LINE -> { assertEquals(s.lines.size + 1, c.lines.size); assertEquals(s.spareTrains + 1, c.spareTrains) }
                    UnderlineState.Reward.SEATS -> assertEquals(s.seats + 2, c.seats)
                    UnderlineState.Reward.POWER -> assertTrue(c.power > s.battery)
                    UnderlineState.Reward.TUNNEL -> assertTrue(c.tunnels && c.trackUsed <= s.trackUsed)
                    UnderlineState.Reward.SORRY -> assertEquals(max(0, s.angry - UnderlineState.SORRY_HEALS), c.angry)
                }
            }
        }
        assertTrue("$seen", seen.size >= 4)
    }

    @Test fun `the run gets harder until the bot loses`() {
        val days = (0 until 5).map { UnderlineBot(it).play().also { s -> assertTrue(s.isGameOver) }.day }
        println("Underline bot days: $days")
        assertTrue("$days", days.average() in 5.0..40.0)
    }
}
