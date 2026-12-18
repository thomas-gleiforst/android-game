package com.thomasgleiforst.androidgame.alchemy

/** The ways one word can turn into the next. */
enum class Move(val label: String, val symbol: String) {
    CHANGE("Change a letter", "↻"),
    ADD("Add a letter", "+"),
    DROP("Drop a letter", "−"),
    SHUFFLE("Shuffle", "⇄"),
}

/**
 * Every word the game accepts, and the links between them. Two words are linked when one
 * turns into the other with a single [Move]. [common] words are the familiar ones that
 * puzzles and hints are built from; [valid] words are accepted from the player as well.
 * All words are lower case, [MIN_LENGTH] to [MAX_LENGTH] letters.
 */
class WordGraph(common: Collection<String>, valid: Collection<String>) {
    val common: Set<String> = clean(common).toHashSet()
    private val all: Set<String> = (clean(valid) + this.common).toHashSet()
    private val byLetters: Map<String, List<String>> = all.groupBy(::letters)

    fun isWord(word: String) = word in all
    fun isCommon(word: String) = word in common

    /** Every word one move away from [word]. */
    fun neighbours(word: String, commonOnly: Boolean = false): List<String> {
        val pool = if (commonOnly) common else all
        val out = LinkedHashSet<String>()
        val chars = word.toCharArray()
        for (i in chars.indices) {
            val keep = chars[i]
            for (c in 'a'..'z') {
                if (c == keep) continue
                chars[i] = c
                val w = String(chars)
                if (w in pool) out += w
            }
            chars[i] = keep
        }
        if (word.length > MIN_LENGTH) {
            for (i in word.indices) {
                val w = word.removeRange(i, i + 1)
                if (w in pool) out += w
            }
        }
        if (word.length < MAX_LENGTH) {
            for (i in 0..word.length) {
                for (c in 'a'..'z') {
                    val w = word.substring(0, i) + c + word.substring(i)
                    if (w in pool) out += w
                }
            }
        }
        byLetters[letters(word)]?.forEach { if (it != word && it in pool) out += it }
        return out.toList()
    }

    /** How many moves each common word is from [to], going through common words only. */
    fun commonDistances(to: String, maxDepth: Int = 30): Map<String, Int> {
        val dist = hashMapOf(to to 0)
        val queue = ArrayDeque(listOf(to))
        while (queue.isNotEmpty()) {
            val w = queue.removeFirst()
            val d = dist.getValue(w)
            if (d >= maxDepth) continue
            for (n in neighbours(w, commonOnly = true)) {
                if (n !in dist) { dist[n] = d + 1; queue += n }
            }
        }
        return dist
    }

    /**
     * A shortest path from [from] to [to] (both included), preferring common words: first
     * through common words only, then through any words up to [anyDepth] moves.
     */
    fun path(from: String, to: String, anyDepth: Int = 4): List<String>? {
        if (from == to) return listOf(from)
        val dist = commonDistances(to)
        // [from] may be an unusual word the player found: step from it onto the common words.
        val start = neighbours(from).filter { it in dist }.minByOrNull { dist.getValue(it) }
        if (start != null) {
            val path = mutableListOf(from, start)
            while (path.last() != to) {
                val here = path.last()
                path += neighbours(here, commonOnly = true).plus(to).filter { dist[it] == dist.getValue(here) - 1 && it != here }
                    .firstOrNull { it == to || isCommon(it) } ?: return null
            }
            return path
        }
        return anyPath(from, to, anyDepth)
    }

    /** Breadth-first search through every word, both ends at once. */
    private fun anyPath(from: String, to: String, maxDepth: Int): List<String>? {
        val fromParent = hashMapOf<String, String?>(from to null)
        val toParent = hashMapOf<String, String?>(to to null)
        var fromFront = listOf(from)
        var toFront = listOf(to)
        repeat(maxDepth) {
            val forward = fromFront.size <= toFront.size
            val (front, parents, others) = if (forward) Triple(fromFront, fromParent, toParent) else Triple(toFront, toParent, fromParent)
            val next = mutableListOf<String>()
            for (w in front) {
                for (n in neighbours(w)) {
                    if (n in parents) continue
                    parents[n] = w
                    if (n in others) {
                        val a = generateSequence(n) { fromParent[it] }.toList().reversed()
                        val b = generateSequence(toParent[n]) { toParent[it] }.toList()
                        return a + b
                    }
                    next += n
                }
            }
            if (forward) fromFront = next else toFront = next
            if (next.isEmpty()) return null
        }
        return null
    }

    /** Whether [to] can be reached from [from] in [moves] moves or fewer, through any words. */
    fun reachableWithin(from: String, to: String, moves: Int): Boolean =
        from == to || (moves > 0 && anyPath(from, to, moves) != null)

    /** Which move turns [from] into [to], or null if it takes more than one. */
    fun moveBetween(from: String, to: String): Move? = classify(from, to)

    companion object {
        const val MIN_LENGTH = 4
        const val MAX_LENGTH = 6

        private fun clean(words: Collection<String>) = words.asSequence().map { it.trim().lowercase() }
            .filter { it.length in MIN_LENGTH..MAX_LENGTH && it.all { c -> c in 'a'..'z' } }
            .distinct().toList()

        private fun letters(word: String) = String(word.toCharArray().apply { sort() })

        /** Reads one word per line. */
        fun fromText(common: String, valid: String) = WordGraph(common.lines(), valid.lines())

        fun classify(from: String, to: String): Move? {
            if (from == to) return null
            return when (to.length - from.length) {
                0 -> {
                    val diffs = from.indices.count { from[it] != to[it] }
                    when {
                        diffs == 1 -> Move.CHANGE
                        letters(from) == letters(to) -> Move.SHUFFLE
                        else -> null
                    }
                }
                1 -> if (to.indices.any { to.removeRange(it, it + 1) == from }) Move.ADD else null
                -1 -> if (from.indices.any { from.removeRange(it, it + 1) == to }) Move.DROP else null
                else -> null
            }
        }
    }
}
