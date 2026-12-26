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
 * Each vault hides a word and gives up to [MAX_GUESSES] guesses. Every guess colours its letters:
 * right letter in the right spot, right letter in the wrong spot, or not in the word.
 * Words start at 4 letters and keep growing to 10 (see [lengthFor]). Each guess
 * at a long word gives away more letters, so the longer ones allow fewer guesses (see [guessesFor]). Cracking a vault scores more for
 * fewer guesses, longer words and a streak of cracks in a row. Failing one costs a key, and
 * the run ends when the last key is gone. Cracking a vault in half its guesses or fewer wins
 * a key back. Hints reveal one letter, but each one costs a key and halves what the vault is worth,
 * and a hinted vault can't win a key back. The last key can't be spent on a hint.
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
    var input = ""; private set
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

    override var paused = false

    init { newVault() }

    val length get() = secret.length
    /** How many guesses this vault allows. */
    val maxGuesses get() = guessesFor(length)
    val guessesLeft get() = maxGuesses - guesses.size
    override val isGameOver get() = phase == Phase.OVER
    override val hasProgress get() = vault > 0 || guesses.isNotEmpty() || hinted.isNotEmpty()

    /** The multiplier the next crack will score with. */
    val multiplier get() = 1f + 0.5f * minOf(streak, 4)

    override fun reset() {
        phase = Phase.PLAYING
        score = 0; keys = START_KEYS; streak = 0; cracked = 0; vault = 0
        lastPoints = 0; lastKeyWon = false; paused = false
        newVault()
    }

    private fun newVault() {
        secret = pickSecret(lengthFor(vault))
        guesses.clear(); hinted.clear(); input = ""; message = null
        phase = Phase.PLAYING
    }

    private fun pickSecret(length: Int): String {
        val words = bank.answers(length)
        return if (words.isEmpty()) "word".take(length).padEnd(length, 's') else words[random.nextInt(words.size)]
    }

    /** Adds a letter to the current guess. */
    fun type(c: Char) {
        if (phase != Phase.PLAYING) return
        message = null
        if (input.length < length) input += c.lowercaseChar()
    }

    fun backspace() {
        if (phase != Phase.PLAYING) return
        message = null
        input = input.dropLast(1)
    }

    /** Submits the current guess. Returns false when it isn't accepted. */
    fun enter(): Boolean {
        if (phase != Phase.PLAYING) return false
        if (input.length < length) return reject("Needs $length letters")
        if (!bank.isWord(input)) return reject("Not in the word list")
        guesses += input
        input = ""
        message = null
        if (guesses.last() == secret) crack()
        else if (guesses.size >= maxGuesses) fail()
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
        lastKeyWon = guesses.size <= maxGuesses / 2 && keys < START_KEYS && hinted.isEmpty()
        if (lastKeyWon) keys++
        phase = Phase.CRACKED
    }

    private fun fail() {
        streak = 0
        keys--
        lastPoints = 0
        lastKeyWon = false
        phase = if (keys <= 0) Phase.OVER else Phase.FAILED
    }

    /** Moves on to the next vault after a crack or a fail. */
    fun next() {
        if (phase != Phase.CRACKED && phase != Phase.FAILED) return
        vault++
        newVault()
    }

    /** Whether a hint can be taken now. Always leaves at least one letter to find, and the last key. */
    val canHint get() = phase == Phase.PLAYING && keys > 1 && hinted.size < length - 1 && unknownPositions().isNotEmpty()

    /** True while playing on the last key, when hints are off. */
    val hintBlockedByKeys get() = phase == Phase.PLAYING && keys <= 1

    /** Reveals one letter that no guess has placed yet. Costs a key and halves this vault's points. */
    fun hint() {
        if (!canHint) return
        val pos = unknownPositions().let { it[random.nextInt(it.size)] }
        hinted += pos
        keys--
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
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION) { "Old save" }
        val phase = Phase.entries[input.int()]
        val score = input.int(); val keys = input.int(); val streak = input.int()
        val cracked = input.int(); val vault = input.int(); val lastPoints = input.int(); val lastKeyWon = input.bool()
        val secret = readWord(input)
        check(secret.length in LENGTHS)
        val guesses = List(input.int()) { readWord(input) }
        val typed = readWord(input)
        val hinted = List(input.int()) { input.int() }
        check(guesses.size <= guessesFor(secret.length) && guesses.all { it.length == secret.length })
        check(typed.length <= secret.length && hinted.all { it in secret.indices })
        this.phase = phase; this.score = score; this.keys = keys; this.streak = streak
        this.cracked = cracked; this.vault = vault; this.lastPoints = lastPoints; this.lastKeyWon = lastKeyWon
        this.secret = secret
        this.guesses.clear(); this.guesses += guesses
        this.input = typed
        this.hinted.clear(); this.hinted += hinted
        message = null
    }

    private fun writeWord(out: SaveWriter, word: String) {
        out.int(word.length)
        word.forEach { out.int(it - 'a') }
    }

    private fun readWord(input: SaveReader): String {
        val n = input.int()
        check(n in 0..LENGTHS.last)
        return String(CharArray(n) { 'a' + input.int().also { v -> check(v in 0..25) } })
    }

    companion object {
        const val MAX_GUESSES = 6
        const val START_KEYS = 3
        val LENGTHS = 4..10
        private const val SAVE_VERSION = 1

        /** Letters in the word of a 0-based [vault]: a quick warm-up, then a longer word every few vaults. */
        fun lengthFor(vault: Int) = when {
            vault < 1 -> 4
            vault < 3 -> 5
            vault < 7 -> 6
            vault < 10 -> 7
            vault < 13 -> 8
            vault < 16 -> 9
            else -> 10
        }

        /** Guesses allowed for a word of [length] letters. */
        fun guessesFor(length: Int) = when {
            length <= 6 -> MAX_GUESSES
            length <= 8 -> 5
            else -> 4
        }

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
