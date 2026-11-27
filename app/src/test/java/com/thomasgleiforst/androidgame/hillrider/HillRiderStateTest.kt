package com.thomasgleiforst.androidgame.hillrider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HillRiderStateTest {

    private fun run(state: HillRiderState, seconds: Float) {
        repeat((seconds * 60).toInt()) { state.update(1f / 60f) }
    }

    @Test
    fun carSettlesOnTheGroundWithoutCrashing() {
        val s = HillRiderState()
        run(s, 3f)
        assertFalse(s.isGameOver)
        assertEquals(2, s.groundedWheels)
        assertEquals(0, s.distance)
    }

    @Test
    fun gasDrivesForwardAndUsesFuel() {
        val s = HillRiderState()
        s.gas = true
        run(s, 3f)
        assertTrue(s.distance > 10)
        assertTrue(s.fuel < 1f)
    }

    @Test
    fun runningOutOfFuelEndsTheRun() {
        val s = HillRiderState()
        s.fuel = 0f
        s.gas = true
        run(s, 5f)
        assertEquals(HillRiderState.End.OUT_OF_FUEL, s.end)
    }
}
