package com.thomasgleiforst.androidgame.wordvault

import com.thomasgleiforst.androidgame.wordvault.Mark.ABSENT
import com.thomasgleiforst.androidgame.wordvault.Mark.CORRECT
import com.thomasgleiforst.androidgame.wordvault.Mark.PRESENT
import com.thomasgleiforst.androidgame.wordvault.WordVaultState.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class WordVaultStateTest {
    private val small = WordBank(
        answers = listOf("lamp", "cold", "stone", "crane", "planet", "garden", "kitchen", "mountain", "adventure", "basketball"),
        valid = listOf("lamb", "cart", "stony", "abcd"),
    )

    private fun WordVaultState.guess(word: String): Boolean {
        repeat(input.length) { backspace() }
        word.forEach { type(it) }
        return enter()
    }

    /** A valid word that isn't the secret. */
    private fun WordVaultState.wrong(): String =
        listOf("abcd", "lamb", "stony", "stone", "crane", "planet", "garden").first { it.length == length && it != secret }

    @Test
    fun repeatedLettersAreMarkedOnlyAsOftenAsTheyAppear() {
        // "there" has two e's: the last one is exact, so only one more e can be close.
        assertEquals(listOf(PRESENT, ABSENT, PRESENT, ABSENT, CORRECT), WordVaultState.markGuess("eerie", "there"))
        assertEquals(listOf(CORRECT, CORRECT, CORRECT, CORRECT), WordVaultState.markGuess("lamp", "lamp"))
        assertEquals(listOf(ABSENT, CORRECT, ABSENT, ABSENT), WordVaultState.markGuess("aabb", "xayy"))
        assertEquals(listOf(PRESENT, ABSENT, ABSENT, ABSENT), WordVaultState.markGuess("abbb", "xxxa"))
    }

    @Test
    fun wordsKeepGettingLonger() {
        val s = zen(1)
        val lengths = mutableListOf<Int>()
        repeat(62) {
            lengths += s.length
            assertTrue(s.guess(s.secret))
            s.next()
        }
        assertEquals(List(62) { minOf(5 + it / 10, 10) }, lengths)
    }

    @Test
    fun rejectsWrongLengthAndUnknownWordsWithoutUsingAGuess() {
        val s = zen(2)
        assertFalse(s.guess("ston"))
        assertFalse(s.guess("zzzzz"))
        assertEquals(0, s.guesses.size)
        assertEquals(2, s.rejectCount)
        assertTrue(s.guess("stony"))
        assertEquals(1, s.guesses.size)
    }

    @Test
    fun crackingScoresMoreForFewerGuessesAndStreaks() {
        val s = zen(3)
        s.guess(s.secret)
        assertEquals(Phase.CRACKED, s.phase)
        assertEquals(6 * 5 * 10, s.lastPoints)
        s.next()
        s.guess(s.secret)
        assertEquals((6 * 5 * 10 * 1.5f).toInt(), s.lastPoints)
        assertEquals(2, s.streak)
    }

    @Test
    fun failingCostsAKeyAndThreeFailsEndTheRun() {
        val s = zen(4)
        repeat(3) { round ->
            repeat(WordVaultState.MAX_GUESSES) { s.guess(s.wrong()) }
            assertEquals(2 - round, s.keys)
            if (round < 2) {
                assertEquals(Phase.FAILED, s.phase)
                s.next()
            }
        }
        assertTrue(s.isGameOver)
        s.reset()
        assertEquals(3, s.keys)
        assertEquals(Phase.PLAYING, s.phase)
    }

    @Test
    fun quickCrackWinsBackAKey() {
        val s = zen(5)
        repeat(WordVaultState.MAX_GUESSES) { s.guess(s.wrong()) }
        s.next()
        assertEquals(2, s.keys)
        s.guess(s.wrong())
        s.guess(s.secret)
        assertTrue(s.lastKeyWon)
        assertEquals(3, s.keys)
    }

    private fun zen(seed: Int) = WordVaultState(small, Random(seed)).apply { timed = false }

    /** A timed run with the clock already going. */
    private fun timed(seed: Int) = WordVaultState(small, Random(seed)).apply { timed = true; type('a'); backspace() }

    @Test
    fun theClockStartsWithTheFirstLetterAndStopsBetweenVaults() {
        val s = WordVaultState(small, Random(20))
        assertTrue(s.timed) // Timed is the default.
        s.update(10f)
        assertEquals(WordVaultState.START_SECONDS, s.timeLeft)
        assertFalse(s.hasProgress)
        s.type('a')
        s.update(10f)
        assertEquals(WordVaultState.START_SECONDS - 10, s.timeLeft)
        assertTrue(s.hasProgress)
        s.timed = false // Can't switch once started.
        assertTrue(s.timed)
        s.paused = true
        s.update(10f)
        s.paused = false
        s.guess(s.secret)
        s.update(10f)
        // 50 seconds for the first vault and 5 for each of the 5 guesses to spare.
        assertEquals(75, s.lastBonus)
        assertEquals(WordVaultState.START_SECONDS - 10 + 75, s.timeLeft)
    }

    @Test
    fun nothingCanBePlayedWhilePaused() {
        val s = timed(23)
        s.type('s')
        s.paused = true
        s.type('t'); s.backspace(); s.select(0)
        assertFalse(s.enter())
        assertFalse(s.canHint)
        assertEquals("s", s.input)
        assertEquals(-1, s.selected)
        assertEquals(0, s.rejectCount)
    }

    @Test
    fun aTypedLetterCanBeChangedOnItsOwn() {
        val s = zen(24)
        "stome".forEach { s.type(it) }
        s.select(3)
        s.type('n')
        assertEquals("stone", s.input)
        assertEquals(-1, s.selected)
        // Tapping it again lets go, and places with no letter yet can't be picked.
        s.select(1); s.select(1); s.select(7)
        assertEquals(-1, s.selected)
        // Taking a letter out leaves a gap.
        s.select(1)
        s.backspace()
        assertEquals("s_one", s.input)
        assertFalse(s.enter())
        // It stays picked, so the next letter goes there.
        s.type('t')
        assertEquals("stone", s.input)
        s.select(4)
        s.backspace()
        assertEquals("ston", s.input)
        s.type('e')
        assertTrue(s.enter())
        assertEquals(listOf("stone"), s.guesses)
    }

    @Test
    fun gapsAreSaved() {
        val s = zen(26)
        "crane".forEach { s.type(it) }
        s.select(2)
        s.backspace()
        val t = zen(27)
        assertTrue(t.loadFromString(s.saveToString()))
        assertEquals("cr_ne", t.input)
        t.type('a')
        assertEquals("crane", t.input)
    }

    @Test
    fun timedRunsHaveNoKeysAndEndWithTheClock() {
        val s = timed(21)
        repeat(5) {
            repeat(WordVaultState.MAX_GUESSES) { s.guess(s.wrong()) }
            assertEquals(Phase.FAILED, s.phase)
            s.next()
        }
        assertEquals(WordVaultState.START_SECONDS, s.timeLeft)
        s.hint()
        assertEquals(WordVaultState.START_SECONDS - WordVaultState.HINT_SECONDS, s.timeLeft)
        assertEquals(3, s.keys)
        s.update(s.timeLeft - 5)
        assertFalse(s.canHint)
        assertTrue(s.hintTooDear)
        s.update(6f)
        assertTrue(s.isGameOver)
        s.reset()
        assertTrue(s.timed) // The mode sticks for the next run.
        assertEquals(WordVaultState.START_SECONDS, s.timeLeft)
    }

    @Test
    fun timeBonusShrinks() {
        assertEquals(50, WordVaultState.timeBonus(0, 0))
        assertEquals(40, WordVaultState.timeBonus(20, 2))
        assertEquals(15, WordVaultState.timeBonus(60, 0))
    }

    @Test
    fun timedSavesRoundTripAndOldSavesAreZen() {
        val s = timed(22)
        s.guess(s.secret); s.next()
        s.type('c')
        s.update(12.5f)
        val t = WordVaultState(small, Random(99))
        assertTrue(t.loadFromString(s.saveToString()))
        assertTrue(t.timed)
        assertEquals(s.timeLeft, t.timeLeft)
        assertEquals(s.saveToString(), t.saveToString())
        // Version 1: vault 2, still guessing "lamp", from when the first words had 4 letters.
        assertTrue(t.loadFromString("1 0 240 3 1 1 1 240 0 4 11 0 12 15 0 0 0"))
        assertFalse(t.timed)
        assertEquals("lamp", t.secret)
        assertEquals(240, t.score)
        t.timed = true
        assertFalse(t.timed)
    }

    @Test
    fun hintsRevealLettersCostKeysAndHalvePoints() {
        val s = zen(6)
        assertEquals(6 * 5 * 10, s.pointsIfCrackedNext())
        assertEquals(6 * 5 * 10 / 2, s.pointsIfCrackedNext(hints = 1))
        s.hint()
        assertEquals(2, s.keys)
        assertEquals(6 * 5 * 10 / 2, s.pointsIfCrackedNext())
        assertEquals(1, s.hinted.size)
        assertEquals(CORRECT, s.keyMarks()[s.secret[s.hinted.first()]])
        s.hint()
        assertEquals(1, s.keys)
        // The last key can't be spent on a hint.
        assertFalse(s.canHint)
        assertTrue(s.hintTooDear)
        s.hint()
        assertEquals(2, s.hinted.size)
        assertEquals(1, s.keys)
        // A quick crack with a hint doesn't win a key back.
        s.guess(s.secret)
        assertFalse(s.lastKeyWon)
        assertEquals(1, s.keys)
        assertEquals(6 * 5 * 10 / 4, s.lastPoints)
    }

    @Test
    fun saveRoundTrips() {
        val s = zen(7)
        s.guess(s.secret); s.next()
        s.guess(s.wrong())
        s.hint()
        s.type('c'); s.type('o')
        val saved = s.saveToString()
        val t = WordVaultState(small, Random(99))
        assertTrue(t.loadFromString(saved))
        assertEquals(saved, t.saveToString())
        assertEquals(s.secret, t.secret)
        assertEquals("co", t.input)
        assertTrue(t.hasProgress)
        assertFalse(WordVaultState(small).loadFromString("1 2 3"))
    }

    @Test
    fun saveRoundTripsWithTheLongestWord() {
        val s = zen(9)
        while (s.length < WordVaultState.LENGTHS.last) { s.guess(s.secret); s.next() }
        repeat(s.length) { s.type('a') }
        val t = WordVaultState(small, Random(99))
        assertTrue(t.loadFromString(s.saveToString()))
        assertEquals("basketball", t.secret)
        assertEquals("aaaaaaaaaa", t.input)
    }

    @Test
    fun bundledWordListsAreUsable() {
        val dir = listOf(File("src/main/assets/words"), File("app/src/main/assets/words")).first { it.isDirectory }
        val bank = WordBank.load { File(dir, it).readText() }
        for (n in WordVaultState.LENGTHS) {
            assertTrue("few $n-letter answers", bank.answers(n).size > 400)
            assertTrue(bank.answers(n).all { bank.isWord(it) })
        }
        assertTrue(bank.isWord("crane"))
        assertFalse(bank.isWord("xqzt"))
        // A bot that guesses blindly still finishes a run.
        val s = WordVaultState(bank, Random(8)).apply { timed = false }
        var vaults = 0
        while (!s.isGameOver && vaults < 50) {
            val pool = bank.answers(s.length)
            while (s.phase == Phase.PLAYING) {
                val known = s.guesses
                val candidate = pool.firstOrNull { w -> w !in known && known.all { g -> WordVaultState.markGuess(g, w) == s.marks(g) } }!!
                s.guess(candidate)
            }
            if (!s.isGameOver) s.next()
            vaults++
        }
        assertNotEquals(0, s.score)
    }
}
