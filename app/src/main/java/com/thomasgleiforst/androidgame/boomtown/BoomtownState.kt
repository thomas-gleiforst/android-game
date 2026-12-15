package com.thomasgleiforst.androidgame.boomtown

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Boomtown: a short property game against 1 to 3 AI rivals.
 *
 * Twenty spaces in a loop. Each turn you roll two dice and move their total, or spend a steer
 * token to move by just one of the dice instead (land right on Start or the Café for another).
 * Landing on a lot for sale lets you buy it; landing on someone
 * else's lot costs rent. Before rolling you may build one upgrade (up to 3 levels) on any lot you
 * own (or, with [setsOnly], only on full pairs), and landing on your own lot offers an upgrade at
 * half price. Owning both lots of a district doubles their rent.
 *
 * Before rolling you can tap a rival's lot to get a price for it and buy it outright, and rivals
 * will sometimes offer to buy one of yours. When you owe more cash than you have, the game stops
 * and you choose what to sell: upgrades or lots back to the bank at half price, or a lot to a rival
 * who wants it. AIs sell their cheapest things first. Anyone who still can't pay is out.
 *
 * The game ends after a set number of rounds (or when you're out, or every rival is). Endless games
 * have no round limit, and rents rise 10% a round after round 10 until one player is left. Whoever has
 * the highest net worth (cash plus what their lots and upgrades cost) wins. Your net worth is
 * your score.
 */
class BoomtownState(private val random: Random = Random.Default) : SavableGame {

    companion object {
        const val SIZE = 20
        const val HUMAN = 0
        const val MAX_PLAYERS = 4
        const val MAX_LEVEL = 3
        const val START_CASH = 1000
        const val PAYDAY = 100
        const val TAX = 75
        const val STORM_PER_LEVEL = 25
        const val PARTY = 25
        const val POT_SEED = 50
        /** Seconds per space while a token moves. */
        const val HOP_TIME = 0.17f
        /** How long an AI waits before each decision, so you can follow it. */
        const val AI_THINK = 0.75f
        /** Pause after a turn so its result can be read. */
        const val END_PAUSE = 0.9f
        /** An AI makes at most one offer per this many rounds. */
        const val OFFER_GAP = 3
        const val START_STEER = 2
        const val MAX_STEER = 3
        /** How much better a one-die move must look before an AI spends a steer token on it. */
        private const val STEER_WORTH = 70f
        const val WINS_KEY = "BOOMTOWN_WINS"

        /** Where the best net worth for games of [rounds] rounds (0 for endless) is kept. */
        fun bestKey(rounds: Int) = if (rounds == 0) "BOOMTOWN_ENDLESS" else "BOOMTOWN_$rounds"
        fun roundsLabel(rounds: Int) = if (rounds == 0) "Endless" else "$rounds rounds"
        private const val SAVE_VERSION = 6
        /** In endless games, rent starts rising after this round, so someone does go broke. */
        const val BOOM_START = 10
        const val BOOM_STEP = 0.1f

        const val START = 0
        const val LOT = 1
        const val EVENT = 2
        const val TAX_SPACE = 3
        const val CAFE = 4
        const val JACKPOT = 5
        const val STORM = 6
        const val PARTY_SPACE = 7

        // Phases.
        const val SETUP = 0
        const val ROLL = 1
        const val CHOOSE = 2
        const val MOVING = 3
        const val BUY = 4
        const val UPGRADE = 5
        const val CARD = 6
        const val OFFER = 7
        const val END = 8
        const val OVER = 9
        /** You owe more than you have: pick what to sell, or give up. */
        const val DEBT = 10
        private const val RESUME_END = 0
        private const val RESUME_CARD = 1

        const val BANK = -1
        const val POT = -2

        val KIND = intArrayOf(
            START, LOT, LOT, EVENT, LOT, CAFE, LOT, TAX_SPACE, LOT, LOT,
            JACKPOT, LOT, EVENT, LOT, LOT, STORM, LOT, PARTY_SPACE, LOT, LOT,
        )
        val DISTRICT = intArrayOf(
            -1, 0, 0, -1, 1, -1, 1, -1, 2, 2,
            -1, 3, -1, 3, 4, -1, 4, -1, 5, 5,
        )
        val NAMES = arrayOf(
            "Start", "Puddle Lane", "Frog Pond", "Surprise", "Brine St",
            "Café", "Gherkin Sq", "Parking Fine", "Cog Alley", "Flour Yard",
            "Jackpot", "Arcade Ave", "Surprise", "Disco Court", "Pier Nine",
            "Storm", "Lighthouse", "Block Party", "Sky Tower", "Penthouse",
        )
        val DISTRICT_NAMES = arrayOf("Mudflats", "Pickle Row", "Old Mill", "Neon Strip", "Harbour", "Skyline")
        val DISTRICT_PRICE = intArrayOf(60, 90, 120, 160, 200, 260)
        val LEVEL_MULT = intArrayOf(1, 3, 5, 8)
        /** 0 is the endless game: play until one player is left. */
        val ROUND_CHOICES = intArrayOf(10, 15, 20, 0)

        val PLAYER_NAMES = arrayOf("You", "Penny", "Rex", "Juno")
        /** What each player tries to keep in hand: Penny is careful, Rex buys anything, Juno builds. */
        val BUY_RESERVE = intArrayOf(150, 300, 40, 150)
        val UPGRADE_RESERVE = intArrayOf(300, 450, 300, 200)
        /** How greedy each rival is when you ask to buy one of their lots. */
        val GREED = floatArrayOf(0f, 0.25f, -0.15f, 0f)
        val STYLE = arrayOf("", "careful saver", "buys everything", "loves building")

        fun price(space: Int) = if (KIND[space] == LOT) DISTRICT_PRICE[DISTRICT[space]] else 0
        fun upgradeCost(space: Int) = price(space) / 2
        /** Landing on your own lot offers an upgrade at half the usual cost. */
        fun landingCost(space: Int) = upgradeCost(space) / 2
        fun baseRent(space: Int) = (price(space) * 0.2f / 5f).roundToInt() * 5
        /** The other lot of [space]'s district. */
        fun partner(space: Int): Int {
            val d = DISTRICT[space]
            return (0 until SIZE).first { it != space && DISTRICT[it] == d }
        }
        private fun round10(v: Float) = (v / 10f).roundToInt() * 10

        // Surprise cards.
        const val CARD_VIRAL = 0
        const val CARD_POTHOLE = 1
        const val CARD_TAILWIND = 2
        const val CARD_WALLET = 3
        const val CARD_GARAGE_SALE = 4
        const val CARD_INSPECTOR = 5
        const val CARD_HANDY = 6
        const val CARD_TAXI = 7
        const val CARD_SHIELD = 8
        const val CARD_SCRATCH = 9
        const val CARD_COUNT = 10
    }

    // Players.
    var players = 3; private set
    /** 0 means no limit: the game goes on until one player is left. */
    var maxRounds = 15; private set
    val endless get() = maxRounds == 0
    /** Rents rise each round after this one in endless games: round 10, or the round you kept playing from. */
    var boomFrom = BOOM_START; private set
    /** When true, you can only upgrade lots once you own their whole colour pair. */
    var setsOnly = false
        set(value) { if (phase == SETUP) field = value }
    val cash = IntArray(MAX_PLAYERS)
    val pos = IntArray(MAX_PLAYERS)
    val out = BooleanArray(MAX_PLAYERS)
    /** Waives the next rent this player would pay. */
    val shield = BooleanArray(MAX_PLAYERS)
    /** Steer tokens: each lets you move by one die instead of the total. */
    val steer = IntArray(MAX_PLAYERS)
    private val lastOffer = IntArray(MAX_PLAYERS) { -99 }
    /** How many lots you've bought from each rival. Each one makes them charge you more. */
    val boughtFrom = IntArray(MAX_PLAYERS)

    // Board.
    val owner = IntArray(SIZE) { -1 }
    val level = IntArray(SIZE)

    // Turn.
    var phase = SETUP; private set
    var current = HUMAN; private set
    var round = 1; private set
    var dieA = 0; private set
    var dieB = 0; private set
    var pot = POT_SEED; private set
    /** Spaces left to move, and which way (1 or -1). */
    var stepsLeft = 0; private set
    private var moveDir = 1
    private var hop = 0f
    private var wait = 0f
    /** Moves the AI speed up. */
    var fast = false

    // The Surprise card on show, and what it was worth.
    var card = -1; private set
    var cardValue = 0; private set
    private var pendingMove = 0

    // What you owe when you're short: how much, to whom (a player, BANK or POT), and what
    // happens once it's paid.
    var debtOwed = 0; private set
    var debtTo = BANK; private set
    private var debtResume = RESUME_END

    // A rival's offer for one of your lots.
    var offerLot = -1; private set
    var offerPrice = 0; private set

    /** Whether the player whose turn it is has already built an upgrade before rolling. */
    var builtThisTurn = false; private set
    /** You may buy one lot from a rival per turn. */
    var boughtThisTurn = false; private set
    /** The lot built on this turn, or -1. Not saved. */
    var builtLot = -1; private set

    /** Newest first. Not saved. */
    val log = ArrayDeque<String>()

    /**
     * Money moving, for the screen to animate. [from] and [to] are players, or -1 for the bank
     * or jackpot, which sits on [space]. The screen takes these out as it shows them.
     */
    data class MoneyFx(val from: Int, val to: Int, val amount: Int, val space: Int)
    val fx = ArrayDeque<MoneyFx>()

    private fun moneyFx(from: Int, to: Int, amount: Int, space: Int) {
        if (amount <= 0) return
        fx.addLast(MoneyFx(from, to, amount, space))
        while (fx.size > 40) fx.removeFirst()
    }

    override val isGameOver get() = phase == OVER
    override val hasProgress get() = phase != SETUP
    override var paused = false

    init { reset() }

    override fun reset() {
        phase = SETUP
        paused = false
        current = HUMAN
        round = 1
        pot = POT_SEED
        dieA = 0; dieB = 0
        stepsLeft = 0; moveDir = 1; hop = 0f; wait = 0f
        card = -1; cardValue = 0; pendingMove = 0
        offerLot = -1; offerPrice = 0
        builtThisTurn = false
        boomFrom = BOOM_START
        debtOwed = 0; debtTo = BANK; debtResume = RESUME_END
        fx.clear()
        for (p in 0 until MAX_PLAYERS) {
            cash[p] = START_CASH
            pos[p] = 0
            out[p] = p >= players
            shield[p] = false
            steer[p] = START_STEER
            lastOffer[p] = -99
            boughtFrom[p] = 0
        }
        boughtThisTurn = false
        owner.fill(-1)
        level.fill(0)
        log.clear()
    }

    // ---- Setup ----

    /** Picks 1 to 3 rivals. Only before the game starts. */
    fun setRivals(n: Int) {
        if (phase != SETUP) return
        players = n.coerceIn(1, MAX_PLAYERS - 1) + 1
        for (p in 0 until MAX_PLAYERS) out[p] = p >= players
    }

    fun setRounds(n: Int) {
        if (phase == SETUP) maxRounds = if (n <= 0) 0 else n.coerceIn(3, 50)
    }

    fun start() {
        if (phase != SETUP) return
        reset()
        note("${roundText()}. Your turn first.")
        phase = ROLL
    }

    // ---- Facts ----

    val isHumanTurn get() = current == HUMAN && phase != SETUP && phase != OVER

    fun roundText() = if (endless) "Round $round" else "Round $round of $maxRounds"

    /** How much endless games have pushed rents up by now. */
    fun boom(): Float = if (endless && round > boomFrom) 1f + BOOM_STEP * (round - boomFrom) else 1f

    fun rent(space: Int): Int {
        val o = owner[space]
        if (o < 0) return 0
        return rentAt(space, level[space], o)
    }

    /** Rent this lot would charge if [player] owned it at [lvl]. */
    fun rentAt(space: Int, lvl: Int, player: Int): Int {
        val set = if (owner[partner(space)] == player) 2 else 1
        val r = baseRent(space) * LEVEL_MULT[lvl] * set
        return if (boom() == 1f) r else ((r * boom()) / 5f).roundToInt() * 5
    }

    /** Whether [player] may put another upgrade on [space] (ignoring cash). */
    fun upgradable(player: Int, space: Int) =
        owner[space] == player && level[space] < MAX_LEVEL && (!setsOnly || ownsDistrict(player, space))

    fun ownsDistrict(player: Int, space: Int) = owner[space] == player && owner[partner(space)] == player
    fun wouldComplete(player: Int, space: Int) = owner[partner(space)] == player
    fun lotValue(space: Int) = price(space) + level[space] * upgradeCost(space)
    fun lotsOf(player: Int) = (0 until SIZE).filter { owner[it] == player }
    fun netWorth(player: Int) = if (out[player] && player < players) 0 else cash[player] + lotsOf(player).sumOf { lotValue(it) }
    fun upgradesOf(player: Int) = lotsOf(player).sumOf { level[it] }
    fun alive() = (0 until players).filter { !out[it] }

    /** Players in finishing order, best first. */
    fun standings(): List<Int> = (0 until players).sortedWith(
        compareByDescending<Int> { if (out[it]) -1 else netWorth(it) }.thenBy { it }
    )

    val humanWon get() = phase == OVER && !out[HUMAN] && standings().first() == HUMAN

    /** The distances you can pick from after a roll: the total, plus each die if you have a steer token. */
    fun moveOptions(): List<Int> = when {
        dieA == 0 -> emptyList()
        steer[current] > 0 -> listOf(dieA, dieB, dieA + dieB).distinct().sorted()
        else -> listOf(dieA + dieB)
    }

    /** Whether moving [steps] would use up a steer token. */
    fun usesSteer(steps: Int) = steps != dieA + dieB

    fun destination(player: Int, steps: Int) = (pos[player] + steps).mod(SIZE)

    // ---- Player actions ----

    fun roll() {
        if (phase != ROLL) return
        dieA = random.nextInt(1, 7)
        dieB = random.nextInt(1, 7)
        note("${name(current)} rolled $dieA and $dieB.")
        phase = CHOOSE
        wait = AI_THINK
    }

    fun choose(steps: Int) {
        if (phase != CHOOSE || steps !in moveOptions()) return
        if (usesSteer(steps)) {
            steer[current]--
            note("${name(current)} steered: moving $steps instead of ${dieA + dieB}.")
        }
        startMove(steps)
    }

    /** Buys the lot you're on. */
    fun buy() {
        if (phase != BUY) return
        val s = pos[current]
        if (owner[s] < 0 && cash[current] >= price(s)) {
            cash[current] -= price(s)
            moneyFx(current, -1, price(s), s)
            owner[s] = current
            note(
                "${name(current)} bought ${NAMES[s]} for \$${price(s)}." +
                    if (ownsDistrict(current, s)) " That's all of ${DISTRICT_NAMES[DISTRICT[s]]}: rent doubled!" else ""
            )
        }
        endTurn()
    }

    fun upgrade() {
        if (phase != UPGRADE) return
        val s = pos[current]
        if (upgradable(current, s) && cash[current] >= landingCost(s)) {
            cash[current] -= landingCost(s)
            moneyFx(current, -1, landingCost(s), s)
            level[s]++
            note("${name(current)} upgraded ${NAMES[s]} to ★${level[s]} at half price. Rent is now \$${rent(s)}.")
        }
        endTurn()
    }

    /** Whether [space] can get an upgrade before rolling this turn. */
    fun canBuild(space: Int): Boolean {
        val p = current
        return phase == ROLL && !builtThisTurn && upgradable(p, space) && cash[p] >= upgradeCost(space)
    }

    /** Your lots that could take an upgrade, if you've still got this turn's build. */
    fun buildable(): List<Int> = (0 until SIZE).filter { canBuild(it) }

    /** Builds one upgrade on [space] before rolling. One per turn. */
    fun build(space: Int) {
        if (!canBuild(space)) return
        val p = current
        cash[p] -= upgradeCost(space)
        moneyFx(p, -1, upgradeCost(space), space)
        level[space]++
        builtThisTurn = true
        builtLot = space
        wait = AI_THINK
        note("${name(p)} built ${NAMES[space]} up to ★${level[space]}. Rent is now \$${rent(space)}.")
    }

    /** Passes on buying or upgrading. */
    fun pass() {
        if (phase == BUY || phase == UPGRADE) endTurn()
    }

    fun dismissCard() {
        if (phase != CARD) return
        card = -1
        if (pendingMove != 0) {
            val m = pendingMove
            pendingMove = 0
            startMove(m)
        } else endTurn()
    }

    fun acceptOffer() {
        if (phase != OFFER) return
        val buyer = current
        if (owner[offerLot] == HUMAN && cash[buyer] >= offerPrice) {
            cash[buyer] -= offerPrice
            cash[HUMAN] += offerPrice
            moneyFx(buyer, HUMAN, offerPrice, offerLot)
            owner[offerLot] = buyer
            note("You sold ${NAMES[offerLot]} to ${name(buyer)} for \$$offerPrice.")
        }
        closeOffer()
    }

    fun declineOffer() {
        if (phase != OFFER) return
        note("You turned down ${name(current)}'s offer for ${NAMES[offerLot]}.")
        closeOffer()
    }

    private fun closeOffer() {
        offerLot = -1
        offerPrice = 0
        phase = ROLL
        wait = AI_THINK
    }

    /** A rival this short of cash will sell almost anything, at a fair price. */
    private fun desperate(p: Int) = cash[p] < 120

    /** Why the owner of [space] won't sell it to you, or null if they will. */
    fun refusal(space: Int): String? {
        val o = owner[space]
        if (o <= HUMAN || KIND[space] != LOT) return null
        if (desperate(o)) return null
        return when {
            lotsOf(o).size <= 1 -> "${name(o)} won't sell their last lot."
            ownsDistrict(o, space) -> "${name(o)} won't break up their ${DISTRICT_NAMES[DISTRICT[space]]} pair."
            else -> null
        }
    }

    /**
     * What the owner of a rival's lot wants for it, or null if they won't sell. The price starts
     * at the lot's cost plus a couple of rounds of rent, then climbs: if it would finish your pair,
     * if they're down to their last two lots, each time you've bought from them before, and the
     * further ahead of the rivals you are. A rival who's nearly broke sells at a fair price.
     */
    fun quote(space: Int): Int? {
        val o = owner[space]
        if (o <= HUMAN || KIND[space] != LOT || refusal(space) != null) return null
        val value = lotValue(space) + rent(space) * 2
        if (desperate(o)) return round10(value * 1.2f)
        var f = 1.6f + GREED[o]
        if (wouldComplete(HUMAN, space)) f += 0.7f
        if (lotsOf(o).size == 2) f += 0.8f
        f *= 1f + 0.35f * boughtFrom[o]
        val rivals = alive().filter { it != HUMAN }
        val avg = rivals.map { netWorth(it) }.average().toFloat().coerceAtLeast(1f)
        val lead = netWorth(HUMAN) / avg
        if (lead > 1f) f *= 1f + (lead - 1f) * 0.8f
        return round10(value * f)
    }

    /** Whether you can buy [space] from its owner right now. */
    fun canBuyOut(space: Int): Boolean {
        val q = quote(space) ?: return false
        return current == HUMAN && phase == ROLL && !boughtThisTurn && cash[HUMAN] >= q
    }

    fun buyOut(space: Int) {
        if (!canBuyOut(space)) return
        val q = quote(space)!!
        val o = owner[space]
        cash[HUMAN] -= q
        cash[o] += q
        moneyFx(HUMAN, o, q, space)
        owner[space] = HUMAN
        boughtFrom[o]++
        boughtThisTurn = true
        note(
            "You bought ${NAMES[space]} from ${name(o)} for \$$q." +
                if (ownsDistrict(HUMAN, space)) " ${DISTRICT_NAMES[DISTRICT[space]]} is all yours!" else ""
        )
    }

    // ---- Game loop ----

    fun update(dt: Float) {
        if (paused || phase == SETUP || phase == OVER) return
        val t = dt * if (fast) 2.5f else 1f
        if (phase == MOVING) {
            hop += t
            while (hop >= HOP_TIME && phase == MOVING) {
                hop -= HOP_TIME
                step()
            }
            return
        }
        if (phase == OFFER || phase == DEBT) return // Waits for you.
        if (current != HUMAN || phase == END) {
            wait -= t
            if (wait <= 0f) aiStep()
        }
    }

    /** Runs the whole of the current AI decision straight away. For tests and bots. */
    fun aiStep() {
        val p = current
        when (phase) {
            ROLL -> {
                if (p != HUMAN && makeOffer(p)) return
                if (!builtThisTurn) {
                    val lot = buildable().filter { wantsToBuild(p, it) }
                        .maxByOrNull { (rentAt(it, level[it] + 1, p) - rent(it)).toFloat() / upgradeCost(it) }
                    if (lot != null) { build(lot); return }
                }
                roll()
            }
            CHOOSE -> choose(bestMove(p))
            BUY -> if (wantsToBuy(p, pos[p])) buy() else {
                note("${name(p)} passed on ${NAMES[pos[p]]}.")
                endTurn()
            }
            UPGRADE -> if (wantsToUpgrade(p, pos[p])) upgrade() else endTurn()
            CARD -> dismissCard()
            DEBT -> autoSettle()
            END -> nextTurn()
        }
    }

    private fun startMove(steps: Int) {
        stepsLeft = kotlin.math.abs(steps)
        moveDir = if (steps < 0) -1 else 1
        hop = 0f
        phase = MOVING
    }

    private fun step() {
        val p = current
        pos[p] = (pos[p] + moveDir).mod(SIZE)
        stepsLeft--
        if (pos[p] == 0 && moveDir > 0) {
            cash[p] += PAYDAY
            moneyFx(-1, p, PAYDAY, 0)
            note("${name(p)} passed Start: +\$$PAYDAY payday.")
        }
        if (stepsLeft <= 0) land()
    }

    private fun land() {
        val p = current
        val s = pos[p]
        wait = AI_THINK
        when (KIND[s]) {
            LOT -> {
                val o = owner[s]
                when {
                    o < 0 && cash[p] >= price(s) -> phase = BUY
                    o < 0 -> {
                        note("${name(p)} can't afford ${NAMES[s]} (\$${price(s)}).")
                        endTurn()
                    }
                    o == p && upgradable(p, s) && cash[p] >= landingCost(s) -> phase = UPGRADE
                    o == p -> endTurn()
                    else -> {
                        val r = rent(s)
                        if (shield[p]) {
                            shield[p] = false
                            note("${name(p)}'s rent shield blocked \$$r rent to ${name(o)}.")
                        } else {
                            note("${name(p)} pays ${name(o)} \$$r rent for ${NAMES[s]}.")
                            if (pay(p, o, r)) return
                        }
                        endTurn()
                    }
                }
            }
            EVENT -> drawCard()
            TAX_SPACE -> {
                note("${name(p)} got a parking fine: \$$TAX into the jackpot.")
                if (pay(p, POT, TAX)) return
                endTurn()
            }
            JACKPOT -> {
                note("${name(p)} won the jackpot: \$$pot!")
                cash[p] += pot
                moneyFx(-1, p, pot, s)
                pot = POT_SEED
                endTurn()
            }
            STORM -> {
                val bill = STORM_PER_LEVEL * upgradesOf(p)
                if (bill > 0) {
                    note("Storm damage! ${name(p)} pays \$$bill in repairs.")
                    if (pay(p, POT, bill)) return
                } else note("A storm rolls past ${name(p)}. Nothing to repair.")
                endTurn()
            }
            PARTY_SPACE -> {
                note("${name(p)} threw a block party: \$$PARTY from everyone.")
                // You pay last, so if you're short the others have already paid up.
                for (o in alive()) if (o != p && o != HUMAN) pay(o, p, PARTY)
                if (p != HUMAN && !out[HUMAN] && pay(HUMAN, p, PARTY)) return
                endTurn()
            }
            else -> {
                // Start and the Café hand out steer tokens.
                if (steer[p] < MAX_STEER) {
                    steer[p]++
                    note("${name(p)} ${if (s == 0) "landed on Start" else "stopped for a coffee"} and got a steer token.")
                } else if (s != 0) note("${name(p)} stopped for a coffee.")
                endTurn()
            }
        }
    }

    private fun drawCard() {
        val p = current
        card = random.nextInt(CARD_COUNT)
        cardValue = 0
        pendingMove = 0
        when (card) {
            CARD_VIRAL -> { cardValue = 100; cash[p] += 100; moneyFx(-1, p, 100, pos[p]) }
            CARD_POTHOLE -> { cardValue = 50; pay(p, POT, 50, RESUME_CARD) }
            CARD_TAILWIND -> pendingMove = 3
            CARD_WALLET -> pendingMove = -2
            CARD_GARAGE_SALE -> {
                cardValue = 20
                for (o in alive()) if (o != p && o != HUMAN) pay(o, p, 20)
                if (p != HUMAN && !out[HUMAN]) pay(HUMAN, p, 20, RESUME_CARD)
            }
            CARD_INSPECTOR -> { cardValue = 20 * upgradesOf(p); pay(p, POT, cardValue, RESUME_CARD) }
            CARD_HANDY -> {
                val lot = lotsOf(p).filter { upgradable(p, it) }.minByOrNull { price(it) }
                if (lot != null) { level[lot]++; cardValue = lot } else { cardValue = -1; cash[p] += 50; moneyFx(-1, p, 50, pos[p]) }
            }
            CARD_TAXI -> pendingMove = SIZE - pos[p]
            CARD_SHIELD -> shield[p] = true
            CARD_SCRATCH -> { cardValue = 10 * random.nextInt(1, 21); cash[p] += cardValue; moneyFx(-1, p, cardValue, pos[p]) }
        }
        note("${name(p)} drew a Surprise: ${cardTitle()}.")
        if (phase == OVER || phase == DEBT) return
        phase = CARD
        wait = AI_THINK * 1.6f
    }

    fun cardTitle(): String = when (card) {
        CARD_VIRAL -> "Food truck goes viral"
        CARD_POTHOLE -> "Pothole repairs"
        CARD_TAILWIND -> "Tailwind"
        CARD_WALLET -> "Forgot your wallet"
        CARD_GARAGE_SALE -> "Garage sale"
        CARD_INSPECTOR -> "Inspector visit"
        CARD_HANDY -> "Handy neighbour"
        CARD_TAXI -> "Taxi!"
        CARD_SHIELD -> "Rent shield"
        CARD_SCRATCH -> "Scratch card"
        else -> ""
    }

    fun cardText(): String = when (card) {
        CARD_VIRAL -> "Everyone wants a taco. Collect \$100."
        CARD_POTHOLE -> "Pay \$50 into the jackpot."
        CARD_TAILWIND -> "Whoosh. Move forward 3 spaces."
        CARD_WALLET -> "Head back 2 spaces to fetch it."
        CARD_GARAGE_SALE -> "Every other player buys some junk: collect \$20 from each."
        CARD_INSPECTOR -> if (cardValue > 0) "Pay \$20 per upgrade you own: \$$cardValue." else "Nothing to inspect. You pay nothing."
        CARD_HANDY -> if (cardValue >= 0) "Free upgrade on ${NAMES[cardValue]}." else "Nothing to fix up, so they leave you \$50."
        CARD_TAXI -> "Ride straight to Start and collect your payday."
        CARD_SHIELD -> "The next rent you'd pay is waived."
        CARD_SCRATCH -> "You scratch... and win \$$cardValue!"
        else -> ""
    }

    private fun endTurn() {
        if (phase == OVER) return
        phase = END
        wait = END_PAUSE
    }

    private fun nextTurn() {
        dieA = 0; dieB = 0
        if (out[HUMAN] || (1 until players).all { out[it] }) { finish(); return }
        do {
            current = (current + 1) % players
            if (current == HUMAN) round++
        } while (out[current])
        if (!endless && round > maxRounds) {
            round = maxRounds
            finish()
            return
        }
        if (current == HUMAN) note(
            "${roundText()}. Your turn." + if (endless && round > boomFrom) " Boom! Rents are up to ${(boom() * 100).roundToInt()}%." else ""
        )
        builtThisTurn = false
        builtLot = -1
        boughtThisTurn = false
        phase = ROLL
        wait = AI_THINK
    }

    /** Whether a finished game of set length can carry on as an endless one. */
    val canKeepPlaying get() = phase == OVER && !endless && !out[HUMAN] && alive().size > 1

    /**
     * Carries a finished game on as an endless one, from the next round, with your turn first.
     * Rents start rising from here rather than jumping to where an endless game would be by now.
     */
    fun keepPlaying() {
        if (!canKeepPlaying) return
        maxRounds = 0
        boomFrom = round
        round++
        current = HUMAN
        dieA = 0; dieB = 0
        builtThisTurn = false
        builtLot = -1
        boughtThisTurn = false
        phase = ROLL
        note("Endless from here: last player standing wins. Rents rise 10% a round from now on.")
        note("${roundText()}. Your turn.")
    }

    private fun finish() {
        phase = OVER
        val first = standings().first()
        note(
            when {
                out[HUMAN] -> "You went broke. ${name(first)} wins."
                first == HUMAN -> "You win with \$${netWorth(HUMAN)}!"
                else -> "${name(first)} wins with \$${netWorth(first)}."
            }
        )
    }

    // ---- Money ----

    /**
     * Moves [amount] from [from] to [to]. AIs sell what they must straight away. If you're short
     * but have something to sell, the game stops in [DEBT] for you to choose, and this returns
     * true; once paid, play carries on as [resume] says.
     */
    private fun pay(from: Int, to: Int, amount: Int, resume: Int = RESUME_END): Boolean {
        if (amount <= 0) return false
        if (from == HUMAN && cash[HUMAN] < amount && lotsOf(HUMAN).isNotEmpty()) {
            debtOwed = amount
            debtTo = to
            debtResume = resume
            phase = DEBT
            note("You owe \$$amount to ${payeeName(to)} but only have \$${cash[HUMAN]}. Choose what to sell.")
            return true
        }
        transfer(from, to, amount)
        return false
    }

    private fun transfer(from: Int, to: Int, amount: Int) {
        raise(from, amount)
        val paid = min(cash[from], amount)
        cash[from] -= paid
        when {
            to >= 0 -> cash[to] += paid
            to == POT -> pot += paid
        }
        moneyFx(from, if (to >= 0) to else -1, paid, if (to == POT) 10 else pos[from])
        if (paid < amount) goBroke(from)
    }

    fun payeeName(to: Int) = when {
        to >= 0 -> name(to)
        to == POT -> "the jackpot"
        else -> "the bank"
    }

    // ---- Paying a debt (you) ----

    /** What the bank gives for selling one upgrade on [space]. */
    fun upgradeRefund(space: Int) = upgradeCost(space) / 2
    /** What the bank gives for [space] with everything on it. */
    fun lotRefund(space: Int) = lotValue(space) / 2

    /** Everything you could raise by selling to the bank. */
    fun bankValue(player: Int) = lotsOf(player).sumOf { lotRefund(it) }

    /**
     * The rival who'd pay the most for your [space], and what they'd pay, or null. Rivals pay
     * close to full value, and more for a lot that finishes one of their pairs.
     */
    fun rivalBid(space: Int): Pair<Int, Int>? {
        if (owner[space] != HUMAN) return null
        return (1 until players).filter { !out[it] }.mapNotNull { r ->
            val f = (if (wouldComplete(r, space)) 1.4f else 0.8f) - GREED[r] * 0.5f
            val bid = round10(lotValue(space) * f)
            if (bid > lotRefund(space) && cash[r] - bid >= BUY_RESERVE[r] / 2) r to bid else null
        }.maxByOrNull { it.second }
    }

    fun sellUpgrade(space: Int) {
        if (phase != DEBT || owner[space] != HUMAN || level[space] == 0) return
        level[space]--
        cash[HUMAN] += upgradeRefund(space)
        moneyFx(-1, HUMAN, upgradeRefund(space), space)
        note("You sold a ★ on ${NAMES[space]} for \$${upgradeRefund(space)}.")
        settleIfPossible()
    }

    fun sellToBank(space: Int) {
        if (phase != DEBT || owner[space] != HUMAN) return
        val v = lotRefund(space)
        owner[space] = -1
        level[space] = 0
        cash[HUMAN] += v
        moneyFx(-1, HUMAN, v, space)
        note("You sold ${NAMES[space]} to the bank for \$$v.")
        settleIfPossible()
    }

    fun sellToRival(space: Int) {
        if (phase != DEBT) return
        val (r, bid) = rivalBid(space) ?: return
        cash[r] -= bid
        cash[HUMAN] += bid
        owner[space] = r
        moneyFx(r, HUMAN, bid, space)
        note("You sold ${NAMES[space]} to ${name(r)} for \$$bid.")
        settleIfPossible()
    }

    /** Pays what you have and drops out. */
    fun giveUp() {
        if (phase != DEBT) return
        val paid = min(cash[HUMAN], debtOwed)
        debtOwed = 0
        cash[HUMAN] -= paid
        when {
            debtTo >= 0 -> cash[debtTo] += paid
            debtTo == POT -> pot += paid
        }
        moneyFx(HUMAN, if (debtTo >= 0) debtTo else -1, paid, if (debtTo == POT) 10 else pos[HUMAN])
        goBroke(HUMAN)
    }

    /** Sells your cheapest things for you, the old way. For tests and bots. */
    fun autoSettle() {
        if (phase != DEBT) return
        val owed = debtOwed
        debtOwed = 0
        transfer(HUMAN, debtTo, owed)
        resumeAfterDebt()
    }

    private fun settleIfPossible() {
        if (cash[HUMAN] < debtOwed) return
        val owed = debtOwed
        debtOwed = 0
        note("You paid \$$owed to ${payeeName(debtTo)}.")
        transfer(HUMAN, debtTo, owed)
        resumeAfterDebt()
    }

    private fun resumeAfterDebt() {
        if (phase == OVER) return
        if (debtResume == RESUME_CARD) {
            phase = CARD
            wait = AI_THINK * 1.6f
        } else endTurn()
    }

    /** Sells upgrades, then lots, back to the bank at half price until [p] has [amount]. */
    private fun raise(p: Int, amount: Int) {
        while (cash[p] < amount) {
            val lots = lotsOf(p)
            if (lots.isEmpty()) return
            val up = lots.filter { level[it] > 0 }.minByOrNull { upgradeCost(it) }
            if (up != null) {
                level[up]--
                cash[p] += upgradeCost(up) / 2
                moneyFx(-1, p, upgradeCost(up) / 2, up)
                note("${name(p)} sold an upgrade on ${NAMES[up]} for \$${upgradeCost(up) / 2}.")
            } else {
                val lot = lots.minBy { price(it) }
                owner[lot] = -1
                cash[p] += price(lot) / 2
                moneyFx(-1, p, price(lot) / 2, lot)
                note("${name(p)} sold ${NAMES[lot]} to the bank for \$${price(lot) / 2}.")
            }
        }
    }

    private fun goBroke(p: Int) {
        out[p] = true
        cash[p] = 0
        for (s in 0 until SIZE) if (owner[s] == p) { owner[s] = -1; level[s] = 0 }
        note("${name(p)} is broke and out of the game!")
        if (p == HUMAN || alive().size <= 1) finish()
    }

    // ---- AI ----

    /** How good landing [steps] ahead would be for [p]. */
    fun moveScore(p: Int, steps: Int): Float {
        val s = destination(p, steps)
        var score = if (pos[p] + steps >= SIZE) PAYDAY.toFloat() else 0f
        score += when (KIND[s]) {
            LOT -> {
                val o = owner[s]
                when {
                    o < 0 && cash[p] >= price(s) ->
                        price(s) * 0.25f + (if (wouldComplete(p, s)) 120f else 0f) +
                            (if (owner[partner(s)] >= 0 && owner[partner(s)] != p) 30f else 0f)
                    o < 0 -> 0f
                    o == p -> if (upgradable(p, s) && cash[p] >= landingCost(s)) 30f + landingCost(s) else 0f
                    shield[p] -> 0f
                    else -> -rent(s).toFloat() * 1.2f
                }
            }
            JACKPOT -> pot.toFloat()
            TAX_SPACE -> -TAX.toFloat()
            STORM -> -(STORM_PER_LEVEL * upgradesOf(p)).toFloat()
            PARTY_SPACE -> PARTY * (alive().size - 1f)
            EVENT -> 15f
            else -> 0f
        }
        return score
    }

    fun bestMove(p: Int): Int {
        val opts = moveOptions()
        // Rex gambles a little; the others pick the best-looking space.
        val noise = if (p == 2) 40f else 8f
        val total = dieA + dieB
        val best = opts.maxBy { moveScore(p, it) + random.nextFloat() * noise }
        // Tokens are scarce: only steer when it's clearly worth it.
        return if (best != total && moveScore(p, best) - moveScore(p, total) < STEER_WORTH) total else best
    }

    fun wantsToBuy(p: Int, s: Int): Boolean {
        if (owner[s] >= 0 || cash[p] < price(s)) return false
        val reserve = if (wouldComplete(p, s)) BUY_RESERVE[p] / 3 else BUY_RESERVE[p]
        return cash[p] - price(s) >= reserve
    }

    /** Upgrading on landing, at half price. */
    fun wantsToUpgrade(p: Int, s: Int): Boolean =
        upgradable(p, s) && cash[p] - landingCost(s) >= UPGRADE_RESERVE[p] / 2

    /** Building at full price before rolling. */
    fun wantsToBuild(p: Int, s: Int): Boolean =
        upgradable(p, s) && cash[p] - upgradeCost(s) >= UPGRADE_RESERVE[p]

    /** Lets AI [p] offer to buy a lot of yours that would finish one of its districts. */
    private fun makeOffer(p: Int): Boolean {
        if (round - lastOffer[p] < OFFER_GAP) return false
        // Mostly lots that finish one of their pairs; a rival with cash and next to no lots
        // will also try to buy its way back in.
        val completing = lotsOf(HUMAN).filter { wouldComplete(p, it) }.maxByOrNull { price(it) }
        val wanted = completing
            ?: (if (lotsOf(p).size <= 1 && cash[p] > 500) lotsOf(HUMAN).filter { level[it] == 0 }.maxByOrNull { price(it) } else null)
            ?: return false
        val price = round10(lotValue(wanted) * ((if (completing != null) 1.7f else 1.5f) - GREED[p]))
        if (cash[p] - price < BUY_RESERVE[p] / 2) return false
        lastOffer[p] = round
        offerLot = wanted
        offerPrice = price
        phase = OFFER
        note("${name(p)} wants to buy ${NAMES[wanted]} from you for \$$price.")
        return true
    }

    fun name(p: Int) = PLAYER_NAMES[p]

    private fun note(text: String) {
        log.addFirst(text)
        while (log.size > 30) log.removeLast()
    }

    // ---- Saving ----

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        out.int(players); out.int(maxRounds); out.int(phase); out.int(current); out.int(round)
        out.int(dieA); out.int(dieB); out.int(pot); out.int(stepsLeft); out.int(moveDir)
        out.float(hop); out.float(wait); out.bool(fast); out.bool(builtThisTurn); out.bool(setsOnly)
        out.int(card); out.int(cardValue); out.int(pendingMove); out.int(offerLot); out.int(offerPrice)
        out.int(debtOwed); out.int(debtTo); out.int(debtResume); out.bool(boughtThisTurn); out.int(boomFrom)
        for (p in 0 until MAX_PLAYERS) out.int(boughtFrom[p])
        for (p in 0 until MAX_PLAYERS) {
            out.int(cash[p]); out.int(pos[p]); out.bool(this.out[p]); out.bool(shield[p]); out.int(lastOffer[p]); out.int(steer[p])
        }
        for (s in 0 until SIZE) { out.int(owner[s]); out.int(level[s]) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION) { "Old save" }
        players = input.int().coerceIn(2, MAX_PLAYERS); maxRounds = input.int()
        phase = input.int(); current = input.int(); round = input.int()
        dieA = input.int(); dieB = input.int(); pot = input.int(); stepsLeft = input.int(); moveDir = input.int()
        hop = input.float(); wait = input.float(); fast = input.bool(); builtThisTurn = input.bool()
        val sets = input.bool()
        card = input.int(); cardValue = input.int(); pendingMove = input.int(); offerLot = input.int(); offerPrice = input.int()
        debtOwed = input.int(); debtTo = input.int(); debtResume = input.int(); boughtThisTurn = input.bool(); boomFrom = input.int()
        for (p in 0 until MAX_PLAYERS) boughtFrom[p] = input.int()
        for (p in 0 until MAX_PLAYERS) {
            cash[p] = input.int(); pos[p] = input.int(); out[p] = input.bool(); shield[p] = input.bool(); lastOffer[p] = input.int(); steer[p] = input.int()
        }
        for (s in 0 until SIZE) { owner[s] = input.int(); level[s] = input.int() }
        log.clear()
        fx.clear()
        // setsOnly can only be changed during setup, so set it while that's still true.
        val loadedPhase = phase
        phase = SETUP
        setsOnly = sets
        phase = loadedPhase
        note(if (phase == SETUP) "Pick your rivals and game length." else "Welcome back. ${roundText()}.")
    }
}
