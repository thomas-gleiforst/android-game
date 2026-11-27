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

    @Test
    fun saveRoundTripContinuesTheSameRun() {
        val s = HillRiderState()
        s.gas = true
        run(s, 3f)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.distance, copy.distance)
        assertEquals(s.fuel, copy.fuel, 0f)
        // Both continue identically from the same state.
        copy.gas = true
        run(s, 1f)
        run(copy, 1f)
        assertEquals(s.carX, copy.carX, 0.01f)
    }

    @Test
    fun pausedCarDoesNotMove() {
        val s = HillRiderState()
        s.gas = true
        run(s, 2f)
        s.paused = true
        val x = s.carX
        run(s, 2f)
        assertEquals(x, s.carX, 0f)
    }
}
