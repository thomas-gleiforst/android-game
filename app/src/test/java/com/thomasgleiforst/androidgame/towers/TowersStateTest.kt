package com.thomasgleiforst.androidgame.towers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class TowersStateTest {

    private fun TowersState.run(seconds: Float) = repeat((seconds * 60).toInt()) { update(1f / 60f) }

    private fun TowersState.build(type: TowerType, cell: TowersState.Cell) {
        if (buildType != type) chooseBuild(type)
        tap(cell)
    }

    @Test
    fun pathCellsAreNotBuildable() {
        val s = TowersState()
        s.tap(s.pathCells.first())
        assertTrue(s.towers.isEmpty())
        assertEquals(TowersState.START_GOLD, s.gold)
    }

    @Test
    fun buildUpgradeSpecializeAndSell() {
        val s = TowersState()
        val cell = TowersState.Cell(3, 4)
        assertFalse(cell in s.pathCells)
        s.build(TowerType.DART, cell)
        assertEquals(TowersState.START_GOLD - TowerType.DART.cost, s.gold)
        s.tap(cell)
        assertEquals(cell, s.selected)
        val t = s.towers[cell]!!
        val cost = s.upgradeCost(t)!!
        s.upgrade(cell)
        assertEquals(2, t.level)
        assertEquals(TowersState.START_GOLD - TowerType.DART.cost - cost, s.gold)
        assertNull(s.specCost(t))
        s.upgrade(cell)
        assertEquals(3, t.level)
        assertNotNull(s.specCost(t))
        assertNull(s.upgradeCost(t))
        val before = s.gold
        s.sell(cell)
        assertTrue(s.towers.isEmpty())
        assertEquals(before + (t.spent * TowersState.SELL_RATE).toInt(), s.gold)
    }

    @Test
    fun cantBuildWithoutGold() {
        val s = TowersState()
        s.build(TowerType.ZAP, TowersState.Cell(3, 4))
        s.build(TowerType.ZAP, TowersState.Cell(3, 3))
        assertEquals(1, s.towers.size)
    }

    @Test
    fun undefendedEnemiesCostLives() {
        val s = TowersState()
        s.sendWave()
        s.run(40f)
        assertTrue(s.lives < TowersState.START_LIVES)
        assertTrue(s.wave >= 1)
    }

    @Test
    fun towersKillEnemiesAndEarnGold() {
        val s = TowersState()
        s.build(TowerType.DART, TowersState.Cell(2, 1))
        s.build(TowerType.DART, TowersState.Cell(0, 3))
        s.build(TowerType.DART, TowersState.Cell(2, 3))
        val goldAfterBuilding = s.gold
        s.sendWave()
        s.run(30f)
        assertTrue(s.gold > goldAfterBuilding)
        assertEquals(TowersState.START_LIVES, s.lives)
        assertTrue(s.totalKills >= 8)
    }

    @Test
    fun armourResistsDartsButNotZaps() {
        fun damageTo(type: TowerType): Float {
            val s = TowersState(Random(1))
            s.startWaveForTest(5) // Wave 5 brings tanks.
            s.build(type, TowersState.Cell(0, 1))
            var tank: TowersState.Enemy? = null
            while (tank == null) { s.update(1f / 60f); tank = s.enemies.firstOrNull { it.kind == EnemyKind.TANK }; s.enemies.removeAll { it.kind != EnemyKind.TANK } }
            s.run(4f)
            return tank.maxHp - tank.hp
        }
        assertTrue(damageTo(TowerType.ZAP) > damageTo(TowerType.DART) * 2)
    }

    @Test
    fun mintCoinsAreCollectedByTapping() {
        val s = TowersState(Random(3))
        s.build(TowerType.MINT, TowersState.Cell(3, 4))
        s.sendWave()
        s.run(1f)
        assertEquals(1, s.coins.size)
        val c = s.coins.first()
        val before = s.gold
        s.tap(c.x, c.y)
        assertEquals(before + c.value, s.gold)
        assertTrue(s.coins.all { it.collected } || s.coins.isEmpty())
    }

    @Test
    fun splittersSplit() {
        val s = TowersState()
        s.startWaveForTest(7)
        s.build(TowerType.CANNON, TowersState.Cell(0, 1))
        var sawRunner = false
        repeat(60 * 30) {
            s.update(1f / 60f)
            s.enemies.removeAll { it.kind == EnemyKind.GRUNT }
            s.enemies.filter { it.kind == EnemyKind.SPLITTER }.forEach { it.hp = 0.1f }
            if (s.enemies.any { it.kind == EnemyKind.RUNNER }) sawRunner = true
        }
        assertTrue(sawRunner)
    }

    @Test
    fun sendingEarlyPaysABonus() {
        val s = TowersState()
        s.sendWave()
        s.enemies.clear()
        s.run(0.1f)
        while (s.waveIncoming) { s.run(0.1f); s.enemies.clear() }
        s.run(1f) // Field clear: the countdown is running.
        assertTrue(s.countdown > 0f)
        val bonus = s.earlyBonus()
        assertTrue(bonus > 0)
        val before = s.gold
        s.sendWave()
        assertEquals(before + bonus, s.gold)
        assertEquals(2, s.wave)
    }

    /** A simple bot that plays sensibly should get well past the hand-made waves, but not forever. */
    @Test
    fun reasonablePlayReachesMidGame() {
        val s = TowersState(Random(7))
        val spots = (0 until s.columns).flatMap { c -> (0 until s.rows).map { r -> TowersState.Cell(c, r) } }
            .filter { it !in s.pathCells }
            .sortedByDescending { cell -> s.pathCells.count { hypot(it.col - cell.col + 0f, it.row - cell.row + 0f) <= 2f } }
        val plan = listOf(TowerType.DART, TowerType.DART, TowerType.MINT, TowerType.CANNON, TowerType.FROST, TowerType.ZAP,
            TowerType.DART, TowerType.CANNON, TowerType.MINT, TowerType.ZAP, TowerType.FROST, TowerType.CANNON, TowerType.ZAP, TowerType.DART)
        var step = 0
        while (!s.isGameOver && s.wave < 60) {
            s.run(0.5f)
            s.coins.toList().forEach { s.tap(it.x, it.y) }
            val next = plan.getOrNull(s.towers.size)
            if (next != null) {
                if (s.gold >= next.cost) s.build(next, spots.first { it !in s.towers })
            } else {
                val t = s.towers.values.filter { s.upgradeCost(it) != null || s.specCost(it) != null }
                    .minByOrNull { s.upgradeCost(it) ?: s.specCost(it)!! }
                if (t != null) {
                    val up = s.upgradeCost(t)
                    if (up != null && s.gold >= up) s.upgrade(t.cell)
                    val sp = s.specCost(t)
                    if (sp != null && s.gold >= sp) s.specialize(t.cell, 1 + step++ % 2)
                }
            }
        }
        println("Bot reached wave ${s.wave}, kills ${s.totalKills}, towers ${s.towers.values.map { it.name + it.level }}")
        assertTrue("reached ${s.wave}", s.wave >= 12)
        assertTrue("reached ${s.wave}", s.isGameOver)
    }

    @Test
    fun saveRoundTripAndPause() {
        val s = TowersState()
        s.build(TowerType.DART, TowersState.Cell(2, 1))
        s.upgrade(TowersState.Cell(2, 1))
        s.build(TowerType.MINT, TowersState.Cell(3, 4))
        s.sendWave()
        s.run(3f)
        val copy = TowersState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.gold, copy.gold)
        assertEquals(s.wave, copy.wave)
        assertEquals(s.enemies.size, copy.enemies.size)
        assertEquals(s.coins.size, copy.coins.size)
        assertEquals(2, copy.towers[TowersState.Cell(2, 1)]!!.level)
        assertEquals(TowerType.MINT, copy.towers[TowersState.Cell(3, 4)]!!.type)
        assertEquals(s.enemies.first().x, copy.enemies.first().x, 0.0001f)
        assertEquals(s.waveIncoming, copy.waveIncoming)

        copy.paused = true
        val wave = copy.wave
        val enemyAt = copy.enemies.first().distance
        copy.run(10f)
        assertEquals(wave, copy.wave)
        assertEquals(enemyAt, copy.enemies.first().distance, 0f)
    }

    @Test
    fun oldSavesStartFresh() {
        val s = TowersState()
        assertFalse(s.loadFromString("1 100 20 3 0.0 0 0.0 0 0"))
        assertEquals(0, s.wave)
    }

    @Test
    fun healersDontStackOrHealEachOther() {
        val s = TowersState()
        s.startWaveForTest(1)
        s.enemies.clear()
        s.run(30f) // Let wave 1 finish spawning so only our enemies are on the field.
        s.enemies.clear()
        fun at(kind: EnemyKind, distance: Float) = TowersState.Enemy(kind, kind.hp * 10f, 1).also {
            it.distance = distance; it.hp = it.maxHp / 2f; s.enemies += it
        }
        val grunt = at(EnemyKind.GRUNT, 5f)
        val healers = (0 until 6).map { at(EnemyKind.HEALER, 5f + it * 0.05f) }
        s.run(1.4f)
        assertEquals(grunt.maxHp * 0.62f, grunt.hp, 0.01f)
        healers.forEach { assertEquals(it.maxHp / 2f, it.hp, 0.01f) }
    }

    @Test
    fun laterWavesCapHealers() {
        for (n in 11..80) {
            val s = TowersState()
            s.startWaveForTest(n - 1)
            val healers = s.nextWavePreview().firstOrNull { it.first == EnemyKind.HEALER }?.second ?: 0
            assertTrue("wave $n has $healers healers", healers <= 3 * (2 + n / 20))
        }
    }
}
