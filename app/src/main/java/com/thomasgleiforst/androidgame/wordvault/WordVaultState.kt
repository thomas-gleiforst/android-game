package com.thomasgleiforst.androidgame.wordvault

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/** How a guessed letter compares with the secret word. */
enum class Mark { UNKNOWN, ABSENT, PRESENT, CORRECT }

/**
 * The words the game knows: [answers] are familiar words it picks secrets from, [valid] is
 * every word it accepts as a guess. Both are lower case, 4 to 10 letters.
 */
class WordBank(answers: Collection<String>, valid: Collection<String>) {
    private val answersByLength: Map<Int, List<String>> = answers.map { it.trim().lowercase() }
        .filter { it.length in WordVaultState.LENGTHS && it.all { c -> c in 'a'..'z' } }
        .distinct().groupBy { it.length }
    private val validWords: Set<String> = (valid.map { it.trim().lowercase() } + answersByLength.values.flatten()).toHashSet()

    fun isWord(word: String) = word.lowercase() in validWords
    fun answers(length: Int): List<String> = answersByLength[length].orEmpty()

    companion object {
        /**
         * Builds the bank from the bundled lists, one word per line. The 7 to 10 letter words are
         * in their own files, because Word Alchemy only needs the short ones.
         */
        fun load(read: (name: String) -> String) = WordBank(
            answers = read("answers.txt").lines() + read("answers-long.txt").lines(),
            valid = read("valid.txt").lines() + read("valid-long.txt").lines(),
        )
    }
}

/**
 * Word Vault: crack a run of secret words, one vault at a time.
 *
 * Each vault hides a word and gives [MAX_GUESSES] guesses. Every guess colours its letters:
 * right letter in the right spot, right letter in the wrong spot, or not in the word.
 * Words start at 5 letters and grow by one every ten vaults, up to 10 (see [lengthFor]).
 * Cracking a vault scores more for fewer guesses, longer words and a streak of cracks in a row.
 * Hints reveal one letter and halve what the vault is worth.
 *
 * There are two modes, picked before the first letter. Timed is the default:
 * - Zen has no clock. Failing a vault costs a key, and the run ends when the last key is gone.
 *   Cracking a vault in 3 guesses or fewer wins a key back. A hint costs a key too, and a hinted
 *   vault can't win one back. The last key can't be spent on a hint.
 * - Timed has a clock instead of keys. Cracking a vault wins time, more with guesses to spare and
 *   a little less each vault (see [timeBonus]). A failed vault wins none, and a hint costs
 *   [HINT_SECONDS]. The clock only runs while you're working on a vault, and the run ends when it's out.
 */
class WordVaultState(
    private val bank: WordBank,
    private val random: Random = Random.Default,
) : SavableGame {
    enum class Phase { PLAYING, CRACKED, FAILED, OVER }

    var phase = Phase.PLAYING; private set
    var score = 0; private set
    var keys = START_KEYS; private set
    /** Vaults cracked in a row, ending with the latest one. */
    var streak = 0; private set
    var cracked = 0; private set
    /** 0-based number of the current vault. */
    var vault = 0; private set
    var secret = ""; private set
    val guesses = mutableListOf<String>()
    /** The letters typed so far. A letter taken out of the middle leaves a [GAP]. */
    var input = ""; private set
    /** The typed letter picked to be changed, or -1. The next key replaces it. */
    var selected = -1; private set
    /** Positions revealed by hints for this vault. */
    val hinted = sortedSetOf<Int>()
    /** Points the last cracked vault earned, for the result banner. */
    var lastPoints = 0; private set
    /** True when the last crack won back a key. */
    var lastKeyWon = false; private set
    /** A short message for the player, such as "Not in the word list". Cleared on the next key. */
    var message: String? = null; private set
    /** Bumped when a guess is refused, so the screen can shake the row. */
    var rejectCount = 0; private set

    /** Plays against the clock instead of with keys. Can only be changed before the first letter. */
    var timed = true
        set(value) { if (!started) field = value }
    /** Seconds left in a timed run. */
    var timeLeft = START_SECONDS; private set
    /** Seconds the last crack won, in a timed run. */
    var lastBonus = 0; private set
    /** True from the first letter typed, which also starts the clock. */
    var started = false; private set

    /** Zen has no clock, so there's nothing to pause. */
    override var paused = false
        set(value) { field = value && timed }

    init { newVault() }

    /** Nothing can be played while paused, or the clock could be stopped to think. */
    private val canPlay get() = phase == Phase.PLAYING && !paused

    val length get() = secret.length
    val guessesLeft get() = MAX_GUESSES - guesses.size
    override val isGameOver get() = phase == Phase.OVER
    override val hasProgress get() = vault > 0 || guesses.isNotEmpty() || hinted.isNotEmpty() || (timed && started)

    /** The multiplier the next crack will score with. */
    val multiplier get() = 1f + 0.5f * minOf(streak, 4)

    override fun reset() {
        phase = Phase.PLAYING
        score = 0; keys = START_KEYS; streak = 0; cracked = 0; vault = 0
        lastPoints = 0; lastKeyWon = false; paused = false
        started = false; timeLeft = START_SECONDS; lastBonus = 0
        newVault()
    }

    private fun newVault() {
        secret = pickSecret(lengthFor(vault))
        guesses.clear(); hinted.clear(); input = ""; selected = -1; message = null
        phase = Phase.PLAYING
    }

    private fun pickSecret(length: Int): String {
        val words = bank.answers(length)
        return if (words.isEmpty()) "word".take(length).padEnd(length, 's') else words[random.nextInt(words.size)]
    }

    /** Runs the clock of a timed run. It stops between vaults and starts with the first letter. */
    fun update(dt: Float) {
        if (!timed || !started || paused || phase != Phase.PLAYING) return
        timeLeft -= dt
        if (timeLeft <= 0f) {
            timeLeft = 0f
            streak = 0
            message = null
            phase = Phase.OVER
        }
    }

    /** Picks the typed letter at [pos] to be changed, or lets go of it if it's already picked. */
    fun select(pos: Int) {
        if (!canPlay || pos !in input.indices) return
        message = null
        selected = if (selected == pos) -1 else pos
    }

    /** Puts a letter in the picked place, else the first gap, else at the end. */
    fun type(c: Char) {
        if (!canPlay) return
        message = null
        started = true
        val pos = if (selected >= 0) selected else input.indexOf(GAP)
        if (pos >= 0) input = input.replaceRange(pos, pos + 1, c.lowercase())
        else if (input.length < length) input += c.lowercaseChar()
        selected = -1
    }

    /** Takes out the picked letter, which stays picked, or else the last one. */
    fun backspace() {
        if (!canPlay) return
        message = null
        if (selected in 0 until input.length - 1) {
            input = input.replaceRange(selected, selected + 1, GAP.toString())
        } else {
            input = input.dropLast(1).trimEnd(GAP)
            selected = -1
        }
    }

    /** Submits the current guess. Returns false when it isn't accepted. */
    fun enter(): Boolean {
        if (!canPlay) return false
        if (input.length < length || GAP in input) return reject("Needs $length letters")
        if (!bank.isWord(input)) return reject("Not in the word list")
        guesses += input
        input = ""
        selected = -1
        message = null
        if (guesses.last() == secret) crack()
        else if (guesses.size >= MAX_GUESSES) fail()
        return true
    }

    private fun reject(why: String): Boolean {
        message = why
        rejectCount++
        return false
    }

    /** What cracking this vault would score if the next guess is right, with [hints] hints taken. */
    fun pointsIfCrackedNext(hints: Int = hinted.size): Int = pointsFor(guesses.size + 1, hints)

    private fun pointsFor(guessCount: Int, hints: Int): Int {
        val base = (MAX_GUESSES + 1 - guessCount) * length * 10
        var points = (base * multiplier).toInt()
        repeat(hints) { points /= 2 }
        return points
    }

    private fun crack() {
        val points = pointsFor(guesses.size, hinted.size)
        lastPoints = points
        score += points
        cracked++
        streak++
        lastKeyWon = !timed && guesses.size <= 3 && keys < START_KEYS && hinted.isEmpty()
        if (lastKeyWon) keys++
        if (timed) {
            lastBonus = timeBonus(vault, guessesLeft)
            timeLeft += lastBonus
        }
        phase = Phase.CRACKED
    }

    private fun fail() {
        streak = 0
        if (!timed) keys--
        lastPoints = 0
        lastBonus = 0
        lastKeyWon = false
        phase = if (keys <= 0) Phase.OVER else Phase.FAILED
    }

    /** Moves on to the next vault after a crack or a fail. */
    fun next() {
        if (phase != Phase.CRACKED && phase != Phase.FAILED) return
        vault++
        newVault()
    }

    /** Whether there's a key, or enough time, to pay for a hint. */
    private val canPayHint get() = if (timed) timeLeft > HINT_SECONDS else keys > 1

    /** Whether a hint can be taken now. Always leaves at least one letter to find, and the last key. */
    val canHint get() = canPlay && canPayHint && hinted.size < length - 1 && unknownPositions().isNotEmpty()

    /** True while playing on the last key, or the last seconds, when hints are off. */
    val hintTooDear get() = phase == Phase.PLAYING && !canPayHint

    /** Reveals one letter that no guess has placed yet. Costs a key, or time, and halves this vault's points. */
    fun hint() {
        if (!canHint) return
        val pos = unknownPositions().let { it[random.nextInt(it.size)] }
        hinted += pos
        started = true
        if (timed) timeLeft -= HINT_SECONDS else keys--
        message = null
    }

    private fun unknownPositions() = (0 until length).filter { i ->
        i !in hinted && guesses.none { it[i] == secret[i] }
    }

    /** The marks for one guess, handling repeated letters the way people expect. */
    fun marks(guess: String): List<Mark> = markGuess(guess, secret)

    /** Best mark seen so far for each letter, for colouring the keyboard. */
    fun keyMarks(): Map<Char, Mark> {
        val out = mutableMapOf<Char, Mark>()
        for (g in guesses) {
            marks(g).forEachIndexed { i, m ->
                val c = g[i]
                if (m.ordinal > (out[c] ?: Mark.UNKNOWN).ordinal) out[c] = m
            }
        }
        for (i in hinted) out[secret[i]] = Mark.CORRECT
        return out
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        out.int(phase.ordinal); out.int(score); out.int(keys); out.int(streak)
        out.int(cracked); out.int(vault); out.int(lastPoints); out.bool(lastKeyWon)
        writeWord(out, secret)
        out.int(guesses.size); guesses.forEach { writeWord(out, it) }
        writeWord(out, input)
        out.int(hinted.size); hinted.forEach { out.int(it) }
        out.bool(timed); out.float(timeLeft); out.int(lastBonus); out.bool(started)
    }

    override fun load(input: SaveReader) {
        val version = input.int()
        check(version in 1..SAVE_VERSION) { "Unknown save" }
        val phase = Phase.entries[input.int()]
        val score = input.int(); val keys = input.int(); val streak = input.int()
        val cracked = input.int(); val vault = input.int(); val lastPoints = input.int(); val lastKeyWon = input.bool()
        val secret = readWord(input)
        check(secret.length in LENGTHS)
        val guesses = List(input.int()) { readWord(input) }
        val typed = readWord(input, gaps = true)
        val hinted = List(input.int()) { input.int() }
        check(guesses.size <= MAX_GUESSES && guesses.all { it.length == secret.length })
        check(typed.length <= secret.length && hinted.all { it in secret.indices })
        // Version 1 was from before the timed mode.
        val timed = version >= 2 && input.bool()
        val timeLeft = if (version >= 2) input.float() else START_SECONDS
        val lastBonus = if (version >= 2) input.int() else 0
        val started = if (version >= 2) input.bool() else true
        this.started = false
        this.timed = timed
        this.started = started; this.timeLeft = timeLeft; this.lastBonus = lastBonus
        this.phase = phase; this.score = score; this.keys = keys; this.streak = streak
        this.cracked = cracked; this.vault = vault; this.lastPoints = lastPoints; this.lastKeyWon = lastKeyWon
        this.secret = secret
        this.guesses.clear(); this.guesses += guesses
        this.input = typed
        selected = -1
        this.hinted.clear(); this.hinted += hinted
        message = null
    }

    private fun writeWord(out: SaveWriter, word: String) {
        out.int(word.length)
        word.forEach { out.int(if (it == GAP) GAP_CODE else it - 'a') }
    }

    private fun readWord(input: SaveReader, gaps: Boolean = false): String {
        val n = input.int()
        check(n in 0..LENGTHS.last)
        return String(CharArray(n) {
            val v = input.int()
            if (gaps && v == GAP_CODE) GAP else 'a' + v.also { check(v in 0..25) }
        })
    }

    companion object {
        const val MAX_GUESSES = 6
        const val START_KEYS = 3
        val LENGTHS = 4..10
        /** Stands in [input] for a letter that was taken out. */
        const val GAP = '_'
        private const val GAP_CODE = 26
        private const val SAVE_VERSION = 2
        /** Where the timed mode keeps its best score. Zen keeps the game's own, from before there were modes. */
        const val TIMED_BEST_KEY = "WORD_VAULT_TIMED"
        /** Seconds on the clock at the start of a timed run. */
        const val START_SECONDS = 180f
        /** Seconds a hint costs in a timed run. */
        const val HINT_SECONDS = 15

        /** Letters in the word of a 0-based [vault]: 5 to start, then one more every ten vaults. */
        fun lengthFor(vault: Int) = minOf(5 + vault / 10, LENGTHS.last)

        /** Seconds won by cracking a 0-based [vault]. It shrinks as the run goes on, so the clock wins in the end. */
        fun timeBonus(vault: Int, guessesLeft: Int) = maxOf(15, 50 - vault) + 5 * guessesLeft

        /** Marks [guess] against [secret]: exact matches first, then other letters left over. */
        fun markGuess(guess: String, secret: String): List<Mark> {
            val marks = MutableList(guess.length) { Mark.ABSENT }
            val left = IntArray(26)
            for (i in guess.indices) {
                if (i < secret.length && guess[i] == secret[i]) marks[i] = Mark.CORRECT
                else if (i < secret.length) left[secret[i] - 'a']++
            }
            for (i in guess.indices) {
                if (marks[i] == Mark.CORRECT) continue
                val k = guess[i] - 'a'
                if (k in 0..25 && left[k] > 0) { marks[i] = Mark.PRESENT; left[k]-- }
            }
            return marks
        }
    }
}
