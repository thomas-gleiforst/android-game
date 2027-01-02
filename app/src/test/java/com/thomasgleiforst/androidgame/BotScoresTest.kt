package com.thomasgleiforst.androidgame

import com.thomasgleiforst.androidgame.alchemy.AlchemyState
import com.thomasgleiforst.androidgame.alchemy.WordGraph
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.cascade.CascadeState
import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.dodge.DodgeState
import com.thomasgleiforst.androidgame.hillrider.HillRiderState
import com.thomasgleiforst.androidgame.lucky21.Cards
import com.thomasgleiforst.androidgame.lucky21.Lucky21State
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.basePoints
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.outcome
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.total
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Outcome
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.merge.MergeBoard
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.ricochet.RicochetState
import com.thomasgleiforst.androidgame.snug.SnugState
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeBot
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState
import com.thomasgleiforst.androidgame.towers.TowerType
import com.thomasgleiforst.androidgame.towers.TowersState
import com.thomasgleiforst.androidgame.wordvault.Mark
import com.thomasgleiforst.androidgame.wordvault.WordBank
import com.thomasgleiforst.androidgame.wordvault.WordVaultState
import com.thomasgleiforst.androidgame.common.BotScores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays every game with a simple bot, a few times each, and prints the bot's best scores.
 * Those bests are the "Bot" scores shown in the app (BotScores.kt), for players to beat.
 * It takes a few minutes, so it only runs when asked:
 *   BOT_SCORES=1 ./gradlew testDebugUnitTest --tests '*BotScoresTest*'
 * When a game's rules or balance change, run it and copy the printed table into BotScores.kt.
 *
 * The bots play like a decent, unhurried player, not a perfect one: the timed games give them
 * human thinking time, and the word bots sometimes take a detour.
 */
class BotScoresTest {

    /** Each score is the bot's best of this many games, like a player's best after a few goes. */
    private val GAMES = 10

    @Test
    fun scoresToBeatReadWell() {
        assertEquals(8059, BotScores.of("LUCKY_21"))
        assertEquals(BotScores.of("BOOMTOWN_20"), BotScores.of("BOOMTOWN"))
        assertFalse(BotScores.has("OVERFLOW_ZEN"))
        assertEquals("Bot 8,059", BotScores.bar("LUCKY_21", 8059))
        assertEquals("Bot beaten!", BotScores.bar("LUCKY_21", 8060))
        assertEquals("You beat the bot's 43 waves!", BotScores.verdict("TINY_TOWERS", 44) { "$it waves" })
        assertEquals("Bot's best: 110 s. Beat it next time!", BotScores.verdict("DODGE", 12) { "$it s" })
        assertEquals("", BotScores.verdictLine("BOOMTOWN_ENDLESS", 5000))
    }

    @Test
    fun botBestScores() {
        assumeTrue("set BOT_SCORES=1 to play the bots", System.getenv("BOT_SCORES") != null)
        val scores = linkedMapOf(
            "HILL_RIDER" to hillRider(),
            "DROP_MERGE" to best("DROP_MERGE") { merge(it) },
            "TINY_TOWERS" to best("TINY_TOWERS") { towers(it) },
            "CASCADE" to best("CASCADE") { cascade(it) },
            "OVERFLOW" to best("OVERFLOW") { overflow(it) },
            "LUMEN" to best("LUMEN") { lumen(it) },
            "RICOCHET" to best("RICOCHET") { ricochet(it) },
            "BOOMTOWN_10" to best("BOOMTOWN_10") { boomtown(it, 10) },
            "BOOMTOWN_15" to best("BOOMTOWN_15") { boomtown(it, 15) },
            "BOOMTOWN_20" to best("BOOMTOWN_20") { boomtown(it, 20) },
            "LUCKY_21" to best("LUCKY_21") { lucky21(it) },
            "WORD_VAULT" to best("WORD_VAULT") { wordVault(it, timed = false) },
            "WORD_VAULT_TIMED" to best("WORD_VAULT_TIMED") { wordVault(it, timed = true) },
            "WORD_ALCHEMY" to best("WORD_ALCHEMY") { alchemy(it) },
            "SNUG" to best("SNUG") { snug(it) },
            "TOLL_BRIDGE" to best("TOLL_BRIDGE") { TollBridgeBot(TollBridgeState(Random(it)), it).play() },
            "DODGE" to best("DODGE") { dodge(it) },
        )
        println("Bot best scores, for BotScores.kt:")
        scores.forEach { (key, score) -> println("    \"$key\" to $score,") }
        scores.forEach { (key, score) -> assertTrue("$key bot scored nothing", score > 0) }
        scores.forEach { (key, score) ->
            assertEquals("$key: the app shows an old bot score, paste the table above into BotScores.kt", score, BotScores.of(key))
        }
    }

    private fun best(name: String, play: (seed: Int) -> Int): Int {
        val all = (0 until GAMES).map(play)
        println("$name bot, $GAMES games: ${all.sorted()}")
        return all.max()
    }

    private fun <T : SavableGame> T.copyInto(other: T): T = other.also { it.loadFromString(saveToString()) }

    /** The starter car on the first map: floors it, but eases off when about to flip. */
    private fun hillRider(): Int {
        val s = HillRiderState()
        var t = 0f
        while (!s.isGameOver && t < 900f) {
            val flipping = s.angle > 0.5f || (s.groundedWheels == 0 && s.angle > 0.3f)
            s.gas = !flipping
            s.brake = flipping && s.groundedWheels == 0
            s.update(1f / 60f)
            t += 1f / 60f
        }
        return s.distance
    }

    /** Tries each column and keeps the drop that scores most and leaves the board lowest. */
    private fun merge(seed: Int): Int {
        val board = MergeBoard(random = Random(seed))
        var guard = 0
        while (!board.isGameOver && guard++ < 5_000) {
            val col = (0 until board.columns).filter { board.canDrop(it) }.maxBy { c ->
                val copy = board.copyInto(MergeBoard(random = Random(0)))
                val before = copy.score
                copy.drop(c)
                val filled = (0 until copy.columns).sumOf { x -> (0 until copy.rows).count { y -> copy[x, y] != 0 } }
                val top = (0 until copy.columns).count { x -> copy[x, copy.rows - 1] != 0 }
                (copy.score - before) - filled * 6 - top * 40 - (if (copy.isGameOver) 10_000 else 0)
            }
            board.drop(col)
        }
        return board.score
    }

    /** The Tiny Towers balance bot: a fixed build order, then upgrades, then merges. */
    private fun towers(seed: Int): Int {
        val s = TowersState(Random(seed))
        val spots = (0 until s.columns).flatMap { c -> (0 until s.rows).map { r -> TowersState.Cell(c, r) } }
            .filter { it !in s.pathCells }
            .sortedByDescending { cell -> s.pathCells.count { hypot(it.col - cell.col + 0f, it.row - cell.row + 0f) <= 2f } }
        val plan = listOf(TowerType.DART, TowerType.DART, TowerType.MINT, TowerType.CANNON, TowerType.FROST, TowerType.ZAP,
            TowerType.DART, TowerType.CANNON, TowerType.MINT, TowerType.BEAM, TowerType.ZAP, TowerType.FROST, TowerType.CANNON,
            TowerType.BEAM, TowerType.ZAP, TowerType.DART)
        var step = 0
        while (!s.isGameOver && s.wave < 200) {
            s.run(0.5f)
            s.dismissIntro()
            s.coins.toList().forEach { s.tap(it.x, it.y) }
            val next = plan.getOrNull(s.towers.size)
            if (next != null) {
                if (s.gold >= next.cost) spots.firstOrNull { it !in s.towers }?.let { s.build(next, it) }
            } else {
                val t = s.towers.values.filter { s.upgradeCost(it) != null || s.specCost(it) != null }
                    .minByOrNull { s.upgradeCost(it) ?: s.specCost(it)!! }
                if (t != null) {
                    val up = s.upgradeCost(t)
                    if (up != null && s.gold >= up) s.upgrade(t.cell)
                    val sp = s.specCost(t)
                    if (sp != null && s.gold >= sp) s.specialize(t.cell, 1 + step++ % 2)
                } else {
                    val pair = s.towers.values.firstNotNullOfOrNull { a -> s.mergeCandidates(a).firstOrNull()?.let { a to it } }
                    if (pair != null && s.gold >= s.mergeCost(pair.first)) {
                        s.startMerge(pair.first.cell)
                        s.tap(pair.second.cell)
                    }
                }
            }
        }
        return s.wave
    }

    /**
     * Tries every rotation and column and keeps the one with the best board afterwards. Like a
     * person it takes time: a moment to decide, then a tap at a time while the piece keeps
     * falling, and now and then it drops a piece one column off.
     */
    private fun cascade(seed: Int): Int {
        val s = CascadeState(Random(seed))
        val slip = Random(seed + 31)
        var pieces = 0
        while (!s.isGameOver && pieces++ < 5_000) {
            var bestScore = Double.NEGATIVE_INFINITY
            var bestTurns = 0
            var bestX = s.pieceX
            for (turns in 0 until 4) for (x in 0 until s.columns) {
                val copy = s.copyInto(CascadeState(Random(0)))
                repeat(turns) { copy.rotate() }
                while (copy.pieceX > x && copy.moveLeft()) Unit
                while (copy.pieceX < x && copy.moveRight()) Unit
                if (copy.pieceX != x) continue
                val before = copy.score
                copy.hardDrop()
                val v = if (copy.isGameOver) -1e9 else cascadeValue(copy) + (copy.score - before) * 2.0
                if (v > bestScore) { bestScore = v; bestTurns = turns; bestX = x }
            }
            if (slip.nextFloat() < SLIP_CHANCE) bestX += if (slip.nextBoolean()) 1 else -1
            fun tap(action: () -> Unit) { action(); s.update(TAP_TIME) }
            s.update(THINK_TIME)
            repeat(bestTurns) { if (!s.isGameOver) tap { s.rotate() } }
            var guard = 0
            while (!s.isGameOver && s.pieceX != bestX && guard++ < 10) {
                val moved = if (s.pieceX > bestX) s.moveLeft() else s.moveRight()
                if (!moved) break
                s.update(TAP_TIME)
            }
            if (!s.isGameOver) s.hardDrop()
        }
        return s.score
    }

    private val THINK_TIME = 0.6f
    private val TAP_TIME = 0.2f
    private val SLIP_CHANCE = 0.1f

    private fun cascadeValue(s: CascadeState): Double {
        var holes = 0
        var height = 0
        var bumps = 0
        var lastTop = -1
        for (c in 0 until s.columns) {
            val top = (0 until s.rows).firstOrNull { s[c, it] != 0 } ?: s.rows
            height += s.rows - top
            for (r in top until s.rows) if (s[c, r] == 0) holes++
            if (lastTop >= 0) bumps += abs(top - lastTop)
            lastTop = top
        }
        return -height * 3.0 - holes * 25.0 - bumps * 2.0
    }

    /** The Overflow balance bot, a move every second, until the pipe wins. */
    private fun overflow(seed: Int): Int {
        val game = OverflowState(Random(seed))
        game.tap(0); game.tap(0)
        var t = 0f
        while (t < 1_800f && !game.isGameOver) {
            overflowMove(game)
            repeat(10) { game.update(0.1f) }
            t += 1f
        }
        return game.score
    }

    private fun overflowMove(game: OverflowState) {
        val n = game.tubes.size
        val moves = (0 until n).flatMap { a -> (0 until n).map { b -> a to b } }.filter { (a, b) -> game.pourAmount(a, b) > 0 }
        fun value(a: Int, b: Int): Int {
            var v = 0
            val dst = game.tubes[b]
            if (dst.isNotEmpty()) v += if (dst.last() == game.tubes[a].last()) 10 else -15
            if (game.tubes[a].all { it == game.tubes[a].last() }) v -= 8
            if (game.nozzles.any { it.tube == a } && game.isFull(a)) v += 30
            if (game.nozzles.any { it.tube == b } && game.tubes[b].size + game.pourAmount(a, b) >= OverflowState.CAPACITY) v -= 20
            return v
        }
        val best = moves.maxByOrNull { (a, b) -> value(a, b) } ?: return
        if (value(best.first, best.second) > 0) game.pour(best.first, best.second)
    }

    /**
     * Always finds the fewest turns, but like a person it needs time to see them: a second to
     * look at each piece that can turn, then a second a tap.
     */
    private fun lumen(seed: Int): Int {
        val s = LumenState(Random(seed))
        var guard = 0
        while (!s.isGameOver && guard++ < 1_000) {
            val turnable = (0 until s.size * s.size).filter { s.canTurn(it) }
            val solution = lumenSolution(s, turnable)
            if (solution == null) { s.skip(); continue }
            wait(s, THINK_PER_PIECE * turnable.size)
            for (i in solution) {
                if (s.isGameOver) break
                s.tap(i % s.size, i / s.size)
                wait(s, 1f)
            }
            while (s.solving && !s.isGameOver) s.update(0.1f)
        }
        return s.score
    }

    private val THINK_PER_PIECE = 1.8f

    private fun wait(s: LumenState, seconds: Float) {
        var t = 0f
        while (t < seconds && !s.isGameOver && !s.solving) { s.update(0.1f); t += 0.1f }
    }

    private fun lumenSolution(s: LumenState, turnable: List<Int>): List<Int>? {
        val par = s.minTurns()
        if (par < 0) return null
        for (mask in 0 until (1 shl turnable.size)) {
            if (Integer.bitCount(mask) != par) continue
            val copy = s.copyInto(LumenState(Random(0)))
            val taps = turnable.filterIndexed { k, _ -> (mask shr k) and 1 == 1 }
            taps.forEach { copy.tap(it % s.size, it / s.size) }
            if (copy.solved) return taps
        }
        return null
    }

    /**
     * Thinks through a dozen shots like a person: it follows only the first few balls for a couple
     * of seconds, likes hits on low bricks best, and its finger is never quite where it wants.
     */
    private fun ricochet(seed: Int): Int {
        val s = RicochetState(Random(seed))
        val hand = Random(seed + 57)
        while (!s.isGameOver && s.turn < 500) {
            fun danger(g: RicochetState) = (0 until RicochetState.ROWS).sumOf { r ->
                (0 until RicochetState.COLS).sumOf { c -> (g[c, r]?.hp ?: 0) * (1.0 + r * r / 8.0) }
            }
            fun shoot(g: RicochetState, angle: Double) =
                g.launch(g.launchX + (cos(angle) * 5).toFloat(), RicochetState.LAUNCH_Y - (sin(angle) * 5).toFloat())
            val angle = (0 until 12).map { 0.2 + (it + hand.nextDouble()) * (PI - 0.4) / 12 }.minBy { a ->
                val copy = s.copyInto(RicochetState(Random(0)))
                copy.setBalls(minOf(s.ballCount, 8))
                shoot(copy, a)
                var t = 0f
                var left = 0.0
                var gained = 0
                // Stops just before the volley ends, as the rows move down then.
                while (copy.flying && t < 2.5f) {
                    left = danger(copy)
                    gained = copy.gained
                    copy.update(0.05f)
                    t += 0.05f
                }
                // An extra ball is worth a detour.
                left - gained * s.turn * 2.0
            }
            shoot(s, angle + (hand.nextDouble() - 0.5) * 0.06)
            while (s.flying) s.update(0.05f)
        }
        return s.score
    }

    /** You play your turns the way the AI rivals do, against three of them. */
    private fun boomtown(seed: Int, rounds: Int): Int {
        val game = BoomtownState(Random(9_000 + seed)).apply { setRivals(3); setRounds(rounds); start() }
        var ticks = 0
        while (game.phase != BoomtownState.OVER && ticks++ < 200_000) {
            if (game.phase == BoomtownState.OFFER) { game.declineOffer(); continue }
            if (game.phase == BoomtownState.DEBT) { game.autoSettle(); continue }
            if (game.current == BoomtownState.HUMAN && game.phase != BoomtownState.MOVING) game.aiStep()
            else game.update(0.1f)
        }
        return game.netWorth(BoomtownState.HUMAN)
    }

    /** The Lucky 21 balance bot: clear if it can, never bust if it can help it. */
    private fun lucky21(seed: Int): Int {
        val game = Lucky21State(Random(seed))
        fun rate(cards: List<Int>): Double = when (outcome(cards)) {
            Outcome.CLEAR, Outcome.FIVE -> 1000.0 + basePoints(cards)
            Outcome.BUST -> -1000.0
            else -> {
                val t = total(cards)
                -(if (t in 12..16) 30.0 else 0.0) - t - cards.size * 2
            }
        }
        var guard = 0
        while (!game.isGameOver && game.deckNo <= 30 && guard++ < 10_000) {
            if (game.phase == Lucky21State.Phase.DECK_DONE) { game.nextDeck(); continue }
            val card = game.current
            val best = (0 until Lucky21State.LANES).maxBy { rate(game.lanes[it] + card) }
            if (Cards.isJoker(card) && game.canHold && game.held < 0 && game.lanes.all { total(it) < 12 }) { game.hold(); continue }
            if (rate(game.lanes[best] + card) < -500 && game.canHold) { game.hold(); continue }
            game.place(best)
        }
        return game.score
    }

    /**
     * Guesses a word that fits the clues so far, but like a hasty person it only goes by the
     * green letters and the grey ones, not the yellows. It also only thinks of some of the
     * words: a random third of the answer list. When none of those fit, it tries any real word.
     * Long words are harder to think of, so there it more and more often plays one that ignores the clues.
     * In the timed mode each guess also takes it a while, longer for longer words.
     */
    private fun wordVault(seed: Int, timed: Boolean): Int {
        val bank = WordBank.load { File(wordsDir, it).readText() }
        val s = WordVaultState(bank, Random(seed))
        s.timed = timed
        var vaults = 0
        while (!s.isGameOver && vaults++ < 300) {
            val rnd = Random(seed * 1000 + vaults)
            val answers = bank.answers(s.length)
            val pool = answers.filter { rnd.nextFloat() < 0.33f }.shuffled(rnd) + allWords(s.length).shuffled(rnd)
            while (s.phase == WordVaultState.Phase.PLAYING) {
                val known = s.guesses
                val stuck = rnd.nextFloat() < STUCK_PER_LETTER * (s.length - 5)
                val candidate = pool.firstOrNull { w -> w !in known && (stuck || known.all { g -> fitsGreenAndGrey(w, g, s.marks(g)) }) }
                    ?: answers.first { it !in known }
                candidate.forEach { s.type(it) }
                s.update(GUESS_TIME + GUESS_TIME_PER_LETTER * s.length)
                if (s.phase == WordVaultState.Phase.PLAYING) s.enter()
            }
            if (!s.isGameOver) s.next()
        }
        return s.score
    }

    private val STUCK_PER_LETTER = 0.12f
    private val GUESS_TIME = 5f
    private val GUESS_TIME_PER_LETTER = 2f

    private fun fitsGreenAndGrey(word: String, guess: String, marks: List<Mark>): Boolean = guess.indices.all { i ->
        when (marks[i]) {
            Mark.CORRECT -> word[i] == guess[i]
            Mark.ABSENT -> guess.indices.any { j -> guess[j] == guess[i] && marks[j] != Mark.ABSENT } || guess[i] !in word
            else -> true
        }
    }

    private val validWords by lazy { listOf("valid.txt", "valid-long.txt").flatMap { File(wordsDir, it).readLines() }.map { it.trim().lowercase() }.filter { it.isNotEmpty() } }
    private fun allWords(length: Int) = validWords.filter { it.length == length }

    /** Knows the shortest chain, but a third of the time tries some other word first. */
    private fun alchemy(seed: Int): Int {
        val words = alchemyWords
        val s = AlchemyState(words, Random(seed))
        val rnd = Random(seed + 77)
        var guard = 0
        while (s.phase != AlchemyState.Phase.OVER && guard++ < 2_000) {
            when (s.phase) {
                AlchemyState.Phase.PLAYING -> {
                    val path = words.path(s.current, s.goal)
                    val detour = words.neighbours(s.current).filter { it !in s.chain && it != s.goal }
                    val word = if (path == null) null
                        else if (rnd.nextFloat() < 0.33f && detour.isNotEmpty()) detour.random(rnd)
                        else path[1]
                    if (word == null || !s.play(word)) s.skip()
                }
                else -> s.next()
            }
        }
        return s.score
    }

    /**
     * Places one piece at a time wherever it leaves the tidiest board, without planning how the
     * other two will fit. It saves its spins for when nothing fits as dealt.
     */
    private fun snug(seed: Int): Int {
        val s = SnugState(Random(seed))
        val n = SnugState.SIZE
        var guard = 0
        while (!s.isGameOver && guard++ < 20_000) {
            var bestValue = Int.MIN_VALUE
            var move = Triple(-1, 0, 0)
            for ((slot, piece) in s.tray.withIndex()) {
                if (piece == null) continue
                for (row in 0 until n) for (col in 0 until n) {
                    if (!s.canPlace(piece, col, row)) continue
                    val gone = s.wouldClear(piece, col, row)
                    val added = piece.cells.map { SnugState.Cell(col + it.col, row + it.row) }.toSet()
                    fun full(c: Int, r: Int): Boolean {
                        if (c !in 0 until n || r !in 0 until n) return true
                        val cell = SnugState.Cell(c, r)
                        return cell !in gone && (cell in added || s[c, r] != 0)
                    }
                    // Fewer edges between filled and empty cells means fewer awkward gaps.
                    var edges = 0
                    for (r in 0 until n) for (c in 0 until n) if (!full(c, r)) {
                        if (full(c - 1, r)) edges++
                        if (full(c + 1, r)) edges++
                        if (full(c, r - 1)) edges++
                        if (full(c, r + 1)) edges++
                    }
                    val value = gone.size * 2 - edges + piece.cells.size
                    if (value > bestValue) { bestValue = value; move = Triple(slot, col, row) }
                }
            }
            if (move.first >= 0) { s.place(move.first, move.second, move.third); continue }
            // Nothing fits as it lies: turn a piece that would fit another way.
            s.turn((0 until SnugState.TRAY).first { s.canPlaceAnywhere(it) })
        }
        return s.score
    }

    /**
     * Watches the blocks heading its way and slides to the spot that stays clear longest, but
     * reacts like a person: it sees the screen as it was a moment ago, and a finger has a top speed.
     */
    private fun dodge(seed: Int): Int {
        val s = DodgeState(Random(seed))
        s.resize(1080f, 1920f)
        val dt = 1f / 60f
        val delayed = ArrayDeque<List<DodgeState.Obstacle>>()
        val speed = s.width * FINGER_SPEED
        val lag = REACTION_FRAMES * dt
        var target = s.playerX
        while (!s.isGameOver && s.score < 600f) {
            delayed.addLast(s.obstacles.toList())
            if (delayed.size > REACTION_FRAMES) {
                val seen = delayed.removeFirst()
                // How long sliding towards x stays clear of the blocks it saw, up to a second ahead.
                fun clearFor(x: Float): Float {
                    var t = 0f
                    while (t < 1f) {
                        val px = s.playerX + (x - s.playerX).coerceIn(-speed * t, speed * t)
                        val hit = seen.any { o ->
                            val reach = (o.size + s.playerSize) / 2f
                            abs(o.x - px) < reach && abs(o.y + o.speed * (t + lag) - s.playerY) < reach
                        }
                        if (hit) return t
                        t += 1f / 30f
                    }
                    return 1f
                }
                val candidates = (0..24).map { s.playerSize / 2f + it * (s.width - s.playerSize) / 24f }
                target = candidates.maxBy { clearFor(it) * 10f - abs(it - s.width / 2f) / s.width * 0.5f - abs(it - s.playerX) / s.width }
            }
            val step = speed * dt
            s.movePlayerTo(s.playerX + (target - s.playerX).coerceIn(-step, step))
            s.update(dt)
        }
        return s.score.toInt()
    }

    private val REACTION_FRAMES = 12
    private val FINGER_SPEED = 3f

    private fun TowersState.run(seconds: Float) = repeat((seconds * 60).toInt()) { update(1f / 60f) }

    private fun TowersState.build(type: TowerType, cell: TowersState.Cell) {
        clearSelection() // Close any open tower panel first, as a player would.
        if (buildType != type) chooseBuild(type)
        tap(cell)
    }

    private fun AlchemyState.play(word: String): Boolean {
        repeat(input.length) { backspace() }
        word.forEach { type(it) }
        return enter()
    }

    private val wordsDir = listOf(File("src/main/assets/words"), File("app/src/main/assets/words")).first { it.isDirectory }
    private val alchemyWords by lazy {
        WordGraph.fromText(File(wordsDir, "answers.txt").readText(), File(wordsDir, "valid.txt").readText())
    }
}
