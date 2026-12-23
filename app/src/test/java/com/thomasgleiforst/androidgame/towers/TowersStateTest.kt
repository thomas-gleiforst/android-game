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
        clearSelection() // Close any open tower panel first, as a player would.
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
            TowerType.DART, TowerType.CANNON, TowerType.MINT, TowerType.BEAM, TowerType.ZAP, TowerType.FROST, TowerType.CANNON,
            TowerType.BEAM, TowerType.ZAP, TowerType.DART)
        var step = 0
        val mergeBot = true
        while (!s.isGameOver && s.wave < 90) {
            s.run(0.5f)
            s.dismissIntro()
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
                } else if (mergeBot) {
                    // Everything maxed: merge pairs, then rebuild in the freed space.
                    val pair = s.towers.values.firstNotNullOfOrNull { a -> s.mergeCandidates(a).firstOrNull()?.let { a to it } }
                    if (pair != null && s.gold >= s.mergeCost(pair.first)) {
                        s.startMerge(pair.first.cell)
                        s.tap(pair.second.cell)
                    }
                }
            }
        }
        println("Bot reached wave ${s.wave}, kills ${s.totalKills}, towers ${s.towers.values.map { it.name + it.level }}")
        assertTrue("reached ${s.wave}", s.wave >= 12)
        assertTrue("reached ${s.wave}", s.isGameOver)
    }

    /** Boss waves should be a step up from the waves around them, not a wall. */
    @Test
    fun bossWavesAreCloseToNormalWaves() {
        val s = TowersState(Random(1))
        fun health(n: Int): Float {
            s.startWaveForTest(n - 1)
            return s.nextWavePreview().sumOf { (kind, count) -> (kind.hp * count).toDouble() }.toFloat()
        }
        for (n in 20..90 step 10) {
            val normal = (n - 4 until n).map { health(it) }.average().toFloat()
            val boss = health(n)
            assertTrue("wave $n has ${boss / normal}x the health of the waves before", boss <= 1.5f * normal)
            assertEquals(TowersState.bossCount(n), s.nextWavePreview().first { it.first == EnemyKind.BOSS }.second)
        }
    }

    @Test
    fun deepFreezeSlowsBossesHard() {
        fun slowest(spec: Int): Float {
            val s = TowersState()
            s.startWaveForTest(1); s.run(30f); s.enemies.clear()
            maxedTower(s, TowerType.FROST, TowersState.Cell(0, 3), spec = spec)
            val boss = TowersState.Enemy(EnemyKind.BOSS, 1_000_000f, 1).also { it.distance = 3.5f; s.enemies += it }
            s.run(1.5f)
            return boss.speed / EnemyKind.BOSS.speed
        }
        assertEquals(BOSS_DEEP_CHILL, slowest(1), 0.01f)
        assertEquals(BOSS_CHILL, slowest(2), 0.01f)
    }

    /** A quiet board with one tower and nothing else coming, for testing troop rules. */
    private fun quietBoard(type: TowerType, cell: TowersState.Cell, spec: Int = 1): Pair<TowersState, TowersState.Tower> {
        val s = TowersState()
        s.startWaveForTest(1); s.run(30f); s.enemies.clear()
        return s to maxedTower(s, type, cell, spec)
    }

    @Test
    fun newTroopsAreExplainedAndWaitForTheCard() {
        val s = TowersState(Random(1))
        s.startWaveForTest(12)
        assertEquals(EnemyKind.BLAZER, s.intro)
        val before = s.enemies.size
        s.run(3f)
        assertEquals("nothing moves while the card is up", before, s.enemies.size)
        s.dismissIntro()
        s.run(3f)
        assertTrue(s.enemies.any { it.kind == EnemyKind.BLAZER })
        s.startWaveForTest(15); assertEquals(EnemyKind.SHIELD, s.intro)
        s.startWaveForTest(18); assertEquals(EnemyKind.BRUTE, s.intro)
        // Basic kinds only get the banner.
        val early = TowersState(Random(1)); early.startWaveForTest(3); assertNull(early.intro)
        for (kind in listOf(EnemyKind.BLAZER, EnemyKind.SHIELD, EnemyKind.BRUTE)) assertTrue(kind.tip.isNotEmpty())
    }

    @Test
    fun restartingClosesTheTroopCard() {
        val s = TowersState(Random(1))
        s.startWaveForTest(12)
        assertEquals(EnemyKind.BLAZER, s.intro)
        s.reset()
        assertNull(s.intro)
        assertFalse(s.hasProgress)
    }

    @Test
    fun blazersIgnoreFrost() {
        val (s, _) = quietBoard(TowerType.FROST, TowersState.Cell(0, 3), spec = 1)
        val blazer = TowersState.Enemy(EnemyKind.BLAZER, 1_000_000f, 1).also { it.distance = 3.5f; s.enemies += it }
        val grunt = TowersState.Enemy(EnemyKind.GRUNT, 1_000_000f, 1).also { it.distance = 3.5f; s.enemies += it }
        s.run(1.5f)
        assertEquals(EnemyKind.BLAZER.speed, blazer.speed, 0.001f)
        assertTrue(grunt.speed < EnemyKind.GRUNT.speed)
        assertTrue("frost still hurts", blazer.hp < blazer.maxHp)
    }

    @Test
    fun shockwaveStillStunsBlazers() {
        val (s, _) = quietBoard(TowerType.CANNON, TowersState.Cell(0, 3), spec = 1)
        val blazer = TowersState.Enemy(EnemyKind.BLAZER, 1_000_000f, 1).also { it.distance = 3.5f; s.enemies += it }
        var stunned = false
        repeat(120) { s.update(1f / 60f); if (blazer.speed == 0f) stunned = true }
        assertTrue(stunned)
        assertTrue("stun isn't a freeze", blazer.freezeTime <= 0f)
    }

    @Test
    fun riotShieldsBlockShotsFromTheFront() {
        val s = TowersState()
        val zap = TowersState.Tower(TowersState.Cell(0, 3), TowerType.ZAP)
        val cannon = TowersState.Tower(TowersState.Cell(0, 3), TowerType.CANNON)
        fun facing(dirX: Float, dirY: Float) = TowersState.Enemy(EnemyKind.SHIELD, 10f, 1).also {
            it.x = 2.5f; it.y = 3.5f; it.dirX = dirX; it.dirY = dirY
        }
        // Walking towards the tower: blocked. Walking away or past it: hit.
        assertTrue(s.shieldBlocks(facing(-1f, 0f), zap))
        assertFalse(s.shieldBlocks(facing(1f, 0f), zap))
        assertFalse(s.shieldBlocks(facing(0f, 1f), zap))
        // Cannon blasts go round the shield.
        assertFalse(s.shieldBlocks(facing(-1f, 0f), cannon))
    }

    @Test
    fun brutesNeedATeam() {
        val s = TowersState()
        s.startWaveForTest(1); s.run(30f); s.enemies.clear()
        val towers = listOf(TowersState.Cell(0, 3), TowersState.Cell(0, 4), TowersState.Cell(0, 2))
            .map { maxedTower(s, TowerType.ZAP, it, spec = 2) }
        fun damage(team: Int): Float {
            towers.forEachIndexed { i, t -> t.cooldown = if (i < team) 0f else 1_000f }
            val e = TowersState.Enemy(EnemyKind.BRUTE, 1_000_000f, 1).also { it.distance = 3.5f; s.enemies += it }
            s.update(1f / 60f)
            s.enemies.remove(e)
            return e.maxHp - e.hp
        }
        val one = damage(1)
        val three = damage(3)
        assertTrue("one tower $one, three towers $three", three > one * 5f)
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
    fun healersDontStackAndHealEachOtherWeakly() {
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
        assertEquals(grunt.maxHp * 0.65f, grunt.hp, 0.01f)
        healers.forEach { assertEquals(it.maxHp * 0.55f, it.hp, 0.01f) }
    }

    @Test
    fun laterWavesCapHealers() {
        for (n in 11..80) {
            val s = TowersState()
            s.startWaveForTest(n - 1)
            val healers = s.nextWavePreview().firstOrNull { it.first == EnemyKind.HEALER }?.second ?: 0
            assertTrue("wave $n has $healers healers", healers <= 3 * (3 + n / 15))
        }
    }

    private fun maxedTower(s: TowersState, type: TowerType, cell: TowersState.Cell, spec: Int = 1): TowersState.Tower {
        s.cheatGoldForTest(10_000)
        s.build(type, cell)
        s.upgrade(cell); s.upgrade(cell); s.specialize(cell, spec)
        return s.towers[cell]!!
    }

    @Test
    fun mergingTwoMaxedTowersMakesAStarredOneAndFreesTheCell() {
        val s = TowersState()
        val a = maxedTower(s, TowerType.ZAP, TowersState.Cell(3, 3))
        val b = maxedTower(s, TowerType.ZAP, TowersState.Cell(3, 4))
        maxedTower(s, TowerType.DART, TowersState.Cell(2, 3))
        assertEquals(listOf(b), s.mergeCandidates(a))
        val damage = a.damage
        val gold = s.gold
        s.startMerge(a.cell)
        assertEquals(a.cell, s.mergeFrom)
        s.tap(b.cell)
        assertEquals(1, a.stars)
        assertFalse(b.cell in s.towers)
        assertEquals(gold - TowersState.MERGE_BASE_COST, s.gold)
        assertTrue(a.damage > damage * 2)
        assertTrue(s.mergeCandidates(a).isEmpty()) // No other one-star Zap yet.

        // Stars survive a save.
        val copy = TowersState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(1, copy.towers[a.cell]!!.stars)
    }

    @Test
    fun mergeGainsShowWhatTheNextStarGives() {
        val s = TowersState()
        val zap = maxedTower(s, TowerType.ZAP, TowersState.Cell(3, 3))
        val gains = s.mergeGains(zap)
        assertTrue(gains.toString(), gains[0].startsWith("Damage ") && "×2.5" in gains[0])
        assertTrue(gains.toString(), gains[1].startsWith("Chain 8 → 9"))
        assertEquals(0, zap.stars) // Previewing doesn't change the tower.
        val mint = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 4))
        val bankGains = s.mergeGains(mint)
        assertEquals(bankGains.toString(), listOf("Interest 10% → 22%", "Max 25 → 55", "Coins 8 → 16"), bankGains)
        val dart = maxedTower(s, TowerType.DART, TowersState.Cell(2, 3))
        assertTrue(s.mergeGains(dart)[1].startsWith("Range "))
        val young = TowersState().also { it.build(TowerType.DART, TowersState.Cell(3, 3)) }
        assertTrue(young.mergeGains(young.towers.values.first()).isEmpty())
    }

    @Test
    fun mergeCancelsOnTapElsewhere() {
        val s = TowersState()
        val a = maxedTower(s, TowerType.ZAP, TowersState.Cell(3, 3))
        maxedTower(s, TowerType.ZAP, TowersState.Cell(3, 4))
        s.startMerge(a.cell)
        s.tap(TowersState.Cell(0, 9))
        assertNull(s.mergeFrom)
        assertEquals(0, a.stars)
        assertFalse(TowersState.Cell(0, 9) in s.towers) // The cancelling tap doesn't build.
    }

    @Test
    fun beamHeatsUpOnABoss() {
        val s = TowersState()
        s.startWaveForTest(1)
        s.run(30f)
        s.enemies.clear()
        val beam = maxedTower(s, TowerType.BEAM, TowersState.Cell(0, 3), spec = 2)
        val boss = TowersState.Enemy(EnemyKind.BOSS, 100_000f, 1).also { it.distance = 3.5f; s.enemies += it }
        s.update(0.1f)
        val early = boss.maxHp - boss.hp
        s.run(2.2f)
        assertTrue(beam.heat > 0.99f)
        val before = boss.hp
        s.update(0.1f)
        val late = before - boss.hp
        assertTrue("beam ramps: $early -> $late", late > early * 3)

        // It can't hold full heat forever: it overheats and goes quiet for a moment.
        s.run(2.5f)
        assertTrue(beam.overheat > 0f || beam.heat < 0.5f)

        // Melter also burns a share of max health, so huge enemies always go down.
        val melter = TowersState()
        melter.startWaveForTest(1); melter.run(30f); melter.enemies.clear()
        maxedTower(melter, TowerType.BEAM, TowersState.Cell(0, 3), spec = 1)
        val big = TowersState.Enemy(EnemyKind.BOSS, 1_000_000f, 1).also { it.distance = 3.5f; melter.enemies += it }
        melter.update(0.5f)
        assertTrue(big.maxHp - big.hp >= big.maxHp * 0.0099f)
    }

    @Test
    fun mintsCountTheGoldTheyMake() {
        val s = TowersState()
        val mint = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 4), spec = 2)
        s.sendWave()
        s.run(12f)
        assertTrue(mint.earned > 0)
        assertEquals(mint.earned % mint.coinValue, 0)
        val bank = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 3), spec = 1)
        val before = bank.earned
        s.startWaveForTest(1)
        repeat(25) { s.enemies.clear(); s.run(1f) } // Clear the wave by hand so it pays interest.
        assertTrue("bank earned ${bank.earned - before}", bank.earned - before >= bank.interestCap)

        // Totals survive a save, and coins on the ground still credit their mint.
        val copy = TowersState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(mint.earned, copy.towers[mint.cell]!!.earned)
        assertEquals(bank.earned, copy.towers[bank.cell]!!.earned)
    }

    /** Holding enemies in place (frozen, blocked) mustn't let mints keep printing coins. */
    @Test
    fun mintsMakeAFixedNumberOfCoinsPerWave() {
        val s = TowersState()
        val mint = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 4), spec = 2) // Magnet: collects itself.
        s.sendWave()
        s.run(3f) // Let the first grunts walk on.
        // A stalled wave: one enemy that never moves or dies.
        s.enemies.clear()
        s.queueClearForTest()
        s.enemies += TowersState.Enemy(EnemyKind.BOSS, 1_000_000f, 1).also { it.distance = 0.5f; it.stunTime = 1_000f }
        repeat(120) { s.update(0.5f); s.coins.toList().forEach { s.tap(it.x, it.y) } }
        assertEquals(TowersState.MINT_COINS * mint.coinValue, mint.earned)
        // The next wave refills it.
        s.enemies.clear(); s.sendWave(); s.run(12f)
        s.coins.toList().forEach { s.tap(it.x, it.y) }
        assertEquals(2 * TowersState.MINT_COINS * mint.coinValue, mint.earned)
    }

    @Test
    fun mergedBanksPaySlightlyMoreThanTwo() {
        val s = TowersState()
        val a = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 3), spec = 1)
        val b = maxedTower(s, TowerType.MINT, TowersState.Cell(3, 4), spec = 1)
        val twoRate = a.interestRate + b.interestRate
        val twoCap = a.interestCap + b.interestCap
        a.earned = 100; b.earned = 50
        s.startMerge(a.cell)
        s.tap(b.cell)
        assertEquals(1, a.stars)
        assertTrue(a.interestRate > twoRate && a.interestRate < twoRate * 1.2f)
        assertTrue(a.interestCap > twoCap && a.interestCap < twoCap * 1.2f)
        assertEquals(150, a.earned)
    }

    @Test
    fun tapOffSelectedTowerOnlyClosesPanel() {
        val s = TowersState()
        val tower = TowersState.Cell(3, 4)
        val grass = TowersState.Cell(3, 3)
        assertFalse(grass in s.pathCells)
        s.build(TowerType.DART, tower)
        s.chooseBuild(TowerType.CANNON)
        s.tap(tower)
        assertEquals(tower, s.selected)
        val gold = s.gold
        // The build bar was hidden, so this tap must not build a Cannon.
        s.tap(grass)
        assertNull(s.selected)
        assertFalse(grass in s.towers)
        assertEquals(gold, s.gold)
        // With the build bar showing again, the next tap builds.
        s.tap(grass)
        assertEquals(TowerType.CANNON, s.towers[grass]?.type)
    }

    @Test
    fun buildMorePlacesMaxLevelCopies() {
        val s = TowersState()
        val original = maxedTower(s, TowerType.CANNON, TowersState.Cell(3, 3), spec = 2)
        assertEquals(original.spent, s.maxedCost(TowerType.CANNON))
        s.tap(original.cell)
        s.startCopying(original.cell)
        assertNull(s.selected)
        assertEquals(2, s.buildSpec)
        assertEquals("Siege Gun", s.buildName())
        val gold = s.gold
        s.tap(TowersState.Cell(3, 4))
        s.tap(TowersState.Cell(2, 3))
        val copies = listOf(TowersState.Cell(3, 4), TowersState.Cell(2, 3)).map { s.towers[it]!! }
        copies.forEach {
            assertEquals(4, it.level); assertEquals(2, it.spec); assertEquals(s.maxedCost(TowerType.CANNON), it.spent)
        }
        assertEquals(gold - 2 * s.maxedCost(TowerType.CANNON), s.gold)
        assertEquals(2, s.mergeCandidates(original).size)
        // Picking the card again goes back to plain towers.
        s.chooseBuild(TowerType.CANNON)
        assertEquals(0, s.buildSpec)
        assertEquals(TowerType.CANNON, s.buildType)
        assertEquals(TowerType.CANNON.cost, s.buildCost())
    }
}
