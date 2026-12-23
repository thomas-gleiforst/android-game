package com.thomasgleiforst.androidgame.towers

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The kinds of tower. Each has three levels, then a choice of two specialisations. Two
 * specialised towers of the same type and star rank can then be merged into a starred one.
 * New types go at the end: saves store the ordinal.
 */
enum class TowerType(
    val title: String,
    val blurb: String,
    val cost: Int,
    val range: Float,
    val damage: Float,
    val interval: Float,
    val specA: String,
    val specABlurb: String,
    val specB: String,
    val specBBlurb: String,
) {
    DART(
        "Dart", "Cheap and quick. Weak against armour.", 30, 2.3f, 1f, 0.5f,
        "Triple Shot", "Fires at three enemies at once",
        "Sharpshooter", "Huge range, big hits, pierces armour",
    ),
    CANNON(
        "Cannon", "Slow shells that splash a crowd.", 65, 2.1f, 2.5f, 1.5f,
        "Shockwave", "Bigger blasts that stun, and stagger bosses",
        "Siege Gun", "Triple damage, cracks armour",
    ),
    FROST(
        "Frost", "Pulses cold that slows everything nearby.", 45, 1.7f, 0.4f, 1.3f,
        "Deep Freeze", "Freezes enemies solid. Bosses slow to a crawl",
        "Brittle Ice", "Chilled enemies take +60% damage",
    ),
    ZAP(
        "Zap", "Lightning that chains between enemies and ignores armour.", 75, 2.0f, 2f, 1.1f,
        "Storm", "Chains through 8 enemies",
        "Overload", "One massive bolt",
    ),
    MINT(
        "Mint", "Makes ${TowersState.MINT_COINS} coins each wave. Tap them to collect!", 50, 0f, 0f, 9f,
        "Bank", "10% interest on your gold each wave",
        "Magnet", "Coins collect themselves, +50% value",
    ),
    BEAM(
        "Beam", "Heats up on one target, then must cool down. Melts big enemies.", 120, 2.2f, 1.2f, 0f,
        "Melter", "Also burns 2% of the target's max health per second",
        "Prism", "Splits into three beams that heat up faster",
    ),
    ;

    companion object {
        /** Order of the build bar. */
        val shop = listOf(DART, CANNON, FROST, ZAP, BEAM, MINT)
    }
}

/** Enemy kinds, introduced over the first waves. */
enum class EnemyKind(
    val title: String,
    val hint: String,
    val hp: Float,
    val speed: Float,
    val reward: Int,
    val armor: Float,
    val livesCost: Int,
    /** Wave-budget cost, used to build later waves. */
    val budget: Float,
    val size: Float,
    /** Longer explanation shown on a card the first time this kind appears. Empty for the basic kinds. */
    val tip: String = "",
) {
    GRUNT("Grunts", "Plain walkers", 4f, 1.1f, 3, 0f, 1, 1f, 0.22f),
    RUNNER("Runners", "Fast but fragile", 2.5f, 2.1f, 3, 0f, 1, 1.1f, 0.18f),
    SWARM("Swarms", "Tiny crowds. Splash them!", 1.2f, 1.5f, 1, 0f, 1, 0.35f, 0.13f),
    TANK("Tanks", "Armour blocks weak hits. Use cannons or zaps", 11f, 0.7f, 8, 1.5f, 3, 3.5f, 0.3f),
    SPLITTER("Splitters", "Burst into two runners when popped", 7f, 1.0f, 5, 0f, 1, 3f, 0.26f),
    HEALER("Healers", "Heal nearby enemies. Freeze or pop them first", 6f, 1.0f, 6, 0f, 1, 3f, 0.24f),
    BOSS("Boss", "Huge and armoured. Melter beams, Brittle Ice and Deep Freeze help", BOSS_HP, 0.45f, 60, 2.5f, BOSS_LIVES, 40f, 0.42f),
    // Troops that break the usual strategies. Each gets an explanation card when it first appears.
    BLAZER(
        "Blazers", "On fire: frost can't slow or freeze them", 4.5f, 1.4f, 4, 0f, 1, 1.5f, 0.21f,
        "Blazers are on fire. Frost towers still hurt them, but can't slow, freeze or chill them. " +
            "Shockwave blasts still stun them, and darts, zaps and beams work as usual.",
    ),
    SHIELD(
        "Riot Shields", "Block every shot from towers in front of them", 7f, 0.95f, 6, 0f, 1, 2.5f, 0.25f,
        "Riot Shields hold a shield up the way they're walking. Shots from towers ahead of them are blocked. " +
            "Hit them from the side or from behind, or use cannon blasts and frost pulses, which go round the shield.",
    ),
    BRUTE(
        "Brutes", "Shrug off hits unless 3 towers hit them at once", 18f, 0.75f, 10, 0f, 2, 5f, 0.3f,
        "Brutes shrug off most of the damage from a lone tower. They only take full damage while 3 or more different towers " +
            "are hitting them within a second. Spread several towers along their path, not one giant one.",
    ),
}

/** Boss tuning, kept together so the gap between boss and normal waves is easy to adjust. */
const val BOSS_HP = 105f
const val BOSS_LIVES = 5
/** How fast bosses walk while chilled by any frost tower, and by Deep Freeze (they can't be frozen solid). */
const val BOSS_CHILL = 0.65f
const val BOSS_DEEP_CHILL = 0.4f
/** Shockwave shells slow a boss this much for a moment instead of stunning it. */
const val BOSS_STAGGER = 0.5f
const val BOSS_STAGGER_TIME = 0.6f
/** Brutes take full damage only while this many different towers hit them within [BRUTE_WINDOW] seconds. */
const val BRUTE_TEAM = 3
const val BRUTE_WINDOW = 1f
/** Share of damage a Brute takes from fewer towers than that. */
const val BRUTE_SOLO = 0.2f

enum class Targeting(val label: String) { FIRST("First"), LAST("Last"), STRONG("Strong"), CLOSE("Close") }

/**
 * Tower defense. Positions are in grid cells (a cell centre is col + 0.5, row + 0.5).
 * Enemies walk a fixed path. The player builds and upgrades towers, collects coins from
 * mints, and can send the next wave early for bonus gold.
 */
class TowersState(private val random: Random = Random.Default) : SavableGame {

    data class Cell(val col: Int, val row: Int)

    class Enemy(val kind: EnemyKind, val maxHp: Float, val reward: Int) {
        var hp = maxHp
        var distance = 0f
        var x = 0f
        var y = 0f
        /** Direction of travel, for drawing. */
        var dirX = 0f
        var dirY = 1f
        var slowTime = 0f
        var slowFactor = 1f
        var freezeTime = 0f
        var brittleTime = 0f
        var hitFlash = 0f
        var healTimer = 1f
        /** Set when healed, so several healers in a group don't stack their healing. */
        var healedCooldown = 0f
        /** Brutes: when each tower last hit it. Riot Shields: cooldown for the "Blocked" text. Not saved. */
        val recentHitters = HashMap<Tower, Float>()
        var blockedText = 0f
        /** Seconds left stunned by a Shockwave blast. Unlike freezing, this works on Blazers. Not saved. */
        var stunTime = 0f
        /** Blazers ignore slows and freezes. */
        val fireproof get() = kind == EnemyKind.BLAZER
        val speed: Float
            get() = kind.speed * when {
                stunTime > 0f -> 0f
                fireproof -> 1f
                freezeTime > 0f -> 0f
                slowTime > 0f -> slowFactor
                else -> 1f
            }
    }

    class Tower(val cell: Cell, val type: TowerType) {
        /** 1..3, then 4 once specialised. */
        var level = 1
        /** 0 = none, 1 = A, 2 = B. */
        var spec = 0
        var targeting = if (type == TowerType.BEAM) Targeting.STRONG else Targeting.FIRST
        var cooldown = 0f
        var spent = type.cost
        /** Visual: angle of the barrel, and a short recoil flash after firing. */
        var aim = (Math.PI / 2).toFloat()
        var flash = 0f
        var kills = 0
        /** Mints: all the gold this tower has made so far, from coins and (for banks) interest. */
        var earned = 0
        /** Mints: coins still to make this wave. Refilled when a wave starts, so stalling a wave can't print money. */
        var coinsLeft = 0
        /** Merge rank, 0..MAX_STARS. Each star multiplies damage. */
        var stars = 0
        /** Beam towers: current targets and how hot the beam is (0..1). */
        var beamTargets: List<Enemy> = emptyList()
        var heat = 0f
        /** Beam towers: seconds spent at full heat, and seconds left cooling down after overheating. */
        var hotTime = 0f
        var overheat = 0f
        private val starMult get() = STAR_DAMAGE[stars]

        private val tier get() = min(level, 3) - 1
        val range: Float
            get() = when {
                type == TowerType.DART && spec == 2 -> 5f
                type == TowerType.ZAP && spec == 1 -> type.range + 1.0f
                else -> type.range + 0.3f * tier + (if (spec > 0) 0.2f else 0f)
            } + 0.25f * stars
        val damage: Float
            get() {
                val base = type.damage * listOf(1f, 1.6f, 2.4f)[tier]
                return starMult * when {
                    spec == 0 -> base
                    type == TowerType.DART && spec == 2 -> base * 4f
                    type == TowerType.CANNON && spec == 2 -> base * 3f
                    type == TowerType.ZAP && spec == 2 -> base * 5f
                    else -> base * 1.3f
                }
            }
        val interval: Float
            get() {
                val base = type.interval * listOf(1f, 0.85f, 0.72f)[tier]
                return when {
                    type == TowerType.DART && spec == 2 -> 1.0f
                    type == TowerType.MINT -> MINT_COIN_GAP
                    spec > 0 -> base * 0.9f
                    else -> base
                }
            }
        val splash: Float get() = 0.15f * stars + if (type != TowerType.CANNON) 0f else if (spec == 1) 1.5f else if (spec == 2) 0.75f else 0.9f + 0.1f * tier
        val chain: Int get() = if (type != TowerType.ZAP) 0 else stars + if (spec == 1) 8 else if (spec == 2) 1 else 3 + tier
        val ignoresArmor: Boolean
            get() = type == TowerType.ZAP || type == TowerType.BEAM || (type == TowerType.DART && spec == 2) || (type == TowerType.CANNON && spec == 2)
        /**
         * Banks: how many plain banks this one is worth. A merge doubles it and adds a 10% bonus per
         * star, so merging two banks always pays a little more interest than keeping both.
         */
        val bankPower: Float get() = if (type == TowerType.MINT && spec == 1) 2f.pow(stars) * (1f + 0.1f * stars) else 0f
        /** Banks: share of your gold paid as interest after each wave, and the most one wave can pay. */
        val interestRate: Float get() = BANK_RATE * bankPower
        val interestCap: Int get() = (BANK_CAP * bankPower).roundToInt()
        val coinValue: Int get() = (listOf(3, 5, 8)[tier] * (1 + stars)).let { if (spec == 2) (it * 1.5f).roundToInt() else it }
        /** Frost: how long a pulse freezes (Deep Freeze) and how much it slows. */
        val freezeTime: Float get() = 0.7f + 0.15f * stars
        val usesTargeting get() = type == TowerType.DART || type == TowerType.CANNON || type == TowerType.ZAP || type == TowerType.BEAM
        val name get() = when (spec) { 1 -> type.specA; 2 -> type.specB; else -> type.title } + if (stars > 0) " " + "★".repeat(stars) else ""
        val canMerge get() = spec > 0 && stars < MAX_STARS
    }

    /** A dart (homing) or a cannon shell (flies to a fixed spot). */
    class Shot(
        var x: Float, var y: Float,
        val target: Enemy?, var tx: Float, var ty: Float,
        val tower: Tower, val damage: Float,
    ) {
        val startX = x
        val startY = y
        var progress = 0f
    }

    class Coin(val x: Float, val y: Float, val value: Int, val source: Tower? = null) {
        var age = 0f
        var collected = false
    }

    enum class FxType { BLAST, PULSE, BOLT, TRACER, POP, TEXT, LEAK }

    /** A short-lived visual effect; not part of the save. */
    class Fx(val type: FxType, val x: Float, val y: Float, val life: Float) {
        var age = 0f
        var x2 = 0f
        var y2 = 0f
        var radius = 0f
        var text = ""
        var tint = 0
        var points: List<Pair<Float, Float>> = emptyList()
        val t get() = (age / life).coerceIn(0f, 1f)
    }

    private class Pending(val kind: EnemyKind, val delay: Float)

    val columns = 7
    val rows = 11

    /** Path corners in cell-centre coordinates; starts above the grid and exits below. */
    val waypoints = listOf(
        1.5f to -1f, 1.5f to 2.5f, 5.5f to 2.5f, 5.5f to 5.5f,
        1.5f to 5.5f, 1.5f to 8.5f, 5.5f to 8.5f, 5.5f to 12f,
    )
    private val segmentLengths = waypoints.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }
    private val pathLength = segmentLengths.sum()
    val pathCells: Set<Cell> = buildPathCells()

    val enemies = mutableListOf<Enemy>()
    val towers = mutableMapOf<Cell, Tower>()
    val shots = mutableListOf<Shot>()
    val coins = mutableListOf<Coin>()
    val effects = mutableListOf<Fx>()

    var gold = 0
        private set
    var lives = 0
        private set
    /** Waves started so far. */
    var wave = 0
        private set
    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = wave > 0 || towers.isNotEmpty()
    /** Seconds until the next wave starts on its own, or 0 while one is still coming in. */
    var countdown = 0f
        private set
    var message = ""
        private set
    private var messageTime = 0f
    /** Big announcement across the board, e.g. a new enemy type. */
    var banner = ""
        private set
    var bannerTime = 0f
        private set
    var bannerSubtitle = ""
        private set
    /** Screen shake amount, set when enemies get through. */
    var shake = 0f
        private set
    var totalKills = 0
        private set
    /** A new kind of troop to explain. The game waits while it's shown; call [dismissIntro]. */
    var intro: EnemyKind? = null
        private set
    private var clock = 0f

    /** UI selection: the tower type chosen in the build bar, or a tower tapped on the board. */
    var buildType: TowerType? = TowerType.DART
        private set
    /** Non-zero while placing ready-made specialised copies of [buildType] (1 = spec A, 2 = spec B). */
    var buildSpec = 0
        private set
    var selected: Cell? = null
        private set
    /** While set, the next tap on a matching tower merges it into this one. */
    var mergeFrom: Cell? = null
        private set

    private val queue = ArrayDeque<Pending>()
    private var spawnTimer = 0f
    private var waveHpScale = 1f
    private var waveRewardScale = 1f
    private var seen = mutableSetOf<EnemyKind>()

    val selectedTower: Tower? get() = selected?.let { towers[it] }
    /** True while the current wave is still spawning. */
    val waveIncoming get() = queue.isNotEmpty()
    val canSendWave get() = !isGameOver && queue.isEmpty()

    init {
        reset()
    }

    override fun reset() {
        paused = false
        enemies.clear(); towers.clear(); shots.clear(); coins.clear(); effects.clear(); queue.clear()
        gold = START_GOLD
        lives = START_LIVES
        wave = 0
        isGameOver = false
        countdown = FIRST_WAVE_DELAY
        spawnTimer = 0f
        shake = 0f
        totalKills = 0
        seen.clear()
        intro = null
        buildType = TowerType.DART
        buildSpec = 0
        selected = null
        mergeFrom = null
        banner = ""
        bannerTime = 0f
        say("Pick a tower below, then tap grass to build", 5f)
    }

    // ---- Player actions ----

    fun upgradeCost(tower: Tower): Int? = upgradeCost(tower.type, tower.level)
    private fun upgradeCost(type: TowerType, level: Int): Int? = when (level) {
        1 -> roundTo5(type.cost * 0.7f)
        2 -> roundTo5(type.cost * 1.1f)
        else -> null
    }

    fun specCost(tower: Tower): Int? = if (tower.level == 3) specCost(tower.type) else null
    private fun specCost(type: TowerType) = roundTo5(type.cost * 2.2f)
    fun sellValue(tower: Tower) = (tower.spent * SELL_RATE).toInt()

    /** Price of a ready-made specialised tower: the same as building, upgrading twice and specialising. */
    fun maxedCost(type: TowerType): Int = type.cost + upgradeCost(type, 1)!! + upgradeCost(type, 2)!! + specCost(type)

    /** What a tap on grass costs right now. */
    fun buildCost(): Int? = buildType?.let { if (buildSpec > 0) maxedCost(it) else it.cost }

    /** Name of what a tap on grass builds, e.g. "Dart" or "Siege Gun". */
    fun buildName(): String? = buildType?.let { if (buildSpec == 1) it.specA else if (buildSpec == 2) it.specB else it.title }

    fun chooseBuild(type: TowerType) {
        selected = null
        mergeFrom = null
        buildType = if (buildType == type && buildSpec == 0) null else type
        buildSpec = 0
    }

    /**
     * Switches building to ready-made copies of the specialised tower at [cell], so each tap on grass
     * places one at max level. Handy late on, when you're stacking towers up to merge.
     */
    fun startCopying(cell: Cell) {
        val t = towers[cell] ?: return
        if (t.spec == 0) return
        buildType = t.type
        buildSpec = t.spec
        selected = null
        mergeFrom = null
        say("Tap grass to build ${buildName()}s for ${maxedCost(t.type)} gold each", 4f)
    }

    fun clearSelection() {
        selected = null
        mergeFrom = null
    }

    fun mergeCost(tower: Tower): Int = MERGE_BASE_COST * 3f.pow(tower.stars).toInt()

    /**
     * What one more star does for [tower], as short "before → after" lines, most important first.
     * Shown on the merge button so the player can see why merging is worth it.
     */
    fun mergeGains(tower: Tower): List<String> {
        if (!tower.canMerge) return emptyList()
        fun snapshot() = listOf(
            tower.damage, tower.range, tower.coinValue.toFloat(), tower.freezeTime, tower.splash, tower.chain.toFloat(),
            tower.interestRate * 100f, tower.interestCap.toFloat(),
        )
        val before = snapshot()
        tower.stars++
        val after = try { snapshot() } finally { tower.stars-- }
        fun line(label: String, i: Int, unit: String = "") = "$label ${fmtStat(before[i])}$unit → ${fmtStat(after[i])}$unit"
        val gains = mutableListOf<String>()
        if (tower.type == TowerType.MINT && tower.spec == 1) {
            gains += line("Interest", 6, "%")
            gains += line("Max", 7)
        }
        if (tower.type == TowerType.MINT) gains += line("Coins", 2)
        else gains += line("Damage", 0) + " (×${fmtStat(after[0] / before[0])})"
        when {
            tower.type == TowerType.ZAP -> gains += line("Chain", 5)
            tower.type == TowerType.CANNON -> gains += line("Blast", 4)
            tower.type == TowerType.FROST && tower.spec == 1 -> gains += line("Freeze", 3, "s")
            tower.type != TowerType.MINT -> gains += line("Range", 1)
        }
        return gains
    }

    /** Towers that [tower] could absorb: same type, specialised, same star rank. */
    fun mergeCandidates(tower: Tower): List<Tower> =
        if (!tower.canMerge) emptyList()
        else towers.values.filter { it !== tower && it.type == tower.type && it.spec > 0 && it.stars == tower.stars }

    /** Starts merge mode from the tower at [cell]; the next tap picks the tower to absorb. */
    fun startMerge(cell: Cell) {
        val t = towers[cell] ?: return
        if (!t.canMerge) return
        val stars = if (t.stars == 0) "" else " ${"★".repeat(t.stars)}"
        when {
            mergeCandidates(t).isEmpty() -> say("Needs another max-level ${t.type.title}$stars to merge with", 3f)
            gold < mergeCost(t) -> say("Merging costs ${mergeCost(t)} gold")
            else -> {
                mergeFrom = cell
                say("Tap a glowing ${t.type.title} to merge it into this one", 4f)
            }
        }
    }

    private fun merge(into: Tower, other: Tower) {
        val cost = mergeCost(into)
        if (gold < cost) return
        gold -= cost
        towers.remove(other.cell)
        into.stars++
        into.spent += other.spent + cost
        into.kills += other.kills
        into.earned += other.earned
        into.coinsLeft = max(into.coinsLeft, other.coinsLeft)
        into.cooldown = 0f
        selected = into.cell
        val cx = into.cell.col + 0.5f
        val cy = into.cell.row + 0.5f
        effects += Fx(FxType.TRACER, other.cell.col + 0.5f, other.cell.row + 0.5f, 0.4f).also { it.x2 = cx; it.y2 = cy }
        effects += Fx(FxType.PULSE, cx, cy, 0.7f).also { it.radius = 2f; it.tint = TINT_GOLD }
        fxText(cx, cy - 0.3f, "★".repeat(into.stars) + " Merged!", TINT_GOLD)
        shake = min(1f, shake + 0.2f)
        say(
            if (into.type == TowerType.MINT && into.spec == 1) "Merged! This bank now pays ${fmtStat(into.interestRate * 100f)}% interest, up to ${into.interestCap}"
            else if (into.type == TowerType.MINT) "Merged! Its coins are now worth ${into.coinValue} and the space is free"
            else "Merged! Your ${into.type.title} now hits ${STAR_DAMAGE[into.stars].toInt()}× harder and the space is free",
            3f,
        )
    }

    /** A tap on the board, in cell coordinates. Collects coins, selects towers, or builds. */
    fun tap(x: Float, y: Float) {
        if (isGameOver) return
        val coin = coins.filter { !it.collected && hypot(it.x - x, it.y - y) < 0.75f }.minByOrNull { hypot(it.x - x, it.y - y) }
        if (coin != null) {
            collect(coin)
            return
        }
        if (x < 0f || y < 0f) return
        tap(Cell(x.toInt(), y.toInt()))
    }

    fun tap(cell: Cell) {
        if (isGameOver) return
        if (cell.col !in 0 until columns || cell.row !in 0 until rows) return
        mergeFrom?.let { fromCell ->
            mergeFrom = null
            val from = towers[fromCell]
            val target = towers[cell]
            if (from != null && target != null && target in mergeCandidates(from)) merge(from, target)
            else say("Merge cancelled")
            return
        }
        if (cell in towers) {
            selected = if (selected == cell) null else cell
            return
        }
        // The tower panel hides the build bar, so a tap off the tower only closes the panel.
        // Building waits for the next tap, once the player can see what is picked.
        if (selected != null) {
            selected = null
            return
        }
        if (cell in pathCells) return
        val type = buildType ?: run { say("Pick a tower below first"); return }
        val cost = buildCost()!!
        if (gold < cost) {
            say("${buildName()} costs $cost gold")
            return
        }
        gold -= cost
        val t = Tower(cell, type)
        towers[cell] = t
        if (buildSpec > 0) {
            t.level = 4
            t.spec = buildSpec
            t.spent = cost
            effects += Fx(FxType.PULSE, cell.col + 0.5f, cell.row + 0.5f, 0.4f).also { it.radius = 1f; it.tint = TINT_GOLD }
        } else if (type == TowerType.MINT) {
            say("Mints make coins during waves. Tap the coins!", 3f)
        }
    }

    fun upgrade(cell: Cell) {
        val t = towers[cell] ?: return
        val cost = upgradeCost(t) ?: return
        if (gold < cost) { say("Upgrade costs $cost gold"); return }
        gold -= cost
        t.spent += cost
        t.level++
        fxText(t.cell.col + 0.5f, t.cell.row + 0.2f, "Level ${t.level}!", TINT_WHITE)
    }

    fun specialize(cell: Cell, spec: Int) {
        val t = towers[cell] ?: return
        val cost = specCost(t) ?: return
        if (spec !in 1..2) return
        if (gold < cost) { say("Costs $cost gold"); return }
        gold -= cost
        t.spent += cost
        t.level = 4
        t.spec = spec
        fxText(t.cell.col + 0.5f, t.cell.row + 0.2f, t.name + "!", TINT_GOLD)
        effects += Fx(FxType.PULSE, t.cell.col + 0.5f, t.cell.row + 0.5f, 0.5f).also { it.radius = 1.2f; it.tint = TINT_GOLD }
    }

    fun sell(cell: Cell) {
        val t = towers.remove(cell) ?: return
        if (mergeFrom == cell) mergeFrom = null
        val value = sellValue(t)
        gold += value
        if (selected == cell) selected = null
        fxText(cell.col + 0.5f, cell.row + 0.5f, "+$value", TINT_GOLD)
    }

    fun cycleTargeting(cell: Cell) {
        val t = towers[cell] ?: return
        t.targeting = Targeting.entries[(t.targeting.ordinal + 1) % Targeting.entries.size]
    }

    /** Bonus for sending the next wave now instead of waiting. */
    fun earlyBonus(): Int = if (!canSendWave || wave == 0) 0 else 2 * ceil(if (enemies.isEmpty()) countdown else WAVE_GAP).toInt() + wave

    fun sendWave() {
        if (!canSendWave) return
        val bonus = earlyBonus()
        if (bonus > 0 && wave > 0) {
            gold += bonus
            say("Early call: +$bonus gold")
        }
        startWave()
    }

    internal fun queueClearForTest() = queue.clear()

    internal fun cheatGoldForTest(amount: Int) {
        gold += amount
    }

    /** For tests: jump straight to wave [n] with an empty field. */
    internal fun startWaveForTest(n: Int) {
        wave = n - 1
        queue.clear(); enemies.clear()
        startWave()
    }

    // ---- Simulation ----

    fun update(dt: Float) {
        if (isGameOver || paused || intro != null) return
        clock += dt
        if (messageTime > 0f) {
            messageTime -= dt
            if (messageTime <= 0f) message = ""
        }
        if (bannerTime > 0f) bannerTime -= dt
        shake = max(0f, shake - dt * 3f)

        updateWaves(dt)
        updateEnemies(dt)
        updateTowers(dt)
        updateShots(dt)
        updateCoins(dt)

        val fx = effects.iterator()
        while (fx.hasNext()) {
            val f = fx.next()
            f.age += dt
            if (f.age >= f.life) fx.remove()
        }
    }

    private fun updateWaves(dt: Float) {
        if (queue.isNotEmpty()) {
            countdown = 0f
            spawnTimer -= dt
            while (queue.isNotEmpty() && spawnTimer <= 0f) {
                val p = queue.removeFirst()
                spawn(p.kind, 0f)
                spawnTimer += queue.firstOrNull()?.delay ?: 0f
            }
            return
        }
        if (enemies.isNotEmpty()) return
        if (countdown <= 0f) {
            // Wave just cleared.
            countdown = WAVE_GAP
            if (wave > 0) waveCleared()
        }
        countdown -= dt
        if (countdown <= 0f) startWave()
    }

    private fun waveCleared() {
        var bonus = 20 + wave * 3
        var interest = 0
        for (bank in towers.values) {
            if (bank.bankPower <= 0f) continue
            val paid = min(bank.interestCap, (gold * bank.interestRate).toInt())
            bank.earned += paid
            interest += paid
        }
        bonus += interest
        gold += bonus
        say(if (interest > 0) "Wave $wave cleared! +$bonus gold (incl. $interest interest)" else "Wave $wave cleared! +$bonus gold", 3f)
    }

    private fun startWave() {
        wave++
        countdown = 0f
        waveHpScale = hpScale(wave)
        waveRewardScale = 1f + (wave - 1) * 0.06f
        for (t in towers.values) if (t.type == TowerType.MINT) t.coinsLeft = MINT_COINS
        val plan = planWave(wave)
        plan.forEach { queue.addLast(it) }
        spawnTimer = 0f
        val fresh = plan.map { it.kind }.distinct().filter { it !in seen }
        seen.addAll(fresh)
        if (fresh.isNotEmpty()) {
            val k = fresh.last()
            announce("Wave $wave: ${k.title}!", k.hint)
            intro = fresh.firstOrNull { it.tip.isNotEmpty() }
        } else if (wave % 10 == 0) {
            announce("Boss wave $wave!", "Melter beams and Brittle Ice melt bosses")
        } else {
            announce("Wave $wave", "")
        }
    }

    fun dismissIntro() {
        intro = null
    }

    private fun announce(title: String, sub: String) {
        banner = title
        bannerSubtitle = sub
        bannerTime = if (sub.isEmpty()) 1.6f else 3.5f
    }

    private fun spawn(kind: EnemyKind, distance: Float, hpScale: Float = waveHpScale): Enemy {
        val e = Enemy(kind, kind.hp * hpScale, max(1, (kind.reward * waveRewardScale).roundToInt()))
        e.distance = distance
        place(e)
        enemies += e
        return e
    }

    private fun updateEnemies(dt: Float) {
        val walking = enemies.iterator()
        while (walking.hasNext()) {
            val e = walking.next()
            e.slowTime -= dt; e.freezeTime -= dt; e.brittleTime -= dt; e.hitFlash -= dt; e.blockedText -= dt; e.stunTime -= dt
            e.distance += e.speed * dt
            if (e.distance >= pathLength) {
                walking.remove()
                lives = max(0, lives - e.kind.livesCost)
                shake = min(1f, shake + 0.35f + 0.05f * e.kind.livesCost)
                effects += Fx(FxType.LEAK, e.x, rows - 0.3f, 0.9f).also { it.text = "-${e.kind.livesCost}" }
                if (lives == 0) {
                    isGameOver = true
                    selected = null
                }
            } else {
                place(e)
            }
        }
        for (e in enemies) e.healedCooldown -= dt
        for (h in enemies) {
            if (h.kind != EnemyKind.HEALER) continue
            h.healTimer -= dt
            // A frozen healer can't heal.
            if (h.healTimer > 0f || h.freezeTime > 0f) continue
            h.healTimer = HEAL_INTERVAL
            var healed = false
            for (o in enemies) {
                // Each enemy takes at most one heal per interval, and healers heal each other weakly.
                if (o === h || o.healedCooldown > 0f || o.hp >= o.maxHp) continue
                if (hypot(o.x - h.x, o.y - h.y) > 1.4f) continue
                o.hp = min(o.maxHp, o.hp + o.maxHp * if (o.kind == EnemyKind.HEALER) 0.05f else 0.15f)
                o.healedCooldown = HEAL_INTERVAL
                healed = true
            }
            if (healed) effects += Fx(FxType.PULSE, h.x, h.y, 0.5f).also { it.radius = 1.4f; it.tint = TINT_HEAL }
        }
    }

    private fun updateTowers(dt: Float) {
        val waveActive = queue.isNotEmpty() || enemies.isNotEmpty()
        for (t in towers.values) {
            t.flash = max(0f, t.flash - dt)
            if (t.type == TowerType.BEAM) {
                updateBeam(t, dt)
                continue
            }
            t.cooldown -= dt
            if (t.cooldown > 0f) continue
            val cx = t.cell.col + 0.5f
            val cy = t.cell.row + 0.5f
            if (t.type == TowerType.MINT) {
                if (!waveActive || t.coinsLeft <= 0) { t.cooldown = 0f; continue }
                makeCoin(t)
                t.coinsLeft--
                t.cooldown = t.interval
                continue
            }
            val inRange = enemies.filter { hypot(it.x - cx, it.y - cy) <= t.range }
            if (inRange.isEmpty()) continue
            t.cooldown = t.interval
            t.flash = 0.15f
            when (t.type) {
                TowerType.FROST -> {
                    for (e in inRange) {
                        hit(e, t.damage, t)
                        if (e.fireproof) continue
                        if (t.spec == 1 && e.kind != EnemyKind.BOSS) {
                            e.freezeTime = max(e.freezeTime, t.freezeTime)
                        }
                        e.slowTime = 1.6f
                        e.slowFactor = if (e.kind == EnemyKind.BOSS) (if (t.spec == 1) BOSS_DEEP_CHILL else BOSS_CHILL) else if (t.spec > 0) 0.4f else 0.55f - 0.05f * min(t.level - 1, 2)
                        if (t.spec == 2) e.brittleTime = 1.8f
                    }
                    effects += Fx(FxType.PULSE, cx, cy, 0.45f).also { it.radius = t.range; it.tint = TINT_FROST }
                }
                TowerType.ZAP -> {
                    val first = pick(inRange, t, cx, cy)
                    val chain = mutableListOf(first)
                    while (chain.size < t.chain) {
                        val last = chain.last()
                        val next = enemies.filter { it !in chain && hypot(it.x - last.x, it.y - last.y) <= 1.5f }
                            .minByOrNull { hypot(it.x - last.x, it.y - last.y) } ?: break
                        chain += next
                    }
                    t.aim = atan2(first.y - cy, first.x - cx)
                    effects += Fx(FxType.BOLT, cx, cy, 0.22f).also { fx ->
                        fx.points = listOf(cx to cy) + chain.map { it.x to it.y }
                        fx.tint = if (t.spec == 2) TINT_GOLD else 0
                    }
                    for (e in chain) hit(e, t.damage, t)
                }
                TowerType.DART -> {
                    if (t.spec == 2) {
                        val target = pick(inRange, t, cx, cy)
                        t.aim = atan2(target.y - cy, target.x - cx)
                        effects += Fx(FxType.TRACER, cx, cy, 0.18f).also { it.x2 = target.x; it.y2 = target.y }
                        hit(target, t.damage, t)
                    } else {
                        val volley = if (t.spec == 1) 3 else 1
                        val ordered = sortFor(inRange, t, cx, cy)
                        for (i in 0 until volley) {
                            val target = ordered[i % ordered.size]
                            if (i == 0) t.aim = atan2(target.y - cy, target.x - cx)
                            shots += Shot(cx, cy, target, target.x, target.y, t, t.damage)
                        }
                    }
                }
                TowerType.CANNON -> {
                    val target = pick(inRange, t, cx, cy)
                    // Lead the target a little so slow shells land where it will be.
                    val lead = predict(target, SHELL_TIME)
                    t.aim = atan2(lead.second - cy, lead.first - cx)
                    shots += Shot(cx, cy, null, lead.first, lead.second, t, t.damage)
                }
                TowerType.MINT, TowerType.BEAM -> Unit
            }
        }
    }

    /** Beams fire continuously; damage grows the longer they stay on the same target. */
    private fun updateBeam(t: Tower, dt: Float) {
        val cx = t.cell.col + 0.5f
        val cy = t.cell.row + 0.5f
        if (t.overheat > 0f) {
            t.overheat -= dt
            return
        }
        val inRange = enemies.filter { hypot(it.x - cx, it.y - cy) <= t.range }
        if (inRange.isEmpty()) {
            t.beamTargets = emptyList()
            t.heat = max(0f, t.heat - dt)
            return
        }
        val held = t.beamTargets.firstOrNull()?.takeIf { it in inRange }
        val primary = held ?: pick(inRange, t, cx, cy).also { t.heat *= 0.4f }
        val extra = if (t.spec == 2) sortFor(inRange - primary, t, cx, cy).take(2) else emptyList()
        val targets = listOf(primary) + extra
        t.beamTargets = targets
        t.heat = min(1f, t.heat + dt / (if (t.spec == 2) BEAM_HEAT_TIME_PRISM else BEAM_HEAT_TIME))
        t.aim = atan2(primary.y - cy, primary.x - cx)
        val perSecond = t.damage * (1f + 3f * t.heat)
        for (e in targets) {
            hit(e, perSecond * dt, t, flash = false)
            // Melter's burn is a flat share of max health: armour and Brittle Ice don't change it.
            if (t.spec == 1 && e in enemies) hit(e, e.maxHp * 0.02f * (1f + 0.5f * t.stars) * dt, t, flash = false, pure = true)
        }
        // Holding full heat too long overheats the beam, so slowing a target can't keep it maxed forever.
        if (t.heat >= 1f) {
            t.hotTime += dt
            if (t.hotTime >= BEAM_MAX_HOT) {
                t.overheat = BEAM_COOLDOWN
                t.heat = 0f
                t.hotTime = 0f
                t.beamTargets = emptyList()
                effects += Fx(FxType.PULSE, cx, cy, 0.4f).also { it.radius = 0.6f; it.tint = TINT_WHITE }
            }
        }
    }

    private fun updateShots(dt: Float) {
        val flying = shots.iterator()
        while (flying.hasNext()) {
            val s = flying.next()
            if (s.target == null) {
                // Cannon shell: fixed flight time to its landing spot.
                s.progress += dt / SHELL_TIME
                s.x = s.startX + (s.tx - s.startX) * min(1f, s.progress)
                s.y = s.startY + (s.ty - s.startY) * min(1f, s.progress)
                if (s.progress >= 1f) {
                    flying.remove()
                    explode(s)
                }
                continue
            }
            if (s.target in enemies) {
                s.tx = s.target.x; s.ty = s.target.y
            }
            val dx = s.tx - s.x
            val dy = s.ty - s.y
            val d = hypot(dx, dy)
            val step = DART_SPEED * dt
            if (d <= step) {
                flying.remove()
                if (s.target in enemies) hit(s.target, s.damage, s.tower)
            } else {
                s.x += dx / d * step
                s.y += dy / d * step
            }
        }
    }

    private fun explode(s: Shot) {
        val t = s.tower
        effects += Fx(FxType.BLAST, s.tx, s.ty, 0.35f).also { it.radius = t.splash; it.tint = if (t.spec == 2) TINT_GOLD else 0 }
        shake = min(1f, shake + if (t.spec == 2) 0.12f else 0.04f)
        for (e in enemies.toList()) {
            if (hypot(e.x - s.tx, e.y - s.ty) > t.splash + e.kind.size) continue
            if (t.spec == 1 && e.kind != EnemyKind.BOSS) {
                if (e.fireproof) e.stunTime = max(e.stunTime, 0.35f) else e.freezeTime = max(e.freezeTime, 0.35f)
            }
            if (t.spec == 1 && e.kind == EnemyKind.BOSS) stagger(e)
            hit(e, s.damage, t)
        }
    }

    private fun updateCoins(dt: Float) {
        val it = coins.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.age += dt
            if (c.collected || c.age > COIN_LIFE) it.remove()
        }
        // Magnet mints pull in coins after a moment.
        if (towers.values.any { it.type == TowerType.MINT && it.spec == 2 }) {
            coins.filter { !it.collected && it.age > 0.8f }.forEach { collect(it) }
        }
    }

    private fun makeCoin(t: Tower) {
        val angle = random.nextFloat() * 6.283f
        val r = 0.45f + random.nextFloat() * 0.3f
        val x = (t.cell.col + 0.5f + cos(angle) * r).coerceIn(0.3f, columns - 0.3f)
        val y = (t.cell.row + 0.5f + sin(angle) * r).coerceIn(0.3f, rows - 0.3f)
        coins += Coin(x, y, t.coinValue, t)
        t.flash = 0.3f
    }

    private fun collect(c: Coin) {
        if (c.collected) return
        c.collected = true
        gold += c.value
        c.source?.let { it.earned += c.value }
        fxText(c.x, c.y, "+${c.value}", TINT_GOLD)
    }

    /** Applies damage after armour and brittleness; handles kills and splitting. */
    private fun hit(e: Enemy, amount: Float, tower: Tower, flash: Boolean = true, pure: Boolean = false) {
        if (e !in enemies) return
        var dmg = amount
        when (e.kind) {
            EnemyKind.SHIELD -> if (shieldBlocks(e, tower)) {
                if (e.blockedText <= 0f) {
                    fxText(e.x, e.y - 0.25f, "Blocked", TINT_WHITE)
                    e.blockedText = 0.8f
                }
                return
            }
            EnemyKind.BRUTE -> {
                e.recentHitters[tower] = clock
                e.recentHitters.values.removeAll { clock - it > BRUTE_WINDOW }
                if (e.recentHitters.size < BRUTE_TEAM) dmg *= BRUTE_SOLO
            }
            else -> Unit
        }
        if (!pure && e.brittleTime > 0f) dmg *= 1.6f
        if (!pure && !tower.ignoresArmor && e.kind.armor > 0f) dmg = max(dmg * 0.2f, dmg - e.kind.armor)
        e.hp -= dmg
        if (flash) e.hitFlash = 0.1f
        if (e.hp > 0f) return
        enemies.remove(e)
        gold += e.reward
        totalKills++
        tower.kills++
        effects += Fx(FxType.POP, e.x, e.y, 0.45f).also { it.radius = e.kind.size; it.tint = e.kind.ordinal }
        fxText(e.x, e.y - 0.2f, "+${e.reward}", TINT_GOLD)
        if (e.kind == EnemyKind.SPLITTER) {
            val scale = e.maxHp / EnemyKind.SPLITTER.hp
            for (offset in listOf(-0.25f, 0.25f)) {
                spawn(EnemyKind.RUNNER, max(0f, e.distance + offset), scale * 0.7f).also { it.slowTime = 0.4f; it.slowFactor = 0.3f }
            }
            fxText(e.x, e.y + 0.3f, "Split!", TINT_WHITE)
        }
        if (e.kind == EnemyKind.BOSS) {
            shake = 1f
            announce("Boss down!", "+${e.reward} gold")
        }
    }

    /**
     * Riot Shields block shots from towers ahead of them. Cannon blasts and frost pulses spread
     * round the shield, so only the tower's own position matters for darts, zaps and beams.
     */
    internal fun shieldBlocks(e: Enemy, tower: Tower): Boolean {
        if (tower.type == TowerType.CANNON || tower.type == TowerType.FROST) return false
        val dx = tower.cell.col + 0.5f - e.x
        val dy = tower.cell.row + 0.5f - e.y
        val d = hypot(dx, dy)
        if (d < 0.01f) return false
        return (dx * e.dirX + dy * e.dirY) / d > SHIELD_ARC
    }

    /** Shockwave can't stun a boss, but knocks it down to half speed for a moment. */
    private fun stagger(e: Enemy) {
        if (e.slowTime <= 0f || e.slowFactor > BOSS_STAGGER) e.slowFactor = BOSS_STAGGER
        e.slowTime = max(e.slowTime, BOSS_STAGGER_TIME)
    }

    private fun sortFor(list: List<Enemy>, t: Tower, cx: Float, cy: Float): List<Enemy> = when (t.targeting) {
        Targeting.FIRST -> list.sortedByDescending { it.distance }
        Targeting.LAST -> list.sortedBy { it.distance }
        Targeting.STRONG -> list.sortedByDescending { it.hp }
        Targeting.CLOSE -> list.sortedBy { hypot(it.x - cx, it.y - cy) }
    }

    private fun pick(list: List<Enemy>, t: Tower, cx: Float, cy: Float) = sortFor(list, t, cx, cy).first()

    private fun predict(e: Enemy, seconds: Float): Pair<Float, Float> {
        val (x, y) = positionAt(min(pathLength, e.distance + e.speed * seconds))
        return x to y
    }

    private fun say(text: String, seconds: Float = 2f) {
        message = text
        messageTime = seconds
    }

    private fun fxText(x: Float, y: Float, text: String, tint: Int) {
        effects += Fx(FxType.TEXT, x, y, 0.8f).also { it.text = text; it.tint = tint }
    }

    /** Sets the enemy's x/y and heading from its distance along the path. */
    private fun place(e: Enemy) {
        var remaining = e.distance
        for (i in segmentLengths.indices) {
            val len = segmentLengths[i]
            if (remaining <= len || i == segmentLengths.lastIndex) {
                val t = min(1f, remaining / len)
                val (ax, ay) = waypoints[i]
                val (bx, by) = waypoints[i + 1]
                e.x = ax + (bx - ax) * t
                e.y = ay + (by - ay) * t
                e.dirX = (bx - ax) / len
                e.dirY = (by - ay) / len
                return
            }
            remaining -= len
        }
    }

    private fun positionAt(distance: Float): Pair<Float, Float> {
        var remaining = distance
        for (i in segmentLengths.indices) {
            val len = segmentLengths[i]
            if (remaining <= len || i == segmentLengths.lastIndex) {
                val t = min(1f, remaining / len)
                val (ax, ay) = waypoints[i]
                val (bx, by) = waypoints[i + 1]
                return (ax + (bx - ax) * t) to (ay + (by - ay) * t)
            }
            remaining -= len
        }
        return waypoints.last()
    }

    private fun buildPathCells(): Set<Cell> {
        val result = mutableSetOf<Cell>()
        for ((a, b) in waypoints.zipWithNext()) {
            val steps = (hypot(b.first - a.first, b.second - a.second) * 4).toInt()
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val x = a.first + (b.first - a.first) * t
                val y = a.second + (b.second - a.second) * t
                if (y >= 0f && y < rows) result += Cell(x.toInt(), y.toInt())
            }
        }
        return result
    }

    /** What the next wave holds, for the preview. */
    fun nextWavePreview(): List<Pair<EnemyKind, Int>> =
        planWave(wave + 1).groupingBy { it.kind }.eachCount().toList().sortedBy { it.first.ordinal }

    // ---- Save ----

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(gold).int(lives).int(wave).float(countdown).float(spawnTimer)
            .float(waveHpScale).float(waveRewardScale).int(totalKills)
        out.int(seen.size); seen.forEach { out.int(it.ordinal) }
        out.int(queue.size); queue.forEach { out.int(it.kind.ordinal).float(it.delay) }
        out.int(towers.size)
        towers.values.forEach {
            out.int(it.cell.col).int(it.cell.row).int(it.type.ordinal).int(it.level).int(it.spec)
                .int(it.targeting.ordinal).float(it.cooldown).int(it.spent).int(it.kills).int(it.stars).int(it.earned).int(it.coinsLeft)
        }
        out.int(enemies.size)
        enemies.forEach {
            out.int(it.kind.ordinal).float(it.maxHp).int(it.reward).float(it.hp).float(it.distance)
                .float(it.slowTime).float(it.slowFactor).float(it.freezeTime).float(it.brittleTime)
        }
        out.int(coins.size)
        coins.forEach { out.float(it.x).float(it.y).int(it.value).float(it.age).int(it.source?.cell?.col ?: -1).int(it.source?.cell?.row ?: -1) }
        // Shots in flight are dropped; it's a fraction of a second of shooting.
    }

    override fun load(input: SaveReader) {
        val version = input.int()
        check(version in 2..SAVE_VERSION)
        gold = input.int(); lives = input.int(); wave = input.int()
        countdown = input.float(); spawnTimer = input.float()
        waveHpScale = input.float(); waveRewardScale = input.float(); totalKills = input.int()
        seen.clear(); repeat(input.int()) { seen += EnemyKind.entries[input.int()] }
        queue.clear(); repeat(input.int()) { queue.addLast(Pending(EnemyKind.entries[input.int()], input.float())) }
        towers.clear()
        repeat(input.int()) {
            val t = Tower(Cell(input.int(), input.int()), TowerType.entries[input.int()])
            t.level = input.int(); t.spec = input.int(); t.targeting = Targeting.entries[input.int()]
            t.cooldown = input.float(); t.spent = input.int(); t.kills = input.int()
            if (version >= 3) t.stars = input.int()
            if (version >= 4) t.earned = input.int()
            if (version >= 5) t.coinsLeft = input.int()
            towers[t.cell] = t
        }
        enemies.clear()
        repeat(input.int()) {
            val e = Enemy(EnemyKind.entries[input.int()], input.float(), input.int())
            e.hp = input.float(); e.distance = input.float()
            e.slowTime = input.float(); e.slowFactor = input.float(); e.freezeTime = input.float(); e.brittleTime = input.float()
            place(e)
            enemies += e
        }
        coins.clear()
        repeat(input.int()) {
            val x = input.float(); val y = input.float(); val value = input.int(); val age = input.float()
            val source = if (version >= 4) towers[Cell(input.int(), input.int())] else null
            coins += Coin(x, y, value, source).also { c -> c.age = age }
        }
        shots.clear(); effects.clear()
        isGameOver = lives <= 0
        message = ""; messageTime = 0f; banner = ""; bannerTime = 0f; shake = 0f
        selected = null
        mergeFrom = null
    }

    /** Whole numbers stay whole; small numbers keep one decimal (2.5, 0.85 → 0.9). */
    private fun fmtStat(v: Float): String {
        val r = (v * 10f).roundToInt() / 10f
        return if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
    }

    companion object {
        private const val SAVE_VERSION = 5
        const val MAX_STARS = 5
        const val MERGE_BASE_COST = 300
        /** Riot Shields block towers within about 75° of straight ahead. */
        private const val SHIELD_ARC = 0.25f
        const val BANK_RATE = 0.1f
        const val BANK_CAP = 25f
        /** Mints: coins per wave, and seconds between them. */
        const val MINT_COINS = 4
        const val MINT_COIN_GAP = 2.5f
        private const val BEAM_HEAT_TIME = 3.5f
        private const val BEAM_HEAT_TIME_PRISM = 2f
        private const val BEAM_MAX_HOT = 2f
        private const val BEAM_COOLDOWN = 1.5f
        /** Damage multiplier for each star rank. A merge more than doubles a tower. */
        val STAR_DAMAGE = floatArrayOf(1f, 2.5f, 6f, 14f, 32f, 70f)
        const val START_GOLD = 120
        const val START_LIVES = 20
        const val FIRST_WAVE_DELAY = 25f
        const val WAVE_GAP = 10f
        const val SELL_RATE = 0.7f
        const val COIN_LIFE = 7f
        private const val DART_SPEED = 10f
        private const val SHELL_TIME = 0.45f
        private const val HEAL_INTERVAL = 1.5f

        const val TINT_WHITE = 0
        const val TINT_GOLD = 1
        const val TINT_FROST = 2
        const val TINT_HEAL = 3

        private fun roundTo5(v: Float) = ((v / 5f).roundToInt() * 5).coerceAtLeast(5)

        fun hpScale(wave: Int): Float = 1.14f.pow(wave - 1) * (1f + (wave - 1) * 0.04f)

        /** The wave each strategy-breaking troop first appears in. */
        private val NEW_TROOPS = listOf(12 to EnemyKind.BLAZER, 15 to EnemyKind.SHIELD, 18 to EnemyKind.BRUTE)

        fun bossCount(wave: Int): Int = if (wave % 10 != 0) 0 else 1 + wave / 25

        /** A deterministic wave plan: hand-made for the first ten, then budget-built mixes. */
        private fun planWave(n: Int): List<Pending> {
            val out = mutableListOf<Pending>()
            fun group(kind: EnemyKind, count: Int, gap: Float, lead: Float = 1.2f) {
                repeat(count) { i -> out += Pending(kind, if (i == 0 && out.isNotEmpty()) lead else gap) }
            }
            when (n) {
                1 -> group(EnemyKind.GRUNT, 8, 1.0f)
                2 -> group(EnemyKind.GRUNT, 12, 0.8f)
                3 -> { group(EnemyKind.GRUNT, 6, 0.8f); group(EnemyKind.RUNNER, 6, 0.6f) }
                4 -> { group(EnemyKind.GRUNT, 8, 0.7f); group(EnemyKind.SWARM, 18, 0.18f) }
                5 -> { group(EnemyKind.GRUNT, 8, 0.7f); group(EnemyKind.TANK, 3, 1.6f) }
                6 -> { group(EnemyKind.RUNNER, 10, 0.5f); group(EnemyKind.SWARM, 16, 0.18f); group(EnemyKind.TANK, 2, 1.5f) }
                7 -> { group(EnemyKind.GRUNT, 8, 0.6f); group(EnemyKind.SPLITTER, 5, 1.2f) }
                8 -> { group(EnemyKind.TANK, 3, 1.4f); group(EnemyKind.HEALER, 2, 1.0f); group(EnemyKind.GRUNT, 10, 0.5f) }
                9 -> { group(EnemyKind.SWARM, 24, 0.15f); group(EnemyKind.SPLITTER, 4, 1.0f); group(EnemyKind.RUNNER, 10, 0.4f) }
                10 -> { group(EnemyKind.GRUNT, 10, 0.5f); group(EnemyKind.BOSS, 1, 1f, 2f); group(EnemyKind.HEALER, 2, 0.8f) }
                else -> {
                    val rnd = Random(n * 7919L)
                    var budget = 14f + n * 3f
                    val kinds = listOf(EnemyKind.GRUNT, EnemyKind.RUNNER, EnemyKind.SWARM, EnemyKind.TANK, EnemyKind.SPLITTER, EnemyKind.HEALER) +
                        NEW_TROOPS.filter { (start, _) -> n >= start }.map { it.second }
                    // Each new troop's first wave leads with a group of it, so its explanation fits what you see.
                    val introKind = NEW_TROOPS.firstOrNull { it.first == n }?.second
                    if (n % 10 == 0) {
                        // A boss wave should feel like a step up, not a wall: a few bosses
                        // (one more every 25 waves) and a smaller escort.
                        group(EnemyKind.BOSS, bossCount(n), 3f, 2f)
                        budget *= 0.6f
                    }
                    val groups = 3 + rnd.nextInt(2)
                    repeat(groups) { i ->
                        val kind = if (i == 0 && introKind != null) introKind else kinds[rnd.nextInt(kinds.size)]
                        val share = budget / groups
                        var count = max(1, (share / kind.budget).toInt())
                        if (kind == EnemyKind.HEALER) {
                            // A few healers support a crowd; a big pack of them is just a wall.
                            val healers = min(count, 3 + n / 15)
                            val escorts = ((count - healers) * kind.budget / EnemyKind.GRUNT.budget).toInt()
                            if (escorts > 0) group(EnemyKind.GRUNT, escorts, 0.5f)
                            count = healers
                        }
                        val gap = when (kind) {
                            EnemyKind.SWARM -> 0.15f
                            EnemyKind.RUNNER -> 0.4f
                            EnemyKind.TANK -> 1.3f
                            EnemyKind.HEALER -> 1.6f
                            EnemyKind.BLAZER -> 0.45f
                            EnemyKind.BRUTE -> 1.2f
                            else -> 0.7f
                        } * (if (n > 25) 0.8f else 1f)
                        group(kind, count, gap)
                    }
                }
            }
            return out
        }
    }
}
