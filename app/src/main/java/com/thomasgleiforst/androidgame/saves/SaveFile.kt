package com.thomasgleiforst.androidgame.saves

import com.thomasgleiforst.androidgame.play.CloudSave

/**
 * Progress exported to a file, to move it to another install: the GitHub and Google Play
 * versions are separate apps to Android, so neither can see the other's saves. The file holds
 * the same text as a cloud save.
 */
object SaveFile {
    /** Far bigger than any real save, so picking a video by mistake doesn't read all of it. */
    const val MAX_BYTES = 4 * 1024 * 1024

    /** Reads an exported file, or returns null if it isn't a complete one. */
    fun read(text: String): CloudSave? =
        // Mail and notes apps can change line endings or add a blank line at the end.
        CloudSave.decode(text.removePrefix("\uFEFF").replace("\r\n", "\n").trimEnd())

    /**
     * [local] with [file] added. Bests, coins and unlocks keep the better of the two. Cars and
     * unfinished games that both have come from the file, as that's what the player asked for.
     */
    fun combine(local: CloudSave, file: CloudSave): CloudSave =
        CloudSave.merge(null, file.copy(playedAt = 1), local.copy(playedAt = 0), "")

    /** What importing a file would do. Games are given by their enum name. */
    data class Changes(
        val anything: Boolean,
        val betterScores: Set<String>,
        val runsAdded: Set<String>,
        val runsReplaced: Set<String>,
        val garage: Boolean,
        val carsReplaced: Boolean,
    )

    fun changes(local: CloudSave, file: CloudSave): Changes {
        val after = combine(local, file)
        val changed = after.ints.filter { (key, value) -> local.ints[key] != value }.keys
        val runs = after.runs.filter { (key, run) -> local.runs[key] != run }.keys
        val cars = local.ints.keys.filter { CAR_SIZE.matches(it) }.map { it.removeSuffix("size") }
        return Changes(
            anything = !after.sameProgress(local),
            betterScores = changed.filter { it.startsWith("scores/") }.mapTo(mutableSetOf()) { it.removePrefix("scores/") },
            runsAdded = runs - local.runs.keys,
            runsReplaced = runs intersect local.runs.keys,
            garage = changed.any { it.startsWith("garage/") },
            carsReplaced = cars.any { car -> changed.any { it.startsWith(car) } },
        )
    }

    /** Set once a car is saved in a slot. The rest of that car's keys start the same way. */
    private val CAR_SIZE = Regex("garage/(.+_)?(design|car\\d+)_size")
}
