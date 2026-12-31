package com.thomasgleiforst.androidgame.play

/**
 * Everything a cloud save holds: best scores, the Hill Rider garage and seen tutorials as [ints]
 * (keys start with the store's name, like "scores/DODGE"), and unfinished games as [runs].
 *
 * Every upload gets a new [id] and lists the ones it was built on in [history]. That's how a
 * device can tell whether the cloud already includes what it last uploaded.
 */
data class CloudSave(
    val appVersion: Int,
    /** When the device that wrote this was last played on, to settle conflicts. */
    val playedAt: Long,
    val ints: Map<String, Int>,
    val runs: Map<String, String>,
    val id: String = "",
    val history: List<String> = emptyList(),
) {
    fun sameProgress(other: CloudSave?) = other != null && ints == other.ints && runs == other.runs

    /** Whether this save is [other], or was built on top of it. */
    fun includes(other: CloudSave) = other.id.isNotEmpty() && (id == other.id || other.id in history)

    fun encode(): String = buildString {
        append(HEADER).append('\n')
        append("version\t").append(appVersion).append('\n')
        append("played\t").append(playedAt).append('\n')
        append("id\t").append(id).append('\n')
        history.forEach { append("past\t").append(it).append('\n') }
        ints.toSortedMap().forEach { (k, v) -> append("int\t").append(k).append('\t').append(v).append('\n') }
        runs.toSortedMap().forEach { (k, v) -> append("run\t").append(k).append('\t').append(v).append('\n') }
        append(END)
    }

    companion object {
        private const val HEADER = "game-labs-save 1"
        private const val END = "end"
        private const val HISTORY = 40

        /** Reads an encoded save, or returns null if it's damaged or in a format this app doesn't know. */
        fun decode(text: String): CloudSave? = try {
            val lines = text.split('\n')
            require(lines.first() == HEADER && lines.last() == END)
            var version = 0
            var played = 0L
            var id = ""
            val history = mutableListOf<String>()
            val ints = mutableMapOf<String, Int>()
            val runs = mutableMapOf<String, String>()
            for (line in lines.subList(1, lines.size - 1)) {
                val part = line.split('\t', limit = 3)
                when (part[0]) {
                    "version" -> version = part[1].toInt()
                    "played" -> played = part[1].toLong()
                    "id" -> id = part[1]
                    "past" -> history += part[1]
                    "int" -> ints[part[1]] = part[2].toInt()
                    "run" -> runs[part[1]] = part[2]
                }
            }
            CloudSave(version, played, ints, SplitModes.fix(runs), id, history)
        } catch (_: Exception) {
            null
        }

        /**
         * Combines two devices' progress. [base] is the last save both were built on, or null if
         * that isn't known. What only one side changed since then is taken from that side. When
         * both did: bests, unlocks and picked-up coins are combined, wallets and counters add up
         * what each side gained and spent, and cars and unfinished games come from the side
         * played last. Without a base, wallets take the larger amount, so coins never double.
         */
        fun merge(base: CloudSave?, a: CloudSave, b: CloudSave, id: String): CloudSave {
            val newer = if (a.playedAt >= b.playedAt) a else b
            val ints = mutableMapOf<String, Int>()
            for (key in a.ints.keys + b.ints.keys) {
                if (carOf(key) != null) continue
                val x = a.ints[key]
                val y = b.ints[key]
                ints[key] = if (x == null || y == null) x ?: y!! else when {
                    x == y -> x
                    CHOICE.matches(key) -> when (base?.ints?.get(key)) {
                        x -> y
                        y -> x
                        else -> newer.ints.getValue(key)
                    }
                    COUNTER.matches(key) ->
                        if (base == null) maxOf(x, y) else (x + y - (base.ints[key] ?: 0)).coerceAtLeast(0)
                    key.startsWith("garage/coins_taken_") -> x or y
                    else -> maxOf(x, y)
                }
            }
            mergeCars(base, a, b, newer, ints)

            val runs = mutableMapOf<String, String>()
            for (key in a.runs.keys + b.runs.keys) {
                val x = a.runs[key]
                val y = b.runs[key]
                val run = when {
                    x == y -> x
                    // Nothing to say whether a missing run was finished or never started.
                    base == null -> if (x == null || y == null) x ?: y else newer.runs[key]
                    x == base.runs[key] -> y
                    y == base.runs[key] -> x
                    else -> newer.runs[key]
                }
                if (run != null) runs[key] = run
            }
            val history = (a.history + a.id + b.history + b.id).filter { it.isNotEmpty() }.distinct()
            return CloudSave(maxOf(a.appVersion, b.appVersion), newer.playedAt, ints, runs, id, history.takeLast(HISTORY))
        }

        /** A car is many keys (its size, each cell, its best), which only make sense from one side together. */
        private fun mergeCars(base: CloudSave?, a: CloudSave, b: CloudSave, newer: CloudSave, into: MutableMap<String, Int>) {
            fun cars(save: CloudSave?) = save?.ints.orEmpty().entries
                .groupBy({ carOf(it.key) }, { it.key to it.value })
                .mapValues { it.value.toMap() }
            fun design(car: Map<String, Int>?) = car?.filterKeys { "car_best_" !in it }.orEmpty()

            val inA = cars(a)
            val inB = cars(b)
            val inBase = cars(base)
            for (car in (inA.keys + inB.keys).filterNotNull()) {
                val x = inA[car].orEmpty()
                val y = inB[car].orEmpty()
                val old = design(inBase[car])
                if (design(x) == design(y)) {
                    (x.keys + y.keys).forEach { into[it] = maxOf(x[it] ?: 0, y[it] ?: 0) }
                    continue
                }
                into += when {
                    design(x).isEmpty() -> y
                    design(y).isEmpty() -> x
                    base != null && design(x) == old -> y
                    base != null && design(y) == old -> x
                    else -> if (newer === a) x else y
                }
            }
        }

        /** Settings where the latest choice wins: the map you're on, and the open car slot. */
        private val CHOICE = Regex("garage/(map|(.+_)?car_slot)")

        /** Amounts that each device adds to or takes from. */
        private val COUNTER = Regex("garage/(.+_)?coins|scores/(BOOMTOWN_WINS|LUMEN_ZEN)")

        /** Garage's keys for one car. The first slot's have no number: they predate car slots. */
        private val CAR = Regex("garage/(.+_)?(?:(design)|car(\\d+))_(?:size|\\d+)")
        private val CAR_BEST = Regex("garage/(.+_)?car_best_(\\d+)")

        /** Which map's car slot [key] belongs to, like "mud_1", or null if it isn't part of a car. */
        private fun carOf(key: String): String? {
            CAR_BEST.matchEntire(key)?.let { return it.groupValues[1] + it.groupValues[2] }
            return CAR.matchEntire(key)?.let { it.groupValues[1] + it.groupValues[3].ifEmpty { "0" } }
        }
    }
}
