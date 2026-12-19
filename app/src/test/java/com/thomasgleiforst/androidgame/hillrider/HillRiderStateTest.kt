package com.thomasgleiforst.androidgame.hillrider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HillRiderStateTest {

    private fun run(state: HillRiderState, seconds: Float) {
        repeat((seconds * 60).toInt()) { state.update(1f / 60f) }
    }

    private fun driving(design: Design) = HillRiderState().apply {
        nextDesign = design
        reset()
    }

    @Test
    fun carSettlesOnTheGroundWithoutCrashing() {
        val s = HillRiderState()
        run(s, 3f)
        assertFalse(s.isGameOver)
        assertEquals(2, s.groundedWheels)
        assertEquals(0, s.distance)
        assertEquals(0f, s.angle, 0.05f)
    }

    @Test
    fun gasDrivesForwardAndUsesFuel() {
        val s = HillRiderState()
        s.gas = true
        run(s, 3f)
        assertTrue("went ${s.distance}", s.distance > 10)
        assertTrue(s.fuel < 1f)
    }

    @Test
    fun rollingBackKeepsTheFurthestDistance() {
        val s = HillRiderState()
        s.gas = true
        run(s, 3f)
        s.gas = false
        s.brake = true
        // Brake to a stop, then keep holding it to reverse.
        run(s, 4f)
        val reached = s.distance
        val furthest = s.carX
        run(s, 4f)
        assertTrue("backed up to ${s.carX} from $furthest", s.carX < furthest - 1f)
        assertEquals(reached, s.distance)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(reached, copy.distance)
    }

    @Test
    fun runningOutOfFuelEndsTheRun() {
        val s = HillRiderState()
        s.fuel = 0f
        s.gas = true
        run(s, 5f)
        assertEquals(HillRiderState.End.OUT_OF_FUEL, s.end)
    }

    @Test
    fun saveRoundTripContinuesTheSameRun() {
        val s = HillRiderState()
        s.gas = true
        run(s, 3f)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.distance, copy.distance)
        assertEquals(s.fuel, copy.fuel, 0f)
        // Both continue identically from the same state.
        copy.gas = true
        run(s, 1f)
        run(copy, 1f)
        assertEquals(s.carX, copy.carX, 0.01f)
    }

    @Test
    fun pausedCarDoesNotMove() {
        val s = HillRiderState()
        s.gas = true
        run(s, 2f)
        s.paused = true
        val x = s.carX
        run(s, 2f)
        assertEquals(x, s.carX, 0f)
    }

    @Test
    fun builtCarsSettleAndDrive() {
        for ((name, design) in Designs.all) {
            val s = driving(design)
            run(s, 3f)
            assertFalse("$name crashed at rest", s.isGameOver)
            assertTrue("$name isn't on its wheels", s.groundedWheels > 0)
            s.gas = true
            run(s, 3f)
            assertTrue("$name only went ${s.distance} m", s.distance > 8)
        }
    }

    @Test
    fun springsLetTheWheelsMove() {
        val s = driving(Designs.sprung)
        run(s, 3f)
        val sprung = s.car.hubs.indices.filter { s.car.hubs[it].sprung }
        assertEquals(2, sprung.size)
        // The body's weight compresses the springs a little.
        for (i in sprung) {
            val restY = s.hubRestY(i)
            assertTrue(s.hubY(i) > restY + 0.01f)
            assertTrue(s.hubY(i) < restY + Blueprint.TRAVEL)
        }
    }

    @Test
    fun moreEnginesAccelerateHarder() {
        val one = driving(Design.STARTER)
        val two = driving(Design.STARTER.with(Placed(4, 1, Part.ENGINE)))
        for (s in listOf(one, two)) { s.gas = true; run(s, 1.5f) }
        assertTrue(two.distance > one.distance)
    }

    @Test
    fun noseDiveCrashes() {
        // Driver hanging off the front, nothing to stop them hitting the ground.
        val s = driving(
            Design.of(
                listOf(
                    Placed(0, 1, Part.BLOCK), Placed(1, 1, Part.ENGINE), Placed(2, 1, Part.BLOCK),
                    Placed(0, 0, Part.SMALL_WHEEL), Placed(2, 0, Part.SMALL_WHEEL),
                    Placed(3, 1, Part.BLOCK), Placed(4, 1, Part.BLOCK), Placed(5, 1, Part.SEAT),
                )
            )
        )
        run(s, 4f)
        assertEquals(HillRiderState.End.CRASHED, s.end)
    }

    @Test
    fun gasKeepsWorkingOnTheHills() {
        // A driver who floors it except to stop flipping in the air must never sit still.
        val s = HillRiderState()
        var still = 0f
        repeat(60 * 60) {
            if (s.isGameOver) return@repeat
            val flipping = s.groundedWheels == 0 && s.angle > 0.4f
            s.gas = !flipping
            s.brake = flipping
            val x = s.carX
            s.update(1f / 60f)
            still = if (s.fuel > 0f && (s.carX - x) * 60f < 0.5f) still + 1f / 60f else 0f
            assertTrue("stalled at ${s.distance} m", still < 2f)
        }
    }

    @Test
    fun climbsASteepSlopeWhenGripAllows() {
        // Plenty of engine for its weight: grip decides, and a 1.0 grip tyre beats a 33° slope.
        val s = driving(Design.STARTER.with(Placed(4, 1, Part.ENGINE)))
        s.gas = true
        run(s, 60f)
        assertTrue("only got ${s.distance} m", s.distance > 400 || s.end == HillRiderState.End.CRASHED)
    }

    @Test
    fun flooringItWithoutGettingAnywhereEndsTheRun() {
        // Far too heavy for one engine: it can't climb the first big hill.
        val heavy = Design.of(
            (0..11).flatMap { c -> (1..5).map { r -> Placed(c, r, if (c == 5 && r == 1) Part.ENGINE else if (r == 2) Part.TANK else Part.BLOCK) } } +
                listOf(Placed(0, 0, Part.SMALL_WHEEL), Placed(11, 0, Part.SMALL_WHEEL), Placed(5, 6, Part.SEAT))
        )
        val s = driving(heavy)
        s.gas = true
        run(s, 120f)
        assertEquals(HillRiderState.End.STUCK, s.end)
        assertTrue(s.fuel > 0f)
    }

    @Test
    fun flexJointsLetTheCarBend() {
        val b = Blueprint(Designs.bendy)
        assertEquals(2, b.segments.size)
        assertEquals(1, b.hinges.size)
        val s = driving(Designs.bendy)
        run(s, 2f)
        assertEquals(0f, s.bend(0), 0.05f)
        // Driving over the hills flexes the joint, within its limit, and it stays pinned.
        var most = 0f
        s.gas = true
        repeat(60 * 20) {
            if (!s.isGameOver) s.update(1f / 60f)
            most = maxOf(most, kotlin.math.abs(s.bend(0)))
            val h = b.hinges[0]
            val gap = kotlin.math.hypot(s.worldX(h.a, h.pinA) - s.worldX(h.b, h.pinB), s.worldY(h.a, h.pinA) - s.worldY(h.b, h.pinB))
            assertTrue("joint came apart by $gap m", gap < 0.05f)
        }
        assertTrue("never bent (most $most)", most > 0.05f)
        assertTrue(most < Blueprint.BEND_LIMIT + 0.05f)
        assertTrue(s.distance > 100)
    }

    @Test
    fun flexJointsSitStraightAndBendBothWays() {
        // The joint is pre-loaded against the car's weight, so it rests straight instead of
        // sagging, and the hills bend it up and down.
        val s = driving(Designs.bridge)
        run(s, 2f)
        assertEquals(0f, s.bend(0), 0.02f)
        var lo = 0f
        var hi = 0f
        s.gas = true
        repeat(60 * 30) {
            if (!s.isGameOver) s.update(1f / 60f)
            lo = minOf(lo, s.bend(0)); hi = maxOf(hi, s.bend(0))
        }
        assertTrue("never bent down (lowest $lo)", lo < -0.1f)
        assertTrue("never bent up (highest $hi)", hi > 0.1f)
    }

    @Test
    fun aHangingHalfDroops() {
        // Over crests the front half loses the ground and should sag well down under its
        // own weight, not stay stiffly in line with the back half.
        val s = driving(Designs.articulated)
        run(s, 2f)
        assertEquals(0f, s.bend(0), 0.02f)
        var lowest = 0f
        s.gas = true
        repeat(60 * 30) {
            if (!s.isGameOver) s.update(1f / 60f)
            lowest = minOf(lowest, s.bend(0))
        }
        assertTrue("front never drooped (lowest $lowest)", lowest < -0.25f)
    }

    @Test
    fun stiffFlexJointsBendLessThanFloppyOnes() {
        fun mostBend(setting: Blueprint.Flex): Float {
            val d = Designs.articulated.with(Placed(3, 1, Part.FLEX, turn = setting.ordinal))
            assertEquals(setting, Blueprint.flex(d.at(3, 1)!!))
            val s = driving(d)
            run(s, 2f)
            assertEquals("$setting doesn't sit straight", 0f, s.bend(0), 0.02f)
            var most = 0f
            s.gas = true
            repeat(60 * 20) {
                if (!s.isGameOver) s.update(1f / 60f)
                most = maxOf(most, kotlin.math.abs(s.bend(0)))
            }
            return most
        }
        val stiff = mostBend(Blueprint.Flex.STIFF)
        val floppy = mostBend(Blueprint.Flex.FLOPPY)
        assertTrue("stiff $stiff vs floppy $floppy", stiff < floppy * 0.7f)
    }

    @Test
    fun drivingCollectsCoins() {
        val s = HillRiderState()
        s.gas = true
        run(s, 4f)
        assertTrue(s.coinsThisRun > 0)
        assertTrue(s.runEarnings >= s.coinsThisRun)
    }

    @Test
    fun coinsCanOnlyBePickedUpOncePerMap() {
        val store = object : com.thomasgleiforst.androidgame.common.KeyValueStore {
            val map = mutableMapOf<String, Int>()
            override fun getInt(key: String, default: Int) = map[key] ?: default
            override fun putInt(key: String, value: Int) { map[key] = value }
        }
        val garage = Garage(store)
        val s = HillRiderState()
        garage.sendTo(s)
        s.reset()
        s.gas = true
        run(s, 4f)
        val picked = s.pickedCoins.toList()
        assertTrue(picked.isNotEmpty())
        // Nothing is marked until the run pays out.
        assertFalse(picked.any { garage.coinTaken(HillMap.MEADOW, it) })
        val earned = s.runEarnings
        garage.payOut(s)
        assertEquals(earned, garage.coins)
        assertTrue(picked.all { garage.coinTaken(HillMap.MEADOW, it) })
        assertFalse(picked.any { garage.coinTaken(HillMap.MUD, it) })

        // The same stretch again: those coins are gone, but the run bonus still pays.
        s.reset()
        assertTrue(s.coins.none { it.id in picked })
        s.gas = true
        run(s, 4f)
        assertTrue(s.pickedCoins.none { it in picked })
        assertTrue(s.runBonus > 0)

        // Other maps keep all their coins.
        s.nextMap = HillMap.MUD
        s.reset()
        assertTrue(picked.all { id -> s.coins.any { it.id == id } })
    }

    @Test
    fun practiceRunsOnlyPayForMetresDriven() {
        val s = HillRiderState().apply { nextCheckpoint = 500; reset() }
        assertTrue(s.distance > 400)
        assertEquals(0, s.metresDriven)
        assertEquals(0, s.runEarnings)
        s.gas = true
        run(s, 3f)
        assertTrue(s.metresDriven in 1..s.distance - 400)
        assertEquals(s.metresDriven / HillRiderState.BONUS_METRES, s.runBonus)
    }

    @Test
    fun saveKeepsTheCarAndCoins() {
        val s = driving(Designs.sprung)
        s.gas = true
        run(s, 4f)
        s.nextDesign = Design.STARTER // garage changed mid-run
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.design, copy.design)
        assertEquals(Design.STARTER, copy.nextDesign)
        assertEquals(s.coinsThisRun, copy.coinsThisRun)
        assertEquals(s.coins, copy.coins)
        assertEquals(s.pickedCoins, copy.pickedCoins)
        assertEquals(s.hubY(0), copy.hubY(0), 0f)
    }

    @Test
    fun practiceRunsStartAtACheckpoint() {
        // On every map, the starter car lands safely at each checkpoint up to unlock distance.
        for (m in HillMap.entries) for (cp in HillRiderState.CHECKPOINT..HillMap.UNLOCK_DISTANCE step HillRiderState.CHECKPOINT) {
            val s = HillRiderState().apply { nextMap = m; nextCheckpoint = cp; reset() }
            assertTrue(s.practice)
            assertEquals(cp, s.checkpoint)
            // Dropped just before the checkpoint, with no progress yet.
            assertTrue("${m.title} $cp: ${s.distance}", s.distance in cp - 27..cp)
            assertFalse(s.hasProgress)
            run(s, 2f)
            assertEquals("${m.title} $cp settling", HillRiderState.End.NONE, s.end)
        }
        val meadow = HillRiderState().apply { nextCheckpoint = 300; reset() }
        meadow.gas = true
        run(meadow, 3f)
        assertTrue(meadow.distance > 300)
        // Checkpoints snap to 50 m, and a save keeps the practice run.
        val s = HillRiderState().apply { nextCheckpoint = 120; reset() }
        assertEquals(100, s.checkpoint)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(100, copy.checkpoint)
        assertEquals(s.distance, copy.distance)
        // Back to the start for a run that counts.
        s.nextCheckpoint = 0
        s.reset()
        assertFalse(s.practice)
        assertEquals(0, s.distance)
    }

    @Test
    fun oldSavesStartFresh() {
        val s = HillRiderState()
        assertFalse(s.loadFromString("2 0 0 0.45 10.0"))
        assertFalse(s.isGameOver)
    }
    @Test
    fun aSlowCarFarOutStillMoves() {
        // Far from the start a float can't hold a slow car's tiny moves, which used to freeze
        // it in place on slippery ground: gas and reverse both did nothing.
        val s = HillRiderState().apply { nextMap = HillMap.MEADOW; reset() }
        // Level ground a long way out.
        val at = (2000 until 8000).map { it * 0.5f }.first { x ->
            (-1..1).all { abs(HillMap.MEADOW.slope(x + it)) < 0.15f }
        }
        s.placeAt(at)
        run(s, 2f)
        val stopped = s.carX
        s.gas = true
        run(s, 1.5f)
        assertTrue("gas moved ${s.carX - stopped} at $stopped", s.carX - stopped > 0.5f)
        s.gas = false
        s.brake = true
        run(s, 4f)
        assertTrue("reverse got back to ${s.carX} from $stopped", s.carX < stopped)
    }

    @Test
    fun reverseGearsBackUpFasterAndStronger() {
        val plain = Blueprint(Design.STARTER)
        assertEquals(plain.engineForce * Blueprint.BASE_REVERSE, plain.reverseForce, 0.1f)
        val geared = Design.STARTER.with(Placed(1, 2, Part.REVERSE_GEAR)).with(Placed(3, 2, Part.REVERSE_GEAR))
        assertTrue(geared.problems().isEmpty())
        val car = Blueprint(geared)
        assertTrue(car.reverseForce > plain.reverseForce && car.reverseSpeed > plain.reverseSpeed)
        // Gears past the third don't add more.
        val lots = (0..5).fold(Design.STARTER) { d, c -> d.with(Placed(c, 2, if (c == 2) Part.SEAT else Part.REVERSE_GEAR)) }
        assertEquals(5f + 2.5f * Blueprint.MAX_REVERSE_GEARS, Blueprint(lots).reverseSpeed, 0.01f)

        fun backedUp(design: Design): Float {
            val s = HillRiderState().apply { nextDesign = design; reset() }
            val at = (2000 until 8000).map { it * 0.5f }.first { x -> (-1..1).all { abs(HillMap.MEADOW.slope(x + it)) < 0.15f } }
            s.placeAt(at)
            run(s, 1.5f)
            val start = s.carX
            s.brake = true
            run(s, 2f)
            return start - s.carX
        }
        val slow = backedUp(Design.STARTER)
        val fast = backedUp(geared)
        assertTrue("plain $slow vs geared $fast", slow > 2f && fast > slow * 1.2f)
    }

    /** Drives [design] flat out on Meadow for 3 s, then brakes: metres until it stops. */
    private fun stoppingDistance(design: Design): Float {
        val s = driving(design).apply { gas = true }
        run(s, 3f)
        s.gas = false
        s.brake = true
        val from = s.carX
        var last = from
        repeat(600) {
            s.update(1f / 60f)
            if (s.carX <= last) return s.carX - from
            last = s.carX
        }
        return last - from
    }

    @Test
    fun discBrakesStopShorter() {
        val braked = Design.STARTER.with(Placed(1, 2, Part.DISC_BRAKES)).with(Placed(3, 2, Part.DISC_BRAKES))
        assertTrue(braked.problems().isEmpty())
        val car = Blueprint(braked)
        val plain = Blueprint(Design.STARTER)
        assertTrue(car.brakeDecel > plain.brakeDecel && car.brakeGrip > plain.brakeGrip)
        // A third set does nothing more.
        val lots = (0..5).fold(Design.STARTER) { d, c -> d.with(Placed(c, 2, if (c == 2) Part.SEAT else Part.DISC_BRAKES)) }
        assertEquals(car.brakeGrip, Blueprint(lots).brakeGrip, 0.001f)
        val slow = stoppingDistance(Design.STARTER)
        val quick = stoppingDistance(braked)
        assertTrue("plain $slow m vs disc brakes $quick m", quick < slow * 0.8f)
    }

    @Test
    fun trackTiresAreFastOnDryGroundButSlideInMud() {
        val slicks = Design.STARTER.with(Placed(0, 0, Part.TRACK_TIRE)).with(Placed(5, 0, Part.TRACK_TIRE))
        assertTrue(slicks.problems().isEmpty())
        fun far(design: Design) = driving(design).apply { gas = true; fuel = 1f }.also { run(it, 8f) }.carX
        val plain = far(Design.STARTER)
        val fast = far(slicks)
        assertTrue("plain $plain m vs track tires $fast m", fast > plain * 1.1f)
        assertTrue(HillMap.MUD.slickGrip(Part.TRACK_TIRE) < 1f && HillMap.RAMPS.slickGrip(Part.TRACK_TIRE) == 1f)
        assertEquals(1f, HillMap.MUD.slickGrip(Part.OFFROAD_WHEEL))
    }

    @Test
    fun rampsComeInTightRunsFurtherOut() {
        val m = HillMap.RAMPS
        val early = m.canyons(0f, HillMap.CHAINS_FROM)
        early.zipWithNext().forEach { (a, b) -> assertEquals(HillMap.RAMP_SPACING, b.first - a.first, 0.01f) }
        // Count canyons in each run: ones that follow the last within 23 m.
        fun runs(from: Float, to: Float): List<Int> {
            val cs = m.canyons(from, to)
            val out = mutableListOf(1)
            cs.zipWithNext().forEach { (a, b) -> if (b.first - a.second < 23f) out[out.size - 1]++ else out += 1 }
            return out
        }
        assertTrue(runs(0f, HillMap.CHAINS_FROM - 10f).all { it == 1 })
        assertTrue("${runs(380f, 560f)}", runs(380f, 560f).max() == 2)
        assertTrue("${runs(1100f, 1500f)}", runs(1100f, 1500f).max() >= 4)
    }

    @Test
    fun stoppedInARunYouCanBackUpAndJumpTheNext() {
        val m = HillMap.RAMPS
        val fast = Design.STARTER.with(Placed(4, 1, Part.ENGINE))
        // The first tight pair of canyons more than 700 m out.
        val (a, b) = m.canyons(700f, 1200f).zipWithNext().first { (a, b) -> b.first - a.second < 23f }
        val s = driving(fast).apply { nextMap = m; reset() }
        // Stopped on the road just before the next kicker, having braked after landing.
        s.placeAt(b.first - 8f)
        run(s, 1.5f)
        assertEquals(HillRiderState.End.NONE, s.end)
        // Back up the landing slope, without dropping into the canyon behind.
        s.brake = true
        var t = 0f
        while (t < 10f && s.carX > a.second + 4f) { s.update(1f / 60f); t += 1f / 60f }
        s.brake = false
        t = 0f
        while (t < 15f && s.end == HillRiderState.End.NONE && s.carX < b.second + 10f) {
            floorItAndLevelOff(s)
            s.update(1f / 60f); s.fuel = 1f; t += 1f / 60f
        }
        assertTrue("got to ${s.carX}, canyon $b: ${s.end}", s.carX >= b.second + 10f && s.end == HillRiderState.End.NONE)
    }

    /**
     * Drives like a player taking a jump: full gas on the ground, and in the air gas or brake
     * to tilt the car level with the ground below.
     */
    private fun floorItAndLevelOff(s: HillRiderState) {
        if (s.groundedWheels > 0) {
            s.gas = s.angle < 0.5f
            s.brake = false
        } else {
            val ground = kotlin.math.atan(s.map.surface(s.carX + 0.5f) - s.map.surface(s.carX - 0.5f))
            s.gas = s.angle < ground - 0.05f
            s.brake = s.angle > ground + 0.05f
        }
    }

    /** Whether [design] clears canyon [c] on Ramps, driving flat out from [from]. */
    private fun clears(design: Design, from: Float, c: Pair<Float, Float>): Boolean {
        val s = driving(design).apply { nextMap = HillMap.RAMPS; reset() }
        s.placeAt(from)
        run(s, 1f)
        var t = 0f
        while (t < 30f && s.end == HillRiderState.End.NONE && s.carX < c.second + 2f) {
            floorItAndLevelOff(s)
            s.update(1f / 60f); s.fuel = 1f; t += 1f / 60f
        }
        return s.carX >= c.second + 2f && s.end != HillRiderState.End.FELL
    }

    @Test
    fun canyonsWidenUntilTheStarterCarCannotMakeIt() {
        val m = HillMap.RAMPS
        val tracks = Design.STARTER.with(Placed(0, 0, Part.TRACK_TIRE)).with(Placed(5, 0, Part.TRACK_TIRE))
        val racer = tracks.with(Placed(4, 1, Part.ENGINE))
        // An ordinary canyon (no run of tight ones before it), and where to start a full
        // run-up to it: just past the landing of the one before.
        fun canyonNear(x: Float): Pair<Float, Pair<Float, Float>> {
            val (a, b) = m.canyons(x - 80f, x + 200f).zipWithNext().first { (a, b) -> b.first >= x && b.first - a.second > 23f }
            return maxOf(a.second + 9f, b.first - 46f) to b
        }
        val (from1, early) = canyonNear(250f)
        assertTrue(clears(Design.STARTER, from1, early))
        // Around 600 m the starter car falls short, but track tires and a second engine fly it.
        val (from2, wide) = canyonNear(600f)
        assertTrue("canyon $wide", wide.second - wide.first > 19f)
        assertFalse(clears(Design.STARTER, from2, wide))
        assertTrue(clears(racer, from2, wide))
        // They still clear the widest canyons, which come before 1000 m.
        val (from3, far) = canyonNear(990f)
        assertTrue("canyon $far", clears(racer, from3, far))
    }

    @Test
    fun practiceCheckpointsAreNeverOverACanyon() {
        val m = HillMap.RAMPS
        for (metres in HillRiderState.CHECKPOINT..2000 step HillRiderState.CHECKPOINT) {
            val x = HillRiderState.checkpointSpot(m, metres)
            assertTrue("checkpoint $metres at $x", (-12..12).none { m.gap(x + it * 0.25f) })
        }
    }

    @Test
    fun aMomentOffThePedalsOffersToEndTheRun() {
        val s = HillRiderState()
        run(s, 1.5f)
        assertFalse("nothing to end before driving", s.idle)
        s.gas = true
        run(s, 2f)
        assertFalse(s.idle)
        s.gas = false
        run(s, 2.5f)
        assertFalse(s.idle)
        run(s, 0.7f)
        assertTrue(s.idle)
        val distance = s.distance
        s.giveUp()
        assertFalse("ends on the next update", s.isGameOver)
        s.update(1f / 60f)
        assertEquals(HillRiderState.End.STUCK, s.end)
        assertTrue(s.distance >= distance)
        assertFalse(s.idle)
    }

    @Test
    fun aThrottleTurnsThePowerDownToSaveFuel() {
        val withThrottle = Design.STARTER.with(Placed(3, 2, Part.THROTTLE))
        assertTrue(withThrottle.problems().isEmpty())
        assertTrue(Blueprint(withThrottle).hasThrottle)

        fun drive(design: Design, throttle: Float): HillRiderState {
            val s = HillRiderState().apply { nextDesign = design; reset(); this.throttle = throttle }
            run(s, 1f)
            s.gas = true
            run(s, 2f)
            return s
        }
        val full = drive(withThrottle, 1f)
        val eased = drive(withThrottle, 0.3f)
        assertTrue("fuel ${full.fuel} vs ${eased.fuel}", 1f - eased.fuel < (1f - full.fuel) * 0.5f)
        assertTrue("distance ${full.carX} vs ${eased.carX}", eased.carX < full.carX)
        // Without the part the engines always run flat out.
        val plain = drive(Design.STARTER, 0.3f)
        assertEquals(1f, plain.power, 0f)
        assertEquals(full.fuel, plain.fuel, 0.02f)

        val s = HillRiderState()
        assertEquals(1f, s.throttle, 0f)
        s.throttle = 0f
        assertEquals(HillRiderState.MIN_THROTTLE, s.throttle, 0f)
        s.throttle = 2f
        assertEquals(1f, s.throttle, 0f)
    }

    /** How far [design] gets past [from] on the snow map, holding the gas, before [to]. */
    private fun snowClimb(design: Design, from: Float, to: Float): Float {
        val s = HillRiderState().apply { nextMap = HillMap.ICE; nextDesign = design; reset() }
        run(s, 1f)
        s.placeAt(from)
        run(s, 1f)
        s.gas = true
        var best = s.carX
        var t = 0f
        while (t < 30f && s.end == HillRiderState.End.NONE && best < to) {
            s.update(1f / 60f)
            s.fuel = 1f
            t += 1f / 60f
            best = maxOf(best, s.carX)
        }
        return best
    }

    @Test
    fun snowChainsHelpOneCarOverTheHardSnowHills() {
        // The icy climbs at about 620 and 700 m and the deep-snow climb out of the dip at 755 m.
        // A monster-wheel turbo car with chains gets over each one from just before it; without
        // chains it can't get up the 700 m one from a short run-up.
        val bare = Design.of(
            listOf(Placed(0, 0, Part.MONSTER_WHEEL), Placed(6, 0, Part.MONSTER_WHEEL)) +
                listOf(Part.BLOCK, Part.TANK, Part.ENGINE, Part.TURBO, Part.TURBO, Part.ENGINE, Part.BLOCK)
                    .mapIndexed { c, p -> Placed(c, 1, p) } +
                Placed(3, 2, Part.SEAT)
        )
        val chained = bare.with(Placed(0, 0, Part.SNOW_CHAINS)).with(Placed(6, 0, Part.SNOW_CHAINS))
        assertEquals(2, chained.parts.count { it.chained })
        for ((from, to) in listOf(614f to 632f, 686f to 714f, 696f to 714f, 739f to 768f, 754f to 768f)) {
            val got = snowClimb(chained, from, to)
            assertTrue("from $from only reached $got", got >= to)
        }
        assertTrue(snowClimb(bare, 686f, 714f) < 714f)
    }

    @Test
    fun snowChainsGoOnWheelsOnly() {
        val wheel = Design.STARTER.at(0, 0)!!
        val one = Design.STARTER.with(Placed(0, 0, Part.SNOW_CHAINS))
        assertTrue(one.at(0, 0)!!.chained)
        assertEquals(wheel.part, one.at(0, 0)!!.part)
        assertEquals(Design.STARTER.cost + Part.SNOW_CHAINS.cost, one.cost)
        // Not on a block or an empty square, and again on the same wheel takes them off.
        assertEquals(Design.STARTER, Design.STARTER.with(Placed(0, 1, Part.SNOW_CHAINS)))
        assertEquals(Design.STARTER, Design.STARTER.with(Placed(8, 4, Part.SNOW_CHAINS)))
        assertFalse(one.with(Placed(0, 0, Part.SNOW_CHAINS)).at(0, 0)!!.chained)
        // A chain block left over from an earlier test build is dropped.
        assertEquals(Design.STARTER, Design.decode(Design.STARTER.encode() + Placed(1, 2, Part.SNOW_CHAINS).let { listOf(it.col or (it.row shl 5) or (it.part.ordinal shl 10)) }))
        // Chains survive a save.
        assertTrue(Design.decode(one.encode()).at(0, 0)!!.chained)
    }

    @Test
    fun snowChainsGripALittleOnIce() {
        val ice = (0 until 2000).map { it.toFloat() }.first { HillMap.ICE.iciness(it) == 1f }
        val bare = HillMap.ICE.gripAt(ice)
        val chained = HillMap.ICE.gripAt(ice, chains = true)
        assertTrue("$bare -> $chained", chained > 1.5f * bare && chained < HillMap.ICE.grip / 2f)
        val snow = (0 until 2000).map { it.toFloat() }.first { it > 30f && HillMap.ICE.iciness(it) == 0f }
        assertTrue(HillMap.ICE.dragAt(snow, chains = true) < HillMap.ICE.dragAt(snow))
    }

    @Test
    fun goingOverARampDoesNotSendTheCarSpinning() {
        // A sharp lip used to kick slow cars into a wild spin.
        for (design in listOf(Design.STARTER, Design.STARTER.with(Placed(4, 1, Part.ENGINE)))) {
            val s = driving(design).apply { nextMap = HillMap.RAMPS; reset(); gas = true }
            var t = 0f
            var worst = 0f
            while (t < 30f && s.end == HillRiderState.End.NONE && s.carX < 130f) {
                if (s.groundedWheels == 0) s.gas = false else s.gas = true
                val before = s.angle
                s.update(1f / 60f)
                worst = maxOf(worst, abs(s.angle - before) * 60f)
                t += 1f / 60f
            }
            assertTrue("spun at $worst rad/s", worst < 6f)
        }
    }

    @Test
    fun fallingIntoACanyonEndsTheRun() {
        val m = HillMap.RAMPS
        val c = m.canyonAt(2 * HillMap.RAMP_SPACING + 7f)!!
        assertTrue(m.gap((c.first + c.second) / 2f))
        assertTrue(m.height((c.first + c.second) / 2f) < m.height(c.first - 0.1f) - 20f)
        // A car over the canyon drops in.
        val s = HillRiderState().apply { nextMap = m; reset() }
        s.placeAt((c.first + c.second) / 2f)
        s.dropOnto(m.height(c.first - 0.1f) + 1f)
        var t = 0f
        while (t < 10f && s.end == HillRiderState.End.NONE) {
            s.update(1f / 60f)
            t += 1f / 60f
        }
        assertEquals("at ${s.carX}, ${s.carY}, canyon $c rim ${m.height(c.first - 0.01f)}", HillRiderState.End.FELL, s.end)
        // Coins over a canyon float at jump height, and fuel cans are never over one.
        assertTrue(m.surface((c.first + c.second) / 2f) > m.height(c.first) - 3f)
    }

    @Test
    fun aFastCarJumpsTheFirstCanyons() {
        val fast = Design.STARTER.with(Placed(4, 1, Part.ENGINE))
        val s = driving(fast).apply { nextMap = HillMap.RAMPS; reset(); gas = true }
        var t = 0f
        while (t < 60f && s.end == HillRiderState.End.NONE && s.distance < 200) {
            s.update(1f / 60f)
            s.fuel = 1f
            t += 1f / 60f
        }
        assertTrue("got ${s.distance} m: ${s.end}", s.distance >= 200)
    }

    @Test
    fun everyMapStaysUnderSixtyDegrees() {
        for (m in HillMap.entries) {
            var x = 0f
            while (x < 4000f) {
                // Canyon walls are sheer on purpose; the physics treats them as walls.
                val nearCanyon = m.gap(x) || m.gap(x - 0.3f) || m.gap(x + 0.3f)
                if (!nearCanyon) assertTrue("${m.title} at $x: slope ${m.slope(x)}", kotlin.math.abs(m.slope(x)) < 1.73f)
                x += 0.05f
            }
        }
    }

    @Test
    fun caveRoofsLeaveRoomToDrive() {
        for (m in listOf(HillMap.CAVE, HillMap.GAUNTLET)) {
            var x = 0f
            var roofed = 0
            while (x < 5000f) {
                val roof = m.ceiling(x)
                if (roof.isFinite()) {
                    roofed++
                    assertTrue("${m.title} at $x: ${roof - m.height(x)} m of room", roof - m.height(x) > 3.4f)
                    assertTrue("${m.title} at $x: roof slope ${m.ceilingSlope(x)}", kotlin.math.abs(m.ceilingSlope(x)) < 1.73f)
                }
                x += 0.1f
            }
            assertTrue(m.title, roofed > 1000)
        }
        assertFalse(HillMap.MEADOW.ceiling(100f).isFinite())
        // A cave opens into a wide mouth where it starts.
        assertTrue(HillMap.CAVE.ceiling(1f) - HillMap.CAVE.height(1f) > 15f)
    }

    @Test
    fun combinationMapsTakeTurnsWithTheirSections() {
        val trip = HillMap.ROAD_TRIP.zones(0f, 6000f)
        assertEquals(listOf(HillMap.MEADOW, HillMap.MUD, HillMap.ICE, HillMap.POTHOLES), trip.take(4).map { it.map })
        for (zones in listOf(trip, HillMap.GAUNTLET.zones(0f, 6000f))) {
            zones.zipWithNext().forEach { (a, b) ->
                assertTrue("${a.map} twice", a.map != b.map)
                assertEquals(a.to, b.from)
            }
        }
        assertEquals(HillMap.GAUNTLET.sections.toSet(), HillMap.GAUNTLET.zones(0f, 6000f).map { it.map }.toSet())
        // Ice and bogs only on their own sections, and never right at a section's ends.
        for (z in trip) {
            var x = z.from
            while (x < z.to) {
                val ice = HillMap.ROAD_TRIP.iciness(x)
                val bog = HillMap.ROAD_TRIP.bogginess(x)
                if (z.map != HillMap.ICE) assertEquals("ice at $x on ${z.map}", 0f, ice)
                if (z.map != HillMap.MUD) assertEquals("bog at $x on ${z.map}", 0f, bog)
                if (x - z.from < 9f || z.to - x < 9f) assertEquals("at $x", 0f, ice + bog)
                x += 0.5f
            }
        }
        assertTrue((0 until 6000).any { HillMap.ROAD_TRIP.iciness(it.toFloat()) == 1f })
        assertTrue((0 until 6000).any { HillMap.ROAD_TRIP.bogginess(it.toFloat()) == 1f })
    }

    @Test
    fun theMoonHasLowGravity() {
        assertTrue(HillMap.MOON.gravityAt(100f) < 4f)
        assertEquals(HillMap.EARTH_GRAVITY, HillMap.ROAD_TRIP.gravityAt(500f))
        val moon = HillMap.GAUNTLET.zones(0f, 6000f).first { it.map == HillMap.MOON }
        assertEquals(HillMap.MOON.gravity, HillMap.GAUNTLET.gravityAt((moon.from + moon.to) / 2f))
        // A jump goes further on the moon: drop the starter car from the same height.
        fun hangTime(m: HillMap): Float {
            val s = HillRiderState().apply { nextMap = m; reset() }
            run(s, 2f)
            s.dropOnto(s.carY + 3f)
            var t = 0f
            while (s.groundedWheels == 0 || t < 0.1f) {
                s.update(1f / 60f); t += 1f / 60f
                if (t > 10f) break
            }
            return t
        }
        assertTrue(hangTime(HillMap.MOON) > 1.5f * hangTime(HillMap.MEADOW))
    }

    @Test
    fun chainLiftsHaulCarsUpTheCoaster() {
        val m = HillMap.COASTER
        val start = (0 until 400).map { it.toFloat() }.first { m.liftAt(it) } + 1f
        // Chains only on climbs too steep to drive: over 50° at their steepest.
        val climb = (0 until 60).map { start + it * 0.25f }.filter { m.liftAt(it) }
        assertTrue(climb.maxOf { m.slope(it) } > 1.2f)
        val s = HillRiderState().apply { nextMap = m; reset() }
        s.placeAt(start)
        val y0 = s.carY
        // No gas at all: the chain does the work and hauls the car to the top.
        var top = y0
        repeat(8 * 60) {
            s.update(1f / 60f)
            top = maxOf(top, s.carY)
        }
        assertTrue("climbed ${top - y0} m", top - y0 > 6f)
    }

    @Test
    fun theCoasterNeedsTheGasOutsideTheLifts() {
        val s = HillRiderState().apply { nextMap = HillMap.COASTER; reset() }
        run(s, 20f)
        assertEquals(0, s.distance)
        assertFalse((0 until 120).any { HillMap.COASTER.liftAt(it.toFloat()) })
    }

    @Test
    fun theCoasterIsSlickBumpyAndShortOfFuel() {
        val m = HillMap.COASTER
        assertTrue(m.gripAt(200f) < HillMap.MEADOW.gripAt(200f))
        // Steep hills from the first element on.
        val steep = (30 until 130).maxOf { kotlin.math.abs(m.slope(it.toFloat())) }
        assertTrue("$steep", steep > 0.6f)
        // Rattles of quick bumps: many crests close together.
        val crests = (1 until 1000).count { val x = it * 0.5f; m.height(x) > m.height(x - 0.5f) && m.height(x) > m.height(x + 0.5f) }
        assertTrue("$crests crests", crests > 30)
        fun cans(map: HillMap) = HillRiderState().apply { nextMap = map; reset(); placeAt(2000f); update(1f / 60f) }.fuelCans.size
        assertTrue("${cans(m)} vs ${cans(HillMap.MEADOW)}", cans(m) < cans(HillMap.MEADOW))
    }

    @Test
    fun loopsTakeSpeedToGetRound() {
        val m = HillMap.COASTER
        val loop = m.loops(0f, 1000f).first()
        var crest = loop.cx - 20f
        while (m.height(crest - 0.5f) > m.height(crest) || m.height(crest) < 5f) crest -= 0.5f
        fun ride(gas: Boolean): HillRiderState {
            val s = HillRiderState().apply { nextMap = m; reset() }
            s.placeAt(crest + 1f)
            var t = 0f
            while (!s.isGameOver && t < 15f && s.carX < loop.cx + 15f) {
                s.gas = gas
                s.update(1f / 60f)
                t += 1f / 60f
            }
            return s
        }
        // Flat out round the loop and out the other side, upside down at the top.
        val fast = ride(gas = true)
        assertFalse("${fast.end}", fast.isGameOver)
        assertTrue(fast.carX > loop.cx + 10f)
        // Coasting off the drop isn't enough: the car falls off the top.
        assertTrue(ride(gas = false).isGameOver)
    }

    @Test
    fun hittingTheCaveRoofWithYourHeadEndsTheRun() {
        val s = HillRiderState().apply { nextMap = HillMap.CAVE; reset() }
        s.placeAt(300f)
        run(s, 1f)
        // Launched straight up into the roof.
        s.dropOnto(HillMap.CAVE.ceiling(s.carX) - 0.5f)
        run(s, 1f)
        assertEquals(HillRiderState.End.CRASHED, s.end)
    }

    @Test
    fun theStarterCarCanGetGoingOnEveryMap() {
        for (m in HillMap.entries) {
            val s = HillRiderState().apply { nextMap = m; reset() }
            run(s, 2f)
            assertFalse("${m.title}: ${s.end}", s.isGameOver)
            s.gas = true
            run(s, 6f)
            assertTrue("${m.title} went ${s.distance}", s.distance > 30)
        }
    }

    @Test
    fun iceIsSlipperyAndMudIsSlow() {
        fun distance(m: HillMap): Int {
            val s = HillRiderState().apply { nextMap = m; reset(); gas = true }
            run(s, 5f)
            return s.distance
        }
        val meadow = distance(HillMap.MEADOW)
        assertTrue(distance(HillMap.MUD) < meadow)
        assertTrue(distance(HillMap.ICE) < meadow)
    }

    @Test
    fun theMudMapHasBogsThatHoldYouBack() {
        val m = HillMap.MUD
        val xs = (0 until 2000).map { it.toFloat() }
        val boggy = xs.count { m.bogginess(it) == 1f }
        assertTrue("bog metres: $boggy", boggy in 500..1300)
        val bog = xs.first { m.bogginess(it) == 1f }
        val track = xs.first { it > 30f && m.bogginess(it) == 0f }
        assertTrue(m.gripAt(bog) < m.gripAt(track) && m.dragAt(bog) > 3 * m.dragAt(track))
        // The starter car used to get about 700 m just holding the gas; bogs stop it far sooner.
        val s = HillRiderState().apply { nextMap = m; reset(); gas = true }
        var t = 0f
        while (t < 300f && s.end == HillRiderState.End.NONE) {
            s.update(1f / 60f)
            t += 1f / 60f
        }
        assertTrue("starter got ${s.distance} m", s.distance < 400)
    }

    @Test
    fun theSnowMapMixesDeepSnowAndIce() {
        val m = HillMap.ICE
        val xs = (0 until 2000).map { it.toFloat() }
        val icy = xs.count { m.icy(it) }
        assertTrue("icy metres: $icy", icy in 600..1400)
        val ice = xs.first { m.icy(it) } + 5f
        val snow = xs.first { it > 30f && !m.icy(it) } + 5f
        assertTrue(m.gripAt(ice) < 0.3f && m.dragAt(ice) == 0f)
        assertTrue(m.dragAt(snow) > 0.2f)
        assertFalse(HillMap.MEADOW.icy(ice))
        // Grip and drag change smoothly at the edges, so wheels don't lurch.
        var x = 0f
        while (x < 2000f) {
            assertEquals(m.gripAt(x), m.gripAt(x + 0.01f), 0.01f)
            assertEquals(m.dragAt(x), m.dragAt(x + 0.01f), 0.01f)
            x += 0.01f
        }
    }

    @Test
    fun theMapSurvivesASave() {
        val s = HillRiderState().apply { nextMap = HillMap.RAMPS; reset() }
        s.gas = true
        run(s, 2f)
        val copy = HillRiderState()
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(HillMap.RAMPS, copy.map)
        assertEquals(s.carX, copy.carX, 0f)
    }
}

/** Sample cars for tests. */
object Designs {
    private fun row(r: Int, vararg parts: Pair<Int, Part>) = parts.map { Placed(it.first, r, it.second) }

    val sprung = Design.of(
        row(0, 0 to Part.BIG_WHEEL, 5 to Part.BIG_WHEEL) +
            row(1, 0 to Part.SPRING, 5 to Part.SPRING) +
            row(2, 0 to Part.BLOCK, 1 to Part.TANK, 2 to Part.ENGINE, 3 to Part.BLOCK, 4 to Part.BLOCK, 5 to Part.BLOCK) +
            row(3, 2 to Part.SEAT)
    )

    val tank = Design.of(
        row(0, 0 to Part.TREAD, 1 to Part.TREAD, 2 to Part.TREAD, 3 to Part.TREAD, 4 to Part.TREAD, 5 to Part.TREAD) +
            row(1, 0 to Part.BLOCK, 1 to Part.TANK, 2 to Part.ENGINE, 3 to Part.ENGINE, 4 to Part.BLOCK, 5 to Part.WEDGE) +
            row(2, 2 to Part.SEAT)
    )

    val monster = Design.of(
        row(0, 0 to Part.MONSTER_WHEEL, 5 to Part.MONSTER_WHEEL) +
            row(1, 0 to Part.SPRING, 5 to Part.SPRING) +
            row(2, 0 to Part.STRUT, 1 to Part.TANK, 2 to Part.TURBO, 3 to Part.STRUT, 4 to Part.GYRO, 5 to Part.STRUT) +
            row(3, 2 to Part.SEAT)
    )

    val long = Design.of(
        row(0, 0 to Part.OFFROAD_WHEEL, 4 to Part.SMALL_WHEEL, 9 to Part.OFFROAD_WHEEL) +
            row(1, *(0..9).map { it to if (it == 3) Part.ENGINE else if (it == 6) Part.TANK else Part.BLOCK }.toTypedArray()) +
            row(2, 4 to Part.SEAT, 0 to Part.WEDGE)
    )

    val bendy = Design.of(
        row(0, 0 to Part.SMALL_WHEEL, 3 to Part.SMALL_WHEEL, 5 to Part.SMALL_WHEEL, 8 to Part.SMALL_WHEEL) +
            row(1, 0 to Part.BLOCK, 1 to Part.ENGINE, 2 to Part.BLOCK, 3 to Part.BLOCK, 4 to Part.FLEX,
                5 to Part.BLOCK, 6 to Part.TANK, 7 to Part.BLOCK, 8 to Part.BLOCK) +
            row(2, 2 to Part.SEAT)
    )

    /** Wheels only at the ends, so the joint carries the middle's weight. */
    val bridge = Design.of(
        listOf(Placed(0, 0, Part.SMALL_WHEEL), Placed(8, 0, Part.SMALL_WHEEL), Placed(2, 2, Part.SEAT)) +
            (0..8).map { Placed(it, 1, when (it) { 1 -> Part.ENGINE; 4 -> Part.FLEX; 6 -> Part.TANK; else -> Part.BLOCK }) }
    )

    /** Two tracked halves on a flex joint, each standing on its own treads. */
    val articulated = Design.of(
        (0..2).map { Placed(it, 0, Part.TREAD) } + (4..6).map { Placed(it, 0, Part.TREAD) } +
            (0..2).map { Placed(it, 1, Part.BLOCK) } + Placed(3, 1, Part.FLEX) + (4..6).map { Placed(it, 1, Part.BLOCK) } +
            listOf(Placed(0, 2, Part.TANK), Placed(1, 2, Part.SEAT), Placed(5, 2, Part.ENGINE))
    )

    val all = mapOf("bendy" to bendy, "bridge" to bridge, "articulated" to articulated, "starter" to Design.STARTER, "sprung" to sprung, "tank" to tank, "monster" to monster, "long" to long)

}
