package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.wordvault.Mark
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

private val Gold = Color(0xFFE0B354)
private val Right = Color(0xFF3FA372)
private val Close = Color(0xFFC9892B)
private val Wrong = Color(0xFF39404A)
private val Dim = Color(0xFF9AA5B1)
private val Back = Color(0xFF13161C)
private val Empty = Color(0xFF1E232B)
private val Edge = Color(0xFF3A424E)
private val Typed = Color(0xFF6B7686)

/** The words in the pictures. A test checks the game accepts them all. */
internal object VaultWords {
    const val SECRET = "plant"
    const val GUESS = "pearl"
}

private fun color(mark: Mark) = when (mark) {
    Mark.CORRECT -> Right
    Mark.PRESENT -> Close
    else -> Wrong
}

/** A tile like the game's. With no [edge] it's a turned over one, filled with its colour. */
private fun Stage.tile(x: Float, y: Float, size: Float, fill: Color = Empty, edge: Color? = Edge) {
    box(x, y, size, size, fill, round = size * 0.11f)
    if (edge != null) box(x, y, size, size, edge, round = size * 0.11f, outline = size * 0.04f)
}

/** A row of letter tiles starting at [x]. Letters past [shown] stay face down. */
private fun Stage.word(word: String, x: Float, y: Float, size: Float, shown: Float = 5f, typed: Int = 5) {
    val marks = WordVaultState.markGuess(word, VaultWords.SECRET)
    word.forEachIndexed { i, c ->
        val left = x + i * (size + 1.5f)
        val turned = shown >= i + 1
        if (turned) tile(left, y, size, color(marks[i]), edge = null) else tile(left, y, size, edge = if (i < typed) Typed else Edge)
        if (i < typed) label(c.uppercase(), left + size / 2f, y + size / 2f, size * 0.5f)
    }
}

private fun Stage.keys(count: Int, y: Float) {
    for (i in 0 until WordVaultState.START_KEYS) label("\uD83D\uDD11", 34f + i * 16f, y, 11f, Color.White.copy(alpha = if (i < count) 1f else 0.18f))
}

/** Guessing works the same in both versions. */
private val guessingSteps = listOf(
    TutorialStep(
        "Guess the secret word",
        "Each vault hides a word. Type any real word of the right length and press Enter. Tap a letter you typed to change just that one. You get " +
            "${WordVaultState.MAX_GUESSES} guesses per vault.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        word(VaultWords.GUESS, 16f, 10f, 12.5f, shown = part(t, 2.2f, 3.2f) * 5f, typed = (t / 0.35f).toInt())
        repeat(5) { i -> tile(16f + i * 14f, 24f, 12.5f) }
        box(32f, 45f, 36f, 11f, Gold.copy(alpha = 0.85f), round = 1.6f)
        label("Enter", 50f, 50.5f, 5f, Back)
        if (t < 2.6f) finger(62f, 52f, down = t in 1.9f..2.3f)
    },
    TutorialStep(
        "Read the colours",
        "Green: right letter, right place. Orange: the letter is in the word, but somewhere else. Grey: the letter isn't " +
            "in the word at all.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        word(VaultWords.GUESS, 16f, 6f, 12.5f)
        listOf(Triple(Right, "P and A are in the right place", 0.4f), Triple(Close, "L goes somewhere else", 1.3f), Triple(Wrong, "There's no E or R", 2.2f))
            .forEachIndexed { i, (color, text, at) ->
                val k = part(t, at, at + 0.4f)
                box(14f, 26f + i * 10.5f, 7f, 7f, color.fade(k))
                label(text, 59f, 29.5f + i * 10.5f, 4.2f, Color.White.fade(k))
            }
    },
    TutorialStep(
        "Crack it for points",
        "Fewer guesses score more. So do longer words, and they grow by a letter every ten vaults. Crack vaults in a row " +
            "to raise your multiplier up to x3.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        word(VaultWords.GUESS, 16f, 6f, 12.5f)
        word(VaultWords.SECRET, 16f, 20f, 12.5f, shown = part(t, 1.4f, 2.2f) * 5f, typed = (t / 0.3f).toInt())
        if (t > 2.3f) label("Cracked! +250", 50f, 46f, 8f, Right)
    },
)

internal val wordVaultTutorial = guessingSteps + listOf(
    TutorialStep(
        "Race the clock",
        "Every vault you crack wins time, and more if you have guesses to spare. You win a little less each vault. The run " +
            "ends when the clock does.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val cracked = t > 2f
        // The start of a run, then the time a quick crack of the first vault wins.
        val left = (WordVaultState.START_SECONDS - 60 - minOf(t, 2f)).toInt() + if (cracked) WordVaultState.timeBonus(0, 3) else 0
        label("%d:%02d".format(left / 60, left % 60), 50f, 11f, 11f, Gold)
        word(VaultWords.SECRET, 16f, 23f, 12.5f, shown = part(t, 1.2f, 2f) * 5f)
        if (cracked) label("Cracked! +${WordVaultState.timeBonus(0, 3)}s", 50f, 46f, 8f, Right)
    },
    hintStep(timed = true),
)

internal val wordVaultZenTutorial = guessingSteps + listOf(
    TutorialStep(
        "Look after your keys",
        "There's no clock. Failing a vault costs one of your ${WordVaultState.START_KEYS} keys, and the run ends when they're gone. Crack a vault " +
            "in 3 guesses or fewer, without hints, to win a key back.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val lost = t in 1.2f..2.9f
        keys(if (lost) 2 else 3, 22f)
        when {
            lost -> label("Locked out: −1 key", 50f, 42f, 6f, Close)
            t > 2.9f -> label("Cracked in 3: +1 key", 50f, 42f, 6f, Right)
            else -> label("3 keys to start", 50f, 42f, 6f, Dim)
        }
    },
    hintStep(timed = false),
)

private fun hintStep(timed: Boolean) = TutorialStep(
    "Stuck? Take a hint",
    "A hint puts one letter in place, but it halves what the vault is worth. It also " +
        if (timed) "takes ${WordVaultState.HINT_SECONDS} seconds off the clock." else "costs a key. You can't use one on your last key.",
    seconds = 4f,
) { t ->
    backdrop(Back)
    val used = t > 1.4f
    repeat(5) { i ->
        val on = used && i == 2
        tile(16f + i * 14f, 6f, 12.5f, edge = if (on) Right else Edge)
        if (on) label("A", 22.25f + i * 14f, 12.25f, 7f, Right)
    }
    if (timed) {
        val left = 125 - t.toInt() - if (used) WordVaultState.HINT_SECONDS else 0
        label("%d:%02d".format(left / 60, left % 60), 50f, 30f, 11f, Gold)
    } else keys(if (used) 2 else 3, 29f)
    box(29f, 43f, 42f, 11f, Color(0xFF2A313B), round = 5.5f)
    label(if (timed) "Hint (−${WordVaultState.HINT_SECONDS}s)" else "Hint (1 key)", 50f, 48.5f, 5f, Gold)
    if (t < 2f) finger(66f, 51f, down = t in 1.1f..1.5f)
}
