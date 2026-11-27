package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter

/** A point in metres. */
data class P(val x: Float, val y: Float)

/**
 * Car bodies. Geometry is in metres with the rear wheel centre at (0, 0) and the car at rest.
 * [shape] is drawn in the roof's frame: origin at the rear roof point, x towards the front
 * roof point, y up, so the body leans and squashes with the physics.
 */
enum class Body(
    val title: String,
    val price: Int,
    val color: Long,
    val wheelbase: Float,
    val wheelRadius: Float,
    val rearRoof: P,
    val frontRoof: P,
    val shape: List<P>,
    val speed: Float = 1f,
    val fuel: Float = 1f,
    val airSpin: Float = 1f,
    val blurb: String,
) {
    BUGGY(
        "Buggy", 0, 0xFFE53935, 2.6f, 0.45f, P(0.3f, 1.0f), P(2.2f, 1.0f),
        listOf(P(-0.6f, -1.0f), P(2.5f, -1.0f), P(2.5f, -0.45f), P(1.9f, 0f), P(0f, 0f), P(-0.6f, -0.4f)),
        blurb = "All-rounder",
    ),
    BUBBLE(
        "Bubble", 150, 0xFFF06292, 2.0f, 0.4f, P(0.3f, 1.0f), P(1.7f, 1.0f),
        listOf(P(-0.5f, -0.95f), P(1.9f, -0.95f), P(1.9f, -0.35f), P(1.4f, 0.15f), P(0f, 0.15f), P(-0.5f, -0.35f)),
        speed = 0.85f, fuel = 1.5f, airSpin = 1.4f,
        blurb = "Thrifty, flips easily",
    ),
    PICKUP(
        "Pickup", 300, 0xFF1E88E5, 3.2f, 0.5f, P(0.8f, 1.1f), P(2.3f, 1.1f),
        listOf(
            P(-1.1f, -1.05f), P(2.9f, -1.05f), P(2.9f, -0.5f), P(1.9f, -0.4f), P(1.6f, 0.1f),
            P(0f, 0.1f), P(-0.1f, -0.5f), P(-1.1f, -0.5f),
        ),
        speed = 0.95f, fuel = 1.3f, airSpin = 0.85f,
        blurb = "Long and steady",
    ),
    COUPE(
        "Coupe", 600, 0xFFFDD835, 2.8f, 0.4f, P(0.5f, 0.8f), P(2.0f, 0.8f),
        listOf(P(-0.8f, -0.75f), P(2.6f, -0.75f), P(2.6f, -0.4f), P(1.6f, 0f), P(0.2f, 0f), P(-0.8f, -0.25f)),
        speed = 1.2f, fuel = 0.9f,
        blurb = "Fast, low to the ground",
    ),
    MONSTER(
        "Monster", 1500, 0xFF43A047, 3.0f, 0.8f, P(0.4f, 1.5f), P(2.6f, 1.5f),
        listOf(P(-0.7f, -1.1f), P(2.9f, -1.1f), P(2.9f, -0.5f), P(2.3f, 0.1f), P(0f, 0.1f), P(-0.7f, -0.5f)),
        speed = 1.05f, airSpin = 0.8f,
        blurb = "Huge wheels eat bumps",
    ),
}

enum class Tire(
    val title: String,
    val price: Int,
    val color: Long,
    val radius: Float = 1f,
    val grip: Float = 1f,
    val speed: Float = 1f,
    val bounce: Float = 0f,
    val suspension: Float = 1f,
    val blurb: String,
) {
    STANDARD("Standard", 0, 0xFF263238, blurb = "Does the job"),
    BOUNCY("Bouncy", 200, 0xFFFF7043, bounce = 0.35f, suspension = 0.65f, blurb = "Boing"),
    OFFROAD("Off-road", 250, 0xFF4E342E, radius = 1.12f, grip = 1.35f, speed = 0.92f, blurb = "Climbs anything"),
    SLICKS("Slicks", 400, 0xFF111111, radius = 0.95f, grip = 0.8f, speed = 1.15f, blurb = "Fast, slippery"),
}

enum class Upgrade(val title: String, val basePrice: Int, val blurb: String) {
    ENGINE("Engine", 60, "Acceleration and top speed"),
    FUEL("Fuel tank", 50, "Drive further between cans"),
    GRIP("Grip", 50, "Climb steeper hills"),
    AIR("Air control", 40, "Tilt faster in the air");

    fun price(level: Int) = basePrice * (level + 1) * (level + 1)

    companion object {
        const val MAX_LEVEL = 5
    }
}

/** Everything the physics needs to know about the current car. */
data class CarSpec(
    val body: Body = Body.BUGGY,
    val tire: Tire = Tire.STANDARD,
    val wheelRadius: Float = body.wheelRadius * tire.radius,
    val driveAccel: Float = 10f,
    val maxSpeed: Float = 20f,
    val fuelSeconds: Float = 25f,
    val grip: Float = 1f,
    val bounce: Float = 0f,
    val suspension: Float = 0.35f,
    val airSpin: Float = 6f,
) {
    val wheelbaseHalf get() = body.wheelbase / 2f

    fun save(out: SaveWriter) {
        out.int(body.ordinal).int(tire.ordinal).float(wheelRadius).float(driveAccel).float(maxSpeed)
            .float(fuelSeconds).float(grip).float(bounce).float(suspension).float(airSpin)
    }

    companion object {
        fun build(body: Body, tire: Tire, levels: Map<Upgrade, Int>): CarSpec {
            val engine = levels[Upgrade.ENGINE] ?: 0
            return CarSpec(
                body = body,
                tire = tire,
                driveAccel = 10f * (1f + 0.12f * engine),
                maxSpeed = 20f * body.speed * tire.speed * (1f + 0.06f * engine),
                fuelSeconds = 25f * body.fuel * (1f + 0.2f * (levels[Upgrade.FUEL] ?: 0)),
                grip = tire.grip * (1f + 0.08f * (levels[Upgrade.GRIP] ?: 0)),
                bounce = tire.bounce,
                suspension = 0.35f * tire.suspension,
                airSpin = 6f * body.airSpin * (1f + 0.15f * (levels[Upgrade.AIR] ?: 0)),
            )
        }

        fun load(input: SaveReader) = CarSpec(
            body = Body.entries[input.int()],
            tire = Tire.entries[input.int()],
            wheelRadius = input.float(), driveAccel = input.float(), maxSpeed = input.float(),
            fuelSeconds = input.float(), grip = input.float(), bounce = input.float(),
            suspension = input.float(), airSpin = input.float(),
        )
    }
}
