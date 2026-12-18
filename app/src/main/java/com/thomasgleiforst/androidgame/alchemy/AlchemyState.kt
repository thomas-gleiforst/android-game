package com.thomasgleiforst.androidgame.alchemy

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Word Alchemy: turn one word into another, one real word at a time.
 *
 * Each recipe gives a start word and a goal word. Every step must be a real word made by one
 * move: change a letter, add a letter, drop a letter, or shuffle all the letters into a new
 * word. Par is the fewest moves it can be done in. Every step costs a drop of elixir from the
 * flask, and finishing a recipe pours back as many drops as its par, so every move over par
 * is a drop lost for good. The run ends
 * when the flask runs dry. Points reward short chains and flair: using several kinds of move
 * in one recipe. A hint shows the next word on a shortest path, costs a drop and halves the
 * recipe's points.
 */
class AlchemyState(
    private val words: WordGraph,
    private val random: Random = Random.Default,
) : SavableGame {
    enum class Phase { PLAYING, SOLVED, SKIPPED, OVER }

    var phase = Phase.PLAYING; private set
    var score = 0; private set
    var drops = START_DROPS; private set
    /** 0-based number of the current recipe. */
    var recipe = 0; private set
    var solved = 0; private set
    var start = ""; private set
    var goal = ""; private set
    var par = 0; private set
    /** The words so far, starting with [start]. */
    val chain = mutableListOf<String>()
    var input = ""; private set
    var hintsUsed = 0; private set
    /** The next word on a shortest path, once a hint has shown it. Cleared on the next step. */
    var hintWord: String? = null; private set
    /** Points and drops the last finished recipe gave, for the result banner. */
    var lastPoints = 0; private set
    var lastDrops = 0; private set
    /** The way from where the player was to the goal, shown after skipping or running dry. */
    var answer: List<String> = emptyList(); private set
    /** A short note for the player, such as "Not a word". Cleared on the next key. */
    var message: String? = null; private set
    /** Bumped when a word is refused, so the screen can shake the input. */
    var rejectCount = 0; private set

    override var paused = false

    /** Common words in a fixed order, so a seeded game picks the same recipes every time. */
    private val pool by lazy { words.common.sorted() }

    init { newRecipe() }

    val current get() = chain.last()
    val moves get() = chain.size - 1
    override val isGameOver get() = phase == Phase.OVER
    override val hasProgress get() = recipe > 0 || chain.size > 1 || hintsUsed > 0

    /** The kind of move that made each word after the start. */
    fun movesUsed(): List<Move> = chain.zipWithNext { a, b -> WordGraph.classify(a, b)!! }

    override fun reset() {
        score = 0; drops = START_DROPS; recipe = 0; solved = 0
        lastPoints = 0; lastDrops = 0; paused = false
        newRecipe()
    }

    private fun newRecipe() {
        val (s, g, p) = makeRecipe(parFor(recipe))
        start = s; goal = g; par = p
        chain.clear(); chain += s
        input = ""; hintsUsed = 0; hintWord = null; message = null; answer = emptyList()
        phase = Phase.PLAYING
    }

    private fun parFor(recipe: Int) = when {
        recipe < 2 -> 2
        recipe < 5 -> 3
        recipe < 9 -> 4
        else -> if (random.nextBoolean()) 4 else 5
    }

    /** Picks a start and goal [target] moves apart, with no shortcut through any other words. */
    private fun makeRecipe(target: Int): Triple<String, String, Int> {
        for (tries in 0 until 60) {
            // Settle for one move less if a long recipe is hard to find.
            val want = if (tries >= 40 && target > 2) target - 1 else target
            val s = pool[random.nextInt(pool.size)]
            val far = words.commonDistances(s, maxDepth = want).filterValues { it == want }.keys.sorted()
            if (far.isEmpty()) continue
            val g = far[random.nextInt(far.size)]
            if (words.reachableWithin(s, g, want - 1)) continue
            return Triple(s, g, want)
        }
        // Only reached with tiny word lists, as in tests.
        val s = pool.first()
        val g = pool.firstOrNull { it != s && words.path(s, it) != null } ?: s
        return Triple(s, g, (words.path(s, g)?.size ?: 1) - 1)
    }

    fun type(c: Char) {
        if (phase != Phase.PLAYING) return
        message = null
        if (input.length < WordGraph.MAX_LENGTH) input += c.lowercaseChar()
    }

    fun backspace() {
        if (phase != Phase.PLAYING) return
        message = null
        input = input.dropLast(1)
    }

    /** Fills the input with the current word, to edit rather than type from scratch. */
    fun copyCurrent() {
        if (phase != Phase.PLAYING) return
        message = null
        input = current
    }

    /** Adds the typed word to the chain. Returns false when it isn't allowed. */
    fun enter(): Boolean {
        if (phase != Phase.PLAYING) return false
        val word = input
        if (word.isEmpty()) return false
        if (word == current) return reject("That's the word you have")
        if (!words.isWord(word)) return reject("${word.uppercase()} isn't in the word list")
        if (WordGraph.classify(current, word) == null) return reject("One move at a time: change, add or drop one letter, or shuffle")
        if (word in chain) return reject("${word.uppercase()} is already in your chain")
        chain += word
        input = ""; message = null; hintWord = null
        drops--
        if (word == goal) finish()
        else if (drops <= 0) runDry()
        return true
    }

    private fun reject(why: String): Boolean {
        message = why
        rejectCount++
        return false
    }

    /** Takes back the last word. The drop it cost stays spent. */
    fun undo() {
        if (phase != Phase.PLAYING || chain.size <= 1) return
        chain.removeAt(chain.lastIndex)
        hintWord = null; message = null
    }

    val canUndo get() = phase == Phase.PLAYING && chain.size > 1
    /** A hint needs a drop to pay for it and still leaves one to play the word it shows. */
    val canHint get() = phase == Phase.PLAYING && hintWord == null && drops > HINT_COST

    /** Shows the next word on a shortest path from here. Costs [HINT_COST] drop and halves this recipe's points. */
    fun hint() {
        if (!canHint) return
        val path = words.path(current, goal)
        if (path == null || path.size < 2) {
            message = "No way on from here. Try undoing a step"
            return
        }
        hintWord = path[1]
        hintsUsed++
        drops -= HINT_COST
        message = null
    }

    /** Gives up on this recipe for [SKIP_COST] drops and shows a way it could be done. */
    fun skip() {
        if (phase != Phase.PLAYING) return
        answer = words.path(current, goal) ?: emptyList()
        drops = (drops - SKIP_COST).coerceAtLeast(0)
        lastPoints = 0; lastDrops = -SKIP_COST
        phase = if (drops <= 0) Phase.OVER else Phase.SKIPPED
    }

    /** How many moves this recipe has taken compared with par, as a word for the banner. */
    fun rating(moves: Int = this.moves): String = when (moves - par) {
        in Int.MIN_VALUE..0 -> "Perfect"
        1 -> "Great"
        2 -> "Good"
        else -> "Done"
    }

    /** Points for finishing in [moves] moves with [kinds] different kinds of move. */
    fun pointsFor(moves: Int, kinds: Int, hints: Int = hintsUsed): Int {
        val over = moves - par
        val rate = when {
            over <= 0 -> 2.0
            over == 1 -> 1.5
            over == 2 -> 1.2
            else -> 1.0
        }
        val flair = 1.0 + FLAIR_BONUS * (kinds - 1).coerceAtLeast(0)
        var points = (par * 100 * rate * flair).toInt()
        repeat(hints) { points /= 2 }
        return points
    }

    /** Drops poured back for finishing a recipe: its par, so a chain at par costs nothing. */
    fun dropsFor() = par

    private fun finish() {
        val kinds = movesUsed().toSet().size
        lastPoints = pointsFor(moves, kinds)
        score += lastPoints
        solved++
        val before = drops
        drops = (drops + dropsFor()).coerceAtMost(MAX_DROPS)
        lastDrops = drops - before
        phase = Phase.SOLVED
    }

    private fun runDry() {
        answer = words.path(current, goal) ?: emptyList()
        lastPoints = 0; lastDrops = 0
        phase = Phase.OVER
    }

    /** Moves on after finishing or skipping a recipe. */
    fun next() {
        if (phase != Phase.SOLVED && phase != Phase.SKIPPED) return
        recipe++
        newRecipe()
    }

    /** Which letters of [word] already sit where they are in the goal. */
    fun matchesGoal(word: String): List<Boolean> = word.indices.map { it < goal.length && word[it] == goal[it] }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        out.int(phase.ordinal); out.int(score); out.int(drops); out.int(recipe); out.int(solved)
        out.int(par); out.int(hintsUsed); out.int(lastPoints); out.int(lastDrops)
        writeWord(out, goal)
        writeWord(out, input)
        writeWord(out, hintWord ?: "")
        out.int(chain.size); chain.forEach { writeWord(out, it) }
        out.int(answer.size); answer.forEach { writeWord(out, it) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION) { "Old save" }
        val phase = Phase.entries[input.int()]
        val score = input.int(); val drops = input.int(); val recipe = input.int(); val solved = input.int()
        val par = input.int(); val hintsUsed = input.int(); val lastPoints = input.int(); val lastDrops = input.int()
        val goal = readWord(input)
        val typed = readWord(input)
        val hint = readWord(input)
        val chain = List(input.int()) { readWord(input) }
        val answer = List(input.int()) { readWord(input) }
        check(chain.isNotEmpty() && goal.isNotEmpty() && par >= 0)
        check(chain.zipWithNext().all { (a, b) -> WordGraph.classify(a, b) != null })
        this.phase = phase; this.score = score; this.drops = drops; this.recipe = recipe; this.solved = solved
        this.par = par; this.hintsUsed = hintsUsed; this.lastPoints = lastPoints; this.lastDrops = lastDrops
        this.goal = goal; this.input = typed; this.hintWord = hint.ifEmpty { null }
        this.start = chain.first()
        this.chain.clear(); this.chain += chain
        this.answer = answer
        message = null
    }

    private fun writeWord(out: SaveWriter, word: String) {
        out.int(word.length)
        word.forEach { out.int(it - 'a') }
    }

    private fun readWord(input: SaveReader): String {
        val n = input.int()
        check(n in 0..WordGraph.MAX_LENGTH)
        return String(CharArray(n) { 'a' + input.int().also { v -> check(v in 0..25) } })
    }

    companion object {
        const val START_DROPS = 10
        const val MAX_DROPS = 15
        const val SKIP_COST = 3
        const val HINT_COST = 1
        /** Extra points for each kind of move beyond the first used in one recipe. */
        const val FLAIR_BONUS = 0.25
        private const val SAVE_VERSION = 1
    }
}
