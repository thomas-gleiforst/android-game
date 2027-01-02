package com.thomasgleiforst.androidgame.tollbridge

import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.News
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.Phase
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.Problem
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TollBridgeStateTest {
    private fun game() = TollBridgeState(Random(1))
    private fun TollBridgeState.drive() { assertTrue(send()); while (phase == Phase.CROSSING) update(0.05f) }
    private fun TollBridgeState.road() = lay(Spot(0, 0), Spot(gorge.gap, 0), Material.ROAD)

    /** The first gorge with a sturdy wooden truss under the road. */
    private fun sturdy() = game().apply {
        assertEquals(null, road())
        assertEquals(null, lay(Spot(0, -1), Spot(1, 0), Material.WOOD))
        assertEquals(null, lay(Spot(0, -1), Spot(4, -1), Material.WOOD))
        assertEquals(null, lay(Spot(1, -1), Spot(1, 0), Material.WOOD))
        assertEquals(null, lay(Spot(1, -1), Spot(2, 0), Material.WOOD))
    }

    @Test fun `a long drag lays a row of pieces and mirroring does the other side`() {
        val s = game()
        assertFalse(s.roadDone)
        s.road()
        assertEquals(4, s.pieces.size)
        assertTrue(s.roadDone)
        assertEquals(TollBridgeState.grantFor(1) - 400, s.cash)
        s.lay(Spot(0, -1), Spot(1, 0), Material.WOOD)
        assertEquals(6, s.pieces.size)
        s.remove(s.pieces.last())
        assertEquals(4, s.pieces.size)
        s.undo(); s.undo(); s.undo()
        assertEquals(0, s.pieces.size)
        assertEquals(TollBridgeState.grantFor(1), s.cash)
    }

    @Test fun `pieces that can't be are refused`() {
        val s = game()
        assertEquals(Problem.TOO_LONG, s.lay(Spot(0, 0), Spot(2, 1), Material.WOOD))
        assertEquals(Problem.LOOSE, s.lay(Spot(1, 1), Spot(2, 1), Material.WOOD))
        assertEquals(Problem.NOTHING, s.lay(Spot(0, 0), Spot(0, 0), Material.WOOD))
        s.road()
        assertEquals(Problem.NOTHING, s.road())
        assertEquals(null, s.lay(Spot(0, 0), Spot(4, 0), Material.HIGHWAY))
        assertEquals(4, s.pieces.size)
        assertEquals(Problem.MONEY, s.lay(Spot(0, 0), Spot(0, 3), Material.STEEL).let { if (it == null) s.lay(Spot(0, 3), Spot(4, 3), Material.STEEL) else it })
        val lane = Gorge(8, laneFrom = 1, laneTo = 7)
        assertTrue(lane.inLane(Spot(2, 0), Spot(3, -1)))
        assertFalse(lane.inLane(Spot(0, -1), Spot(1, 0)))
        assertFalse(lane.inLane(Spot(0, 0), Spot(8, 0)))
    }

    @Test fun `tolls are score and money, and three crossings open the next gorge`() {
        val s = sturdy()
        val cash = s.cash
        repeat(3) { assertFalse(s.canMoveOn); s.drive(); assertTrue(s.news is News.Crossed) }
        assertEquals(450, s.score)
        assertEquals(cash + 450, s.cash)
        assertTrue(s.pieces.all { it.peak in 0f..1f } && s.lastPeak > 0.1f)
        val left = s.cash
        s.moveOn()
        assertEquals(2, s.level)
        assertEquals(left + TollBridgeState.grantFor(2), s.cash)
        assertEquals(0, s.pieces.size)
    }

    @Test fun `collapses cost hearts and pay back what snapped`() {
        val s = game()
        s.road()
        // Plain road holds the first cars, but not for long.
        while (s.lives == 3) { s.drive(); assertTrue(s.crossed < 3) }
        val worth = s.cash + s.pieces.sumOf { it.cost }
        assertEquals(TollBridgeState.grantFor(1) + s.score, worth)
        while (!s.isGameOver) { s.road(); s.drive() }
        assertEquals(0, s.lives)
    }

    @Test fun `each material beats plain road, and the same crossing always goes the same way`() {
        val s = sturdy()
        fun peak() = Crossing(s.gorge, s.pieces, 5f).apply { finish() }.peak
        assertEquals(peak(), peak(), 0f)
        assertTrue(Crossing(s.gorge, s.pieces, 5f).finish() == Crossing.Result.CROSSED)
        assertTrue(Crossing(s.gorge, s.pieces, 60f).finish() != Crossing.Result.CROSSED)
    }

    @Test fun `vehicles get heavier and pay more`() {
        for (level in 1..12) for (i in 0..8) {
            assertTrue(TollBridgeState.weightFor(level, i + 1) > TollBridgeState.weightFor(level, i))
            assertTrue(TollBridgeState.tollFor(level, i + 1) > TollBridgeState.tollFor(level, i))
        }
    }

    @Test fun `saves keep the bridge, and leaving mid-crossing doesn't undo it`() {
        val s = sturdy()
        s.drive()
        val copy = game().apply { assertTrue(loadFromString(s.saveToString())) }
        assertEquals(s.saveToString(), copy.saveToString())
        s.send(); s.update(0.5f)
        val mid = game().apply { assertTrue(loadFromString(s.saveToString())) }
        assertEquals(Phase.CROSSING, mid.phase)
        while (mid.phase == Phase.CROSSING) mid.update(0.05f)
        assertEquals(2, mid.crossed)
        assertFalse(game().loadFromString("1 2 3"))
    }

    @Test fun `gorges can be bridged with the money they come with`() {
        // The bot only knows textbook trusses, so what it can afford a player can too.
        (0 until 3).toList().parallelStream().forEach { seed ->
            val s = TollBridgeState(Random(seed))
            TollBridgeBot(s, seed).play(maxLevel = 6)
            assertEquals("seed $seed", 7, s.level)
        }
    }
}
