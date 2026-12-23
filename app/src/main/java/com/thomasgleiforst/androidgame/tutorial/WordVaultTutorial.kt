package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.wordvault.Mark
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

private val Gold = Color(0xFFE0B354)
private val Right = Color(0xFF3FA372)
private val Close = Color(0xFFC9892B)
private val Wrong = Color(0xFF39404A)
private val Dim = Color(0xFF9AA5B1)

/** The words in the pictures. A test checks the game accepts them all. */
internal object VaultWords {
    const val SECRET = "lamp"
    const val GUESS = "mail"
}

private fun color(mark: Mark) = when (mark) {
    Mark.CORRECT -> Right
    Mark.PRESENT -> Close
    else -> Wrong
}

/** A row of four letter tiles starting at [x]. Letters past [shown] stay face down. */
private fun Stage.word(word: String, x: Float, y: Float, size: Float, shown: Float = 4f, typed: Int = 4) {
    val marks = WordVaultState.markGuess(word, VaultWords.SECRET)
    word.forEachIndexed { i, c ->
        val left = x + i * (size + 1.5f)
        val turned = shown >= i + 1
        box(left, y, size, size, if (turned) color(marks[i]) else Color(0xFF1E232B))
        if (!turned) box(left, y, size, size, Color(0xFF6B7686), outline = 0.5f)
        if (i < typed) label(c.uppercase(), left + size / 2f, y + size / 2f, size * 0.55f)
    }
}

private fun Stage.key(x: Float, y: Float, color: Color) {
    disc(x, y, 2.6f, color, outline = 1.3f)
    line(x + 3f, y, x + 9f, y, color, 1.3f)
    line(x + 6.5f, y, x + 6.5f, y + 2.2f, color, 1.3f)
    line(x + 9f, y, x + 9f, y + 2.2f, color, 1.3f)
}

private fun Stage.keys(count: Int, y: Float) {
    for (i in 0 until WordVaultState.START_KEYS) key(28f + i * 17f, y, if (i < count) Gold else Color(0x33FFFFFF))
}

internal val wordVaultTutorial = listOf(
    TutorialStep(
        "Guess the secret word",
        "Each vault hides a word. Type any real word of the right length and press Enter. You get " +
            "${WordVaultState.MAX_GUESSES} guesses per vault.",
        seconds = 4f,
    ) { t ->
        word(VaultWords.GUESS, 22.5f, 10f, 12.5f, shown = part(t, 2.2f, 3.2f) * 4f, typed = (t / 0.35f).toInt())
        repeat(4) { i -> box(22.5f + i * 14f, 25f, 12.5f, 12.5f, Color(0xFF3A424E), outline = 0.5f) }
        box(32f, 45f, 36f, 10f, Color(0xFF5A6472), round = 2f)
        label("Enter", 50f, 50f, 5f)
        if (t < 2.6f) finger(62f, 52f, down = t in 1.9f..2.3f)
    },
    TutorialStep(
        "Read the colours",
        "Green: right letter, right place. Orange: the letter is in the word, but somewhere else. Grey: the letter isn't " +
            "in the word at all.",
        seconds = 4.5f,
    ) { t ->
        word(VaultWords.GUESS, 22.5f, 6f, 12.5f)
        listOf(Triple(Right, "A is in the right place", 0.4f), Triple(Close, "M and L go somewhere else", 1.3f), Triple(Wrong, "There's no I", 2.2f))
            .forEachIndexed { i, (color, text, at) ->
                val k = part(t, at, at + 0.4f)
                box(14f, 26f + i * 10.5f, 7f, 7f, color.fade(k))
                label(text, 59f, 29.5f + i * 10.5f, 4.2f, Color.White.fade(k))
            }
    },
    TutorialStep(
        "Crack it for points",
        "Use the clues to work out the word. Fewer guesses and longer words score more, and cracking vaults in a row raises " +
            "your multiplier up to x3.",
        seconds = 4f,
    ) { t ->
        word(VaultWords.GUESS, 22.5f, 6f, 12.5f)
        word(VaultWords.SECRET, 22.5f, 21f, 12.5f, shown = part(t, 1.4f, 2.2f) * 4f, typed = (t / 0.3f).toInt())
        if (t > 2.3f) label("Cracked!  +200", 50f, 46f, 8f, Gold)
    },
    TutorialStep(
        "Look after your keys",
        "Failing a vault costs one of your ${WordVaultState.START_KEYS} keys, and the run ends when they're gone. Crack a vault " +
            "in 3 guesses or fewer, without hints, to win a key back.",
        seconds = 4.5f,
    ) { t ->
        val lost = t in 1.2f..2.9f
        keys(if (lost) 2 else 3, 22f)
        when {
            lost -> label("Vault failed: -1 key", 50f, 42f, 6f, Color(0xFFEF9A9A))
            t > 2.9f -> label("Cracked in 3: +1 key", 50f, 42f, 6f, Color(0xFF7FD3A8))
            else -> label("3 keys to start", 50f, 42f, 6f, Dim)
        }
    },
    TutorialStep(
        "Stuck? Take a hint",
        "A hint puts one letter in place, but it costs a key and halves what the vault is worth. You can't use one on your " +
            "last key.",
        seconds = 4f,
    ) { t ->
        val used = t > 1.4f
        repeat(4) { i ->
            val on = used && i == 2
            box(22.5f + i * 14f, 6f, 12.5f, 12.5f, if (on) Right else Color(0xFF3A424E), outline = 0.7f)
            if (on) label("M", 28.75f + i * 14f, 12.25f, 7f, Right)
        }
        keys(if (used) 2 else 3, 29f)
        box(29f, 43f, 42f, 11f, Color(0xFF2A313B), round = 5f)
        label("Hint (1 key)", 50f, 48.5f, 5f, Gold)
        if (t < 2f) finger(66f, 51f, down = t in 1.1f..1.5f)
    },
)
