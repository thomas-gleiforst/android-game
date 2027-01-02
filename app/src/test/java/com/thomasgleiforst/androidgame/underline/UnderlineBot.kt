package com.thomasgleiforst.androidgame.underline

import com.thomasgleiforst.androidgame.underline.UnderlineState.Phase
import com.thomasgleiforst.androidgame.underline.UnderlineState.Reward
import kotlin.random.Random

/**
 * Plays Underline like a decent, unhurried player: each night it makes a couple of dozen changes
 * that shorten trips, without working out how full the trains will be. By day it boosts the
 * line with the longest queues near closing time.
 */
class UnderlineBot(seed: Int, private val tries: Int = 20) {
    private val rnd = Random(seed)
    val game = UnderlineState(Random(seed + 500))

    fun play(maxDays: Int = 100): UnderlineState {
        while (!game.isGameOver && game.day <= maxDays) {
            when (game.phase) {
                Phase.PLAN -> { plan(); if (!game.canOpen) return game; game.open() }
                Phase.RUSH -> rush()
                Phase.REWARD -> game.choose(LIKES.first { it in game.offers })
            }
        }
        return game
    }

    private fun trouble(): Double {
        // People without a way there count most, then long trips, then lines too busy for their trains.
        val load = game.lines.sumOf { l -> if (l.running) l.legs * l.legs * 0.6 / l.trains else 0.0 }
        return game.people.sumOf { if (game.canTravel(it.station, it.kind)) game.tripTime(it.station, it.kind).toDouble() else 120.0 } + load * game.people.size / 20
    }

    private fun plan() {
        if (game.day == 1) {
            game.connect(0, 1); game.connect(1, 2)
        }
        for (i in game.lines.indices) while (game.spareTrains > 0 && game.lines[i].stops.size > 1 && game.lines[i].trains == 0) { game.select(i); game.addTrain() }
        repeat(tries) {
            val before = trouble()
            val line = rnd.nextInt(game.lines.size)
            game.select(line)
            game.mark()
            val a = rnd.nextInt(game.stations.size)
            val b = rnd.nextInt(game.stations.size)
            if (game.lines[line].stops.isEmpty()) game.connect(a, b)
            else when (rnd.nextInt(4)) {
                0 -> { game.tapStation(a); game.tapStation(b) }
                1 -> game.lines[line].stops.let { game.connect(it.last(), it.first()) }
                else -> game.tapStation(a)
            }
            if (trouble() >= before) game.undo()
        }
        while (game.spareTrains > 0) {
            val i = game.lines.indices.filter { game.lines[it].legs > 0 && game.lines[it].trains < UnderlineState.MAX_TRAINS }.maxByOrNull { game.lines[it].legs / (game.lines[it].trains + 0.5) } ?: break
            game.select(i); game.addTrain()
        }
    }

    private fun rush() {
        if (game.time > 24f) game.boosting = game.lines.indices.maxBy { i ->
            game.lines[i].stops.sumOf { game.waiting[it].size } + game.trains.filter { it.line == i }.sumOf { it.riders.size }
        }
        game.update(0.1f)
    }

    private companion object {
        val LIKES = listOf(Reward.LINE, Reward.TRAIN, Reward.SEATS, Reward.TRACK, Reward.SORRY, Reward.TUNNEL, Reward.POWER)
    }
}
