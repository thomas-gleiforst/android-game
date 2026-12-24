package com.thomasgleiforst.androidgame.saves

import com.thomasgleiforst.androidgame.common.KeyValueStore
import com.thomasgleiforst.androidgame.hillrider.Garage
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.play.CloudSave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFileTest {
    private fun save(played: Long, runs: Map<String, String> = emptyMap(), vararg ints: Pair<String, Int>) =
        CloudSave(1, played, ints.toMap(), runs)

    private val file = save(
        5, mapOf("LUMEN" to "old lumen", "CASCADE" to "old cascade"),
        "scores/DODGE" to 50, "scores/LUMEN" to 3, "garage/coins" to 300,
        "garage/design_size" to 1, "garage/design_0" to 7,
    )

    @Test fun `an empty install takes everything`() {
        val empty = save(0)
        assertTrue(SaveFile.combine(empty, file).sameProgress(file))
        val changes = SaveFile.changes(empty, file)
        assertEquals(setOf("DODGE", "LUMEN"), changes.betterScores)
        assertEquals(setOf("LUMEN", "CASCADE"), changes.runsAdded)
        assertTrue(changes.runsReplaced.isEmpty())
        assertTrue(changes.garage)
        assertFalse(changes.carsReplaced)
    }

    @Test fun `the file's runs and cars win even if this install was played later`() {
        val local = save(
            99, mapOf("LUMEN" to "new lumen", "DODGE" to "new dodge"),
            "scores/DODGE" to 20, "scores/LUMEN" to 9, "garage/coins" to 10,
            "garage/design_size" to 1, "garage/design_0" to 8,
        )
        val m = SaveFile.combine(local, file)
        assertEquals(mapOf("LUMEN" to "old lumen", "CASCADE" to "old cascade", "DODGE" to "new dodge"), m.runs)
        assertEquals(50, m.ints["scores/DODGE"])
        assertEquals(9, m.ints["scores/LUMEN"])
        assertEquals(300, m.ints["garage/coins"])
        assertEquals(7, m.ints["garage/design_0"])

        val changes = SaveFile.changes(local, file)
        assertEquals(setOf("DODGE"), changes.betterScores)
        assertEquals(setOf("CASCADE"), changes.runsAdded)
        assertEquals(setOf("LUMEN"), changes.runsReplaced)
        assertTrue(changes.carsReplaced)
    }

    @Test fun `importing the same file twice changes nothing`() {
        val once = SaveFile.combine(save(0, ints = arrayOf("scores/DODGE" to 70)), file)
        assertFalse(SaveFile.changes(once, file).anything)
    }

    @Test fun `reads a file whose line endings were changed, but not a cut off one`() {
        val text = file.encode()
        assertTrue(file.sameProgress(SaveFile.read("\uFEFF" + text.replace("\n", "\r\n") + "\r\n")))
        assertNull(SaveFile.read(text.dropLast(10)))
        assertNull(SaveFile.read("hello"))
    }

    @Test fun `a real garage arrives whole in a new install`() {
        class Store : KeyValueStore {
            val map = mutableMapOf<String, Int>()
            override fun getInt(key: String, default: Int) = map[key] ?: default
            override fun putInt(key: String, value: Int) { map[key] = value }
            fun save() = CloudSave(1, 0, map.mapKeys { "garage/${it.key}" }, emptyMap())
        }
        val old = Store()
        val from = Garage(old)
        from.recordRun(HillMap.MEADOW, 0, HillMap.UNLOCK_DISTANCE)
        val next = checkNotNull(HillMap.MEADOW.next)
        from.selectMap(next)
        from.addCoins(1000)
        from.raiseLimit()
        from.select(2)

        val new = Store()
        Garage(new)
        val merged = SaveFile.combine(new.save(), checkNotNull(SaveFile.read(old.save().encode())))
        merged.ints.forEach { (k, v) -> new.map[k.removePrefix("garage/")] = v }
        val to = Garage(new)
        assertEquals(next, to.map)
        assertEquals(from.coins, to.coins)
        assertEquals(from.buildLimit, to.buildLimit)
        assertEquals(2, to.selected)
        assertEquals(from.design, to.design)
        assertEquals(from.mapBest(HillMap.MEADOW), to.mapBest(HillMap.MEADOW))
    }
}
