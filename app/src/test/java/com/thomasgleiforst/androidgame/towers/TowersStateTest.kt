package com.thomasgleiforst.androidgame.towers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TowersStateTest {

    @Test
    fun pathCellsAreNotBuildable() {
        val s = TowersState()
        val pathCell = s.pathCells.first()
        s.tap(pathCell)
        assertTrue(s.towers.isEmpty())
        assertEquals(TowersState.START_GOLD, s.gold)
    }

    @Test
    fun buildAndUpgradeSpendGold() {
        val s = TowersState()
        val cell = TowersState.Cell(3, 4)
        assertFalse(cell in s.pathCells)
        s.tap(cell)
        assertEquals(TowersState.START_GOLD - TowersState.BUILD_COST, s.gold)
        s.tap(cell)
        assertEquals(2, s.towers[cell]!!.level)
        assertEquals(TowersState.START_GOLD - TowersState.BUILD_COST - TowersState.UPGRADE_BASE, s.gold)
    }

    @Test
    fun undefendedEnemiesCostLives() {
        val s = TowersState()
        repeat(60 * 60) { s.update(1f / 60f) }
        assertTrue(s.lives < TowersState.START_LIVES)
        assertTrue(s.wave >= 1)
    }

    @Test
    fun towersKillEnemiesAndEarnGold() {
        val s = TowersState()
        // Two towers beside the first stretch of path.
        s.tap(TowersState.Cell(2, 1))
        s.tap(TowersState.Cell(0, 3))
        val goldAfterBuilding = s.gold
        repeat(60 * 20) { s.update(1f / 60f) }
        assertTrue(s.gold > goldAfterBuilding)
        assertEquals(TowersState.START_LIVES, s.lives)
    }
}
