package com.thomasgleiforst.androidgame.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSaveTest {
    private fun save(played: Long = 0, runs: Map<String, String> = emptyMap(), id: String = "", vararg ints: Pair<String, Int>) =
        CloudSave(1, played, ints.toMap(), runs, id)

    private fun merge(base: CloudSave?, a: CloudSave, b: CloudSave) = CloudSave.merge(base, a, b, "new")

    @Test fun `survives encoding`() {
        val s = CloudSave(7, 123L, mapOf("scores/DODGE" to 5, "garage/coins" to -1), mapOf("CASCADE" to "1 2.5 0"), "x", listOf("p", "q"))
        assertEquals(s, CloudSave.decode(s.encode()))
    }

    @Test fun `damaged saves are refused`() {
        val text = save(ints = arrayOf("scores/DODGE" to 5)).encode()
        assertNull(CloudSave.decode(text.dropLast(5)))
        assertNull(CloudSave.decode(""))
        assertNull(CloudSave.decode("game-labs-save 2\nend"))
    }

    @Test fun `a new device gets everything and loses nothing in the cloud`() {
        val cloud = save(5, mapOf("LUMEN" to "9"), "c", "scores/DODGE" to 50, "garage/coins" to 300)
        val fresh = save(9, ints = arrayOf("garage/refunded_v1_garage" to 1))
        val m = merge(null, fresh, cloud)
        assertEquals(mapOf("scores/DODGE" to 50, "garage/coins" to 300, "garage/refunded_v1_garage" to 1), m.ints)
        assertEquals(mapOf("LUMEN" to "9"), m.runs)
        assertTrue(m.includes(cloud))
    }

    @Test fun `bests and picked up coins combine`() {
        val a = save(1, ints = arrayOf("scores/DODGE" to 50, "scores/LUMEN" to 1, "garage/coins_taken_MUD_0" to 0b011))
        val b = save(2, ints = arrayOf("scores/DODGE" to 20, "scores/LUMEN" to 9, "garage/coins_taken_MUD_0" to 0b110))
        assertEquals(mapOf("scores/DODGE" to 50, "scores/LUMEN" to 9, "garage/coins_taken_MUD_0" to 0b111), merge(null, a, b).ints)
    }

    @Test fun `earning on two devices adds up and spending sticks`() {
        val base = save(ints = arrayOf("garage/coins" to 100, "garage/mud_coins" to 40))
        val a = save(1, ints = arrayOf("garage/coins" to 150, "garage/mud_coins" to 10, "garage/mud_part_JET" to 1))
        val b = save(2, ints = arrayOf("garage/coins" to 120, "garage/mud_coins" to 40))
        val m = merge(base, a, b)
        assertEquals(170, m.ints["garage/coins"])
        assertEquals(10, m.ints["garage/mud_coins"])
        assertEquals(1, m.ints["garage/mud_part_JET"])
    }

    @Test fun `the same wallet never doubles without a known base`() {
        val a = save(1, ints = arrayOf("garage/coins" to 500))
        assertEquals(500, merge(null, a, a.copy(playedAt = 2)).ints["garage/coins"])
    }

    @Test fun `syncing again changes nothing, even if the upload failed`() {
        val base = save(id = "0", ints = arrayOf("garage/coins" to 100))
        val local = save(1, ints = arrayOf("garage/coins" to 150))
        val cloud = save(2, id = "1", ints = arrayOf("garage/coins" to 120))
        val once = merge(base, local, cloud)
        // The device took in the cloud's save, so that's the base for the next try.
        assertTrue(merge(cloud, once.copy(id = ""), cloud).sameProgress(once))
        assertTrue(merge(once, once.copy(id = ""), once).sameProgress(once))
    }

    @Test fun `finished and changed runs follow the device that changed them`() {
        val base = save(runs = mapOf("LUMEN" to "a", "DODGE" to "a", "CASCADE" to "a"))
        val a = save(1, mapOf("DODGE" to "b", "CASCADE" to "older"))
        val b = save(2, mapOf("LUMEN" to "a", "DODGE" to "a", "CASCADE" to "newer"))
        assertEquals(mapOf("DODGE" to "b", "CASCADE" to "newer"), merge(base, a, b).runs)
        assertEquals(merge(base, a, b).runs, merge(base, b, a).runs)
    }

    @Test fun `cars are never mixed from two devices`() {
        val a = save(1, ints = arrayOf("garage/design_size" to 2, "garage/design_0" to 11, "garage/design_1" to 12, "garage/car_best_0" to 900))
        val b = save(2, ints = arrayOf("garage/design_size" to 1, "garage/design_0" to 21, "garage/car_best_0" to 100, "garage/mud_car1_size" to 1, "garage/mud_car1_0" to 5))
        assertEquals(b.ints, merge(null, a, b).ints)
        // Only a changed since the base, so a's car is kept although b was played last.
        assertEquals(a.ints["garage/design_size"], merge(b, a, b).ints["garage/design_size"])
        assertEquals(12, merge(b, a, b).ints["garage/design_1"])
        assertEquals(900, merge(b, a, b).ints["garage/car_best_0"])
    }

    @Test fun `the open map and slot follow the last choice`() {
        val base = save(ints = arrayOf("garage/map" to 3, "garage/car_slot" to 4))
        val a = save(1, ints = arrayOf("garage/map" to 1, "garage/car_slot" to 4))
        val b = save(2, ints = arrayOf("garage/map" to 3, "garage/car_slot" to 0))
        assertEquals(mapOf("garage/map" to 1, "garage/car_slot" to 0), merge(base, a, b).ints)
    }

    @Test fun `knows which uploads a save was built on`() {
        val one = save(id = "one")
        val two = CloudSave.merge(null, save(), one, "two")
        val three = CloudSave.merge(null, save(), two, "three")
        assertTrue(three.includes(one) && three.includes(two) && three.includes(three))
        assertFalse(one.includes(two))
        assertFalse(three.includes(save()))
    }
}
