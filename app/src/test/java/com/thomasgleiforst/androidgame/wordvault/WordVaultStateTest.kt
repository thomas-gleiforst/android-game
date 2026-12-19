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
        answers = listOf("lamp", "cold", "stone", "crane", "planet", "garden"),
        valid = listOf("lamb", "cart", "stony", "abcd"),
    )

    private fun WordVaultState.guess(word: String): Boolean {
        repeat(input.length) { backspace() }
        word.forEach { type(it) }
        return enter()
    }

    /** A valid word that isn't the secret. */
    private fun WordVaultState.wrong(): String =
        listOf("abcd", "lamb", "stony", "stone", "planet", "garden").first { it.length == length && it != secret }

    @Test
    fun repeatedLettersAreMarkedOnlyAsOftenAsTheyAppear() {
        // "there" has two e's: the last one is exact, so only one more e can be close.
        assertEquals(listOf(PRESENT, ABSENT, PRESENT, ABSENT, CORRECT), WordVaultState.markGuess("eerie", "there"))
        assertEquals(listOf(CORRECT, CORRECT, CORRECT, CORRECT), WordVaultState.markGuess("lamp", "lamp"))
        assertEquals(listOf(ABSENT, CORRECT, ABSENT, ABSENT), WordVaultState.markGuess("aabb", "xayy"))
        assertEquals(listOf(PRESENT, ABSENT, ABSENT, ABSENT), WordVaultState.markGuess("abbb", "xxxa"))
    }

    @Test
    fun firstVaultsAreShortThenGrow() {
        val s = WordVaultState(small, Random(1))
        val lengths = mutableListOf<Int>()
        repeat(12) {
            lengths += s.length
            assertTrue(s.guess(s.secret))
            s.next()
        }
        assertEquals(listOf(4, 4, 5, 5, 5), lengths.take(5))
        assertTrue(lengths.drop(5).all { it == 5 || it == 6 })
    }

    @Test
    fun rejectsWrongLengthAndUnknownWordsWithoutUsingAGuess() {
        val s = WordVaultState(small, Random(2))
        assertFalse(s.guess("lam"))
        assertFalse(s.guess("zzzz"))
        assertEquals(0, s.guesses.size)
        assertEquals(2, s.rejectCount)
        assertTrue(s.guess("abcd"))
        assertEquals(1, s.guesses.size)
    }

    @Test
    fun crackingScoresMoreForFewerGuessesAndStreaks() {
        val s = WordVaultState(small, Random(3))
        s.guess(s.secret)
        assertEquals(Phase.CRACKED, s.phase)
        assertEquals(6 * 4 * 10, s.lastPoints)
        s.next()
        s.guess(s.secret)
        assertEquals((6 * 4 * 10 * 1.5f).toInt(), s.lastPoints)
        assertEquals(2, s.streak)
    }

    @Test
    fun failingCostsAKeyAndThreeFailsEndTheRun() {
        val s = WordVaultState(small, Random(4))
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
        val s = WordVaultState(small, Random(5))
        repeat(WordVaultState.MAX_GUESSES) { s.guess(s.wrong()) }
        s.next()
        assertEquals(2, s.keys)
        s.guess(s.wrong())
        s.guess(s.secret)
        assertTrue(s.lastKeyWon)
        assertEquals(3, s.keys)
    }

    @Test
    fun hintsRevealLettersCostKeysAndHalvePoints() {
        val s = WordVaultState(small, Random(6))
        assertEquals(6 * 4 * 10, s.pointsIfCrackedNext())
        assertEquals(6 * 4 * 10 / 2, s.pointsIfCrackedNext(hints = 1))
        s.hint()
        assertEquals(2, s.keys)
        assertEquals(6 * 4 * 10 / 2, s.pointsIfCrackedNext())
        assertEquals(1, s.hinted.size)
        assertEquals(CORRECT, s.keyMarks()[s.secret[s.hinted.first()]])
        s.hint()
        assertEquals(1, s.keys)
        // The last key can't be spent on a hint.
        assertFalse(s.canHint)
        assertTrue(s.hintBlockedByKeys)
        s.hint()
        assertEquals(2, s.hinted.size)
        assertEquals(1, s.keys)
        // A quick crack with a hint doesn't win a key back.
        s.guess(s.secret)
        assertFalse(s.lastKeyWon)
        assertEquals(1, s.keys)
        assertEquals(6 * 4 * 10 / 4, s.lastPoints)
    }

    @Test
    fun saveRoundTrips() {
        val s = WordVaultState(small, Random(7))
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
    fun bundledWordListsAreUsable() {
        val dir = listOf(File("src/main/assets/words"), File("app/src/main/assets/words")).first { it.isDirectory }
        val bank = WordBank.fromText(File(dir, "answers.txt").readText(), File(dir, "valid.txt").readText())
        for (n in WordVaultState.LENGTHS) {
            assertTrue("few $n-letter answers", bank.answers(n).size > 500)
            assertTrue(bank.answers(n).all { bank.isWord(it) })
        }
        assertTrue(bank.isWord("crane"))
        assertFalse(bank.isWord("xqzt"))
        // A bot that guesses blindly still finishes a run.
        val s = WordVaultState(bank, Random(8))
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
