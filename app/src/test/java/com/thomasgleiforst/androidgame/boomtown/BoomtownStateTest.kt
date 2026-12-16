package com.thomasgleiforst.androidgame.boomtown

import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.BUY
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.CARD
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.CHOOSE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.HUMAN
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.LOT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.MOVING
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.OFFER
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.OVER
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.ROLL
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.SETUP
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.UPGRADE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BoomtownStateTest {

    /** Plays your turns the way the AI would, and turns down every offer. */
    private fun playToEnd(game: BoomtownState, maxTicks: Int = 200_000) {
        var ticks = 0
        while (game.phase != OVER && ticks++ < maxTicks) {
            if (game.phase == OFFER) { game.declineOffer(); continue }
            if (game.phase == BoomtownState.DEBT) { game.autoSettle(); continue }
            if (game.current == HUMAN && game.phase != MOVING) game.aiStep()
            else game.update(0.1f)
        }
    }

    private fun newGame(seed: Int, rivals: Int = 3, rounds: Int = 15) = BoomtownState(Random(seed)).apply {
        setRivals(rivals)
        setRounds(rounds)
        start()
    }

    @Test
    fun boardHasSixDistrictsOfTwo() {
        val lots = (0 until BoomtownState.SIZE).filter { BoomtownState.KIND[it] == LOT }
        assertEquals(12, lots.size)
        lots.forEach { assertEquals(BoomtownState.DISTRICT[it], BoomtownState.DISTRICT[BoomtownState.partner(it)]) }
    }

    @Test
    fun gamesFinishWithinTheRoundLimit() {
        repeat(40) { seed ->
            val game = newGame(seed, rivals = 1 + seed % 3, rounds = BoomtownState.ROUND_CHOICES[seed % 3])
            playToEnd(game)
            assertEquals("seed $seed", OVER, game.phase)
            assertTrue(game.round <= game.maxRounds)
            // Money never goes negative and only live players own lots.
            for (p in 0 until game.players) assertTrue(game.cash[p] >= 0)
            for (s in 0 until BoomtownState.SIZE) {
                val o = game.owner[s]
                if (o >= 0) assertFalse(game.out[o])
            }
        }
    }

    @Test
    fun balanceReport() {
        var humanWins = 0
        var broke = 0
        var games = 0
        val worth = mutableListOf<Int>()
        val low = mutableListOf<Int>()
        repeat(200) { seed ->
            val game = newGame(1000 + seed, rivals = 3, rounds = 15)
            playToEnd(game)
            games++
            if (game.humanWon) humanWins++
            broke += (0 until game.players).count { game.out[it] }
            worth += game.netWorth(HUMAN)
            low += (0 until game.players).minOf { game.netWorth(it) }
        }
        println("Boomtown, 3 rivals, 15 rounds: bot won $humanWins/$games, players broke $broke, " +
            "median net worth ${worth.sorted()[worth.size / 2]}, median poorest ${low.sorted()[low.size / 2]}")
        // Four equal-ish players: the bot shouldn't win nearly always or nearly never.
        assertTrue(humanWins in 20..120)
    }

    @Test
    fun endlessGamesEndWithOnePlayerLeft() {
        val rounds = mutableListOf<Int>()
        var humanWins = 0
        repeat(60) { seed ->
            val game = newGame(500 + seed, rivals = 1 + seed % 3, rounds = 0)
            assertTrue(game.endless)
            playToEnd(game, maxTicks = 2_000_000)
            assertEquals("seed $seed", OVER, game.phase)
            // Either you went broke, or everyone else did.
            assertTrue(game.out[HUMAN] || game.alive() == listOf(HUMAN))
            rounds += game.round
            if (game.humanWon) humanWins++
        }
        rounds.sort()
        println("Boomtown endless: rounds median ${rounds[rounds.size / 2]}, range ${rounds.first()}..${rounds.last()}, bot won $humanWins/60")
    }

    @Test
    fun keepPlayingTurnsAFinishedGameEndless() {
        var continued = 0
        repeat(20) { seed ->
            val game = newGame(700 + seed, rivals = 3, rounds = 15)
            playToEnd(game)
            if (!game.canKeepPlaying) return@repeat
            assertEquals(15, game.round)
            game.keepPlaying()
            continued++
            assertTrue(game.endless)
            assertEquals(16, game.round)
            assertEquals(HUMAN, game.current)
            assertEquals(ROLL, game.phase)
            // Rents don't jump straight to round-16 endless levels.
            assertEquals(1.1f, game.boom(), 0.001f)
            val copy = BoomtownState()
            assertTrue(copy.loadFromString(game.saveToString()))
            assertEquals(game.saveToString(), copy.saveToString())
            playToEnd(game, maxTicks = 2_000_000)
            assertEquals(OVER, game.phase)
            assertTrue(game.out[HUMAN] || game.alive() == listOf(HUMAN))
        }
        assertTrue(continued > 10)
    }

    @Test
    fun setsOnlyNeedsTheWholePair() {
        val game = BoomtownState(Random(4)).apply { setRivals(1); setsOnly = true; start() }
        assertTrue(game.setsOnly)
        game.owner[1] = HUMAN
        assertFalse(game.canBuild(1))
        game.owner[2] = HUMAN
        assertTrue(game.canBuild(1))
        // Can't be changed once the game has started.
        game.setsOnly = false
        assertTrue(game.setsOnly)
        val copy = BoomtownState()
        assertTrue(copy.loadFromString(game.saveToString()))
        assertTrue(copy.setsOnly)
    }

    @Test
    fun whenShortYouChooseWhatToSell() {
        val game = newGame(21, rivals = 1)
        game.owner[1] = HUMAN; game.level[1] = 2
        game.owner[8] = 1; game.level[8] = 3
        game.cash[HUMAN] = 10
        game.roll(); game.choose(game.moveOptions().first())
        forceLand(game, 8)
        assertEquals(BoomtownState.DEBT, game.phase)
        val owed = game.debtOwed
        assertEquals(game.rent(8), owed)
        assertEquals(1, game.debtTo)
        // Nothing is sold for you, and the game waits.
        assertEquals(2, game.level[1])
        game.update(5f)
        assertEquals(BoomtownState.DEBT, game.phase)
        game.sellUpgrade(1)
        assertEquals(1, game.level[1])
        assertEquals(10 + BoomtownState.upgradeCost(1) / 2, game.cash[HUMAN])
        val rivalBefore = game.cash[1]
        game.sellToBank(1)
        assertEquals(-1, game.owner[1])
        // Paid once there was enough, or still short and waiting.
        if (game.phase != BoomtownState.DEBT) assertEquals(rivalBefore + owed, game.cash[1])
    }

    @Test
    fun givingUpEndsTheGame() {
        val game = newGame(22, rivals = 1)
        game.owner[1] = HUMAN
        game.owner[19] = 1; game.level[19] = 3
        game.cash[HUMAN] = 0
        game.roll(); game.choose(game.moveOptions().first())
        forceLand(game, 19)
        assertEquals(BoomtownState.DEBT, game.phase)
        game.giveUp()
        assertTrue(game.out[HUMAN])
        assertEquals(OVER, game.phase)
    }

    @Test
    fun youPickOneDieOrTheSum() {
        val game = newGame(3)
        game.roll()
        assertEquals(CHOOSE, game.phase)
        val opts = game.moveOptions()
        assertTrue(game.dieA in opts && game.dieB in opts && game.dieA + game.dieB in opts)
        game.choose(99)
        assertEquals(CHOOSE, game.phase)
        game.choose(opts.first())
        assertEquals(MOVING, game.phase)
    }

    @Test
    fun buyingAndUpgradingAndRent() {
        val game = newGame(5, rivals = 1)
        // Walk to Puddle Lane (space 1) and buy it.
        game.roll(); game.choose(game.moveOptions().first())
        forceLand(game, 1)
        assertEquals(BUY, game.phase)
        game.buy()
        assertEquals(HUMAN, game.owner[1])
        assertEquals(BoomtownState.START_CASH - 60, game.cash[HUMAN])
        assertEquals(BoomtownState.baseRent(1), game.rent(1))
        game.owner[2] = HUMAN
        assertEquals(BoomtownState.baseRent(1) * 2, game.rent(1))
    }

    @Test
    fun landingOnYourOwnLotOffersAnUpgrade() {
        val game = newGame(6, rivals = 1)
        game.owner[1] = HUMAN
        game.roll(); game.choose(game.moveOptions().first())
        forceLand(game, 1)
        assertEquals(UPGRADE, game.phase)
        game.upgrade()
        assertEquals(1, game.level[1])
        assertEquals(BoomtownState.baseRent(1) * BoomtownState.LEVEL_MULT[1], game.rent(1))
    }

    @Test
    fun buildOneUpgradeBeforeRolling() {
        val game = newGame(8, rivals = 1)
        game.owner[1] = HUMAN; game.owner[4] = HUMAN
        assertEquals(listOf(1, 4), game.buildable())
        game.build(1)
        assertEquals(1, game.level[1])
        assertEquals(BoomtownState.START_CASH - BoomtownState.upgradeCost(1), game.cash[HUMAN])
        // Only one build per turn, and not after rolling.
        assertFalse(game.canBuild(4))
        assertTrue(game.buildable().isEmpty())
        game.roll()
        assertFalse(game.canBuild(4))
        assertTrue(game.fx.any { it.from == HUMAN && it.amount == BoomtownState.upgradeCost(1) })
    }

    @Test
    fun landingUpgradeIsHalfPrice() {
        val game = newGame(12, rivals = 1)
        game.owner[1] = HUMAN
        game.roll(); game.choose(game.moveOptions().first())
        forceLand(game, 1)
        val before = game.cash[HUMAN]
        game.upgrade()
        assertEquals(before - BoomtownState.landingCost(1), game.cash[HUMAN])
    }

    @Test
    fun buyingEverythingDoesNotWinEveryGame() {
        // The exploit: buy every rival lot you can afford, then sit back.
        fun play(buyer: Boolean): Int {
            var wins = 0
            repeat(150) { seed ->
                val game = newGame(3000 + seed, rivals = 3, rounds = 0)
                var ticks = 0
                while (game.phase != OVER && ticks++ < 2_000_000) {
                    if (game.phase == OFFER) { game.declineOffer(); continue }
                    if (game.phase == BoomtownState.DEBT) { game.autoSettle(); continue }
                    if (buyer && game.current == HUMAN && game.phase == ROLL) {
                        val lot = (0 until BoomtownState.SIZE).filter { game.canBuyOut(it) && game.cash[HUMAN] - game.quote(it)!! >= 150 }
                            .minByOrNull { game.quote(it)!! }
                        if (lot != null) game.buyOut(lot)
                    }
                    if (game.current == HUMAN && game.phase != MOVING) game.aiStep() else game.update(0.1f)
                }
                if (game.humanWon) wins++
            }
            return wins
        }
        val plain = play(false)
        val buyer = play(true)
        println("Boomtown endless, 3 rivals: plain bot won $plain/150, buy-everything bot won $buyer/150")
        assertTrue(buyer < 100)
    }

    @Test
    fun rivalsKeepTheirLastLotAndTheirPairs() {
        val game = newGame(7, rivals = 2)
        game.owner[8] = 1
        assertEquals(null, game.quote(8))
        assertTrue(game.refusal(8)!!.contains("last lot"))
        game.owner[11] = 1; game.owner[13] = 1
        assertTrue(game.refusal(11)!!.contains("pair"))
        // Nearly broke, they'll sell anything.
        game.cash[1] = 50
        assertTrue(game.quote(11) != null)
    }

    @Test
    fun buyingOutARival() {
        val game = newGame(7, rivals = 2)
        game.owner[8] = 1
        game.owner[1] = 1; game.owner[4] = 1
        val q = game.quote(8)!!
        assertTrue(q > BoomtownState.price(8))
        assertTrue(game.canBuyOut(8))
        game.buyOut(8)
        assertEquals(HUMAN, game.owner[8])
        assertEquals(BoomtownState.START_CASH - q, game.cash[HUMAN])
        assertEquals(BoomtownState.START_CASH + q, game.cash[1])
        // One buy-out per turn, and Penny now charges more.
        assertFalse(game.canBuyOut(1))
        val again = game.quote(1)!!
        game.boughtFrom[1] = 0
        assertTrue(again > game.quote(1)!!)
    }

    @Test
    fun saveAndLoadRestoresTheGame() {
        val game = newGame(9)
        repeat(300) { if (game.phase == OFFER) game.declineOffer() else if (game.phase == BoomtownState.DEBT) game.autoSettle() else if (game.current == HUMAN && game.phase != MOVING) game.aiStep() else game.update(0.1f) }
        val copy = BoomtownState(Random(1))
        assertTrue(copy.loadFromString(game.saveToString()))
        assertEquals(game.saveToString(), copy.saveToString())
        assertTrue(copy.hasProgress)
    }

    @Test
    fun setupIsNotProgress() {
        val game = BoomtownState()
        assertEquals(SETUP, game.phase)
        assertFalse(game.hasProgress)
        game.setRivals(2)
        game.start()
        assertEquals(ROLL, game.phase)
        assertEquals(3, game.players)
    }

    @Test
    fun cardsResolve() {
        // Drawing many cards never leaves the game stuck.
        val game = newGame(11)
        var cards = 0
        var ticks = 0
        while (game.phase != OVER && ticks++ < 100_000) {
            if (game.phase == CARD) cards++
            if (game.phase == OFFER) game.declineOffer()
            else if (game.phase == BoomtownState.DEBT) game.autoSettle()
            else if (game.current == HUMAN && game.phase != MOVING) game.aiStep() else game.update(0.1f)
        }
        assertTrue(cards > 0)
    }

    /** Puts the mover one space before [space] with one step to go, then lets it land. */
    private fun forceLand(game: BoomtownState, space: Int) {
        game.pos[game.current] = (space - 1).mod(BoomtownState.SIZE)
        val f = BoomtownState::class.java.getDeclaredField("stepsLeft").apply { isAccessible = true }
        f.setInt(game, 1)
        game.update(BoomtownState.HOP_TIME + 0.001f)
    }
}
