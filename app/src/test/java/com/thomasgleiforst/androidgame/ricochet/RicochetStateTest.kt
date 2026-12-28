package com.thomasgleiforst.androidgame.ricochet

import com.thomasgleiforst.androidgame.ricochet.RicochetState.Cell
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.COLS
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.LAUNCH_Y
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.RADIUS
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.ROWS
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class RicochetStateTest {
    private fun empty(balls: Int = 1) = RicochetState(Random(1)).apply { clearBoard(); setBalls(balls) }

    private fun RicochetState.finish() {
        var t = 0f
        while (flying && t < 300f) { update(1f / 60f); t += 1f / 60f }
        assertFalse("the volley never ended", flying)
    }

    private fun RicochetState.up() = assertTrue(launch(launchX, 0f))

    private fun RicochetState.run(until: () -> Boolean) {
        var n = 0
        while (!until() && n++ < 5_000) update(1f / 120f)
        assertTrue(until())
    }

    @Test
    fun `a new run has bricks and an extra ball in the second row`() {
        val s = RicochetState(Random(3))
        assertFalse(s.hasProgress)
        val row = (0 until COLS).mapNotNull { s[it, 1] }
        assertEquals(1, row.count { it.kind == Kind.EXTRA_BALL })
        assertTrue(row.count { it.kind.isBrick } >= 2)
        assertTrue((0 until COLS).all { s[it, 0] == null })
    }

    @Test
    fun `a straight shot takes one off a brick per ball`() {
        val s = empty(3)
        s.place(3, 4, Cell(Kind.BRICK, 5))
        s.up()
        s.finish()
        assertEquals(2, s[3, 5]!!.hp) // It moved down a row.
        assertEquals(COLS / 2f, s.launchX, 0.01f)
        assertEquals(2, s.turn)
    }

    @Test
    fun `later bricks in a volley are worth more and clearing the field pays a bonus`() {
        val s = empty(2)
        s.place(3, 4, Cell(Kind.BRICK, 1))
        s.place(3, 2, Cell(Kind.BRICK, 1))
        s.up()
        s.finish()
        assertEquals(10 + 20 + RicochetState.CLEAR_POINTS, s.score)
    }

    @Test
    fun `half bricks turn a ball sideways`() {
        val s = empty()
        s.place(3, 5, Cell(Kind.WEDGE_TL, 9))
        s.up()
        s.run { s[3, 5]!!.hp == 8 }
        val ball = s.balls.single()
        assertTrue("goes right: ${ball.vx}", ball.vx > 10f)
        assertTrue("never quite level", abs(ball.vy) > 1f)
    }

    @Test
    fun `a bomb breaks the bricks around it and pays the clear bonus once`() {
        val s = empty()
        s.place(3, 5, Cell(Kind.BOMB, 1))
        s.place(2, 4, Cell(Kind.BRICK, 1))
        s.place(4, 5, Cell(Kind.BOMB, 1))
        s.place(5, 5, Cell(Kind.BRICK, 1))
        s.up()
        s.finish()
        assertEquals(10 + 20 + 30 + 40 + RicochetState.CLEAR_POINTS, s.score)
    }

    @Test
    fun `lasers hit their whole row on every pass and go away after the volley`() {
        val s = empty()
        s.place(3, 5, Cell(Kind.LASER_ROW))
        s.place(0, 5, Cell(Kind.BRICK, 9))
        s.place(6, 5, Cell(Kind.BRICK, 9))
        s.up()
        s.finish()
        // Once on the way up, once on the way down.
        assertEquals(7, s[0, 6]!!.hp)
        assertEquals(7, s[6, 6]!!.hp)
        assertNull(s[3, 6])
    }

    @Test
    fun `a splitter doubles each ball once, and the extra one doesn't stay`() {
        val s = empty(2)
        s.place(3, 5, Cell(Kind.SPLIT))
        s.place(0, 1, Cell(Kind.BRICK, 500))
        s.up()
        s.run { s.balls.size == 4 }
        s.finish()
        assertEquals(2, s.ballCount)
    }

    @Test
    fun `extra balls join the next volley`() {
        val s = empty()
        s.place(3, 5, Cell(Kind.EXTRA_BALL))
        s.up()
        s.run { s.gained == 1 }
        assertEquals(1, s.ballCount)
        s.finish()
        assertEquals(2, s.ballCount)
    }

    @Test
    fun `a brick reaching the balls ends the run, a missed pickup doesn't`() {
        val s = empty()
        s.place(0, ROWS - 2, Cell(Kind.EXTRA_BALL))
        s.up()
        s.finish()
        assertFalse(s.isGameOver)
        s.clearBoard()
        s.place(0, ROWS - 2, Cell(Kind.BRICK, 99))
        assertTrue(s.inDanger)
        s.up()
        s.finish()
        assertTrue(s.isGameOver)
        assertFalse(s.launch(3f, 0f))
    }

    @Test
    fun `aiming down or level isn't a shot, and flat aims are raised`() {
        val s = empty()
        assertNull(s.aimAt(1f, LAUNCH_Y))
        assertNull(s.aimAt(1f, LAUNCH_Y + 2f))
        assertFalse(s.launch(1f, LAUNCH_Y + 2f))
        val (x, y) = s.aimAt(0f, LAUNCH_Y - 0.3f)!!
        assertTrue(x < 0f && y < -0.13f)
        assertEquals(1f, hypot(x, y), 0.001f)
    }

    @Test
    fun `the aiming line ends where the first ball really hits`() {
        val s = empty()
        s.place(5, 3, Cell(Kind.WEDGE_BL, 9))
        val target = 5.4f to 3.6f
        val (hitX, hitY) = s.preview(s.aimAt(target.first, target.second)!!)[1]
        assertEquals(9, s[5, 3]!!.hp) // Looking doesn't hurt it.
        s.launch(target.first, target.second)
        s.run { s[5, 3]!!.hp == 8 }
        assertEquals(hitX, s.balls.single().x, 0.02f)
        assertEquals(hitY, s.balls.single().y, 0.02f)
    }

    @Test
    fun `balls can be called back once a volley drags on`() {
        val s = empty(5)
        s.place(3, 1, Cell(Kind.BRICK, 5_000))
        s.launch(0f, 9f)
        s.recall()
        assertTrue(s.flying)
        s.run { s.canRecall || !s.flying }
        s.recall()
        assertFalse(s.flying)
        assertEquals(2, s.turn)
        assertEquals(5, s.ballCount)
    }

    @Test
    fun `balls stay in the field, keep their speed and never end up in a brick`() {
        for (seed in 0 until 20) {
            val rnd = Random(seed)
            val s = RicochetState(rnd)
            s.setBalls(20)
            repeat(25) {
                if (s.isGameOver) return@repeat
                s.launch(rnd.nextFloat() * COLS, rnd.nextFloat() * 9f)
                var t = 0f
                while (s.flying) {
                    s.update(1f / 60f)
                    t += 1f / 60f
                    assertTrue("volley too long", t < 300f)
                    for (b in s.balls) {
                        assertTrue("${b.x}, ${b.y}", b.x in RADIUS - 0.01f..COLS - RADIUS + 0.01f && b.y >= RADIUS - 0.01f)
                        assertEquals(13f, hypot(b.vx, b.vy), 0.05f)
                        val cell = s[b.x.toInt().coerceAtMost(COLS - 1), b.y.toInt().coerceAtMost(ROWS - 1)]
                        if (cell?.kind == Kind.BRICK) assertTrue(
                            "ball inside a brick at ${b.x}, ${b.y}",
                            listOf(b.x % 1f, 1f - b.x % 1f, b.y % 1f, 1f - b.y % 1f).min() < 0.1f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `a save in the middle of a volley plays on the same`() {
        val a = RicochetState(Random(4))
        a.setBalls(12)
        a.launch(2f, 3f)
        repeat(50) { a.update(1f / 120f) }
        val b = RicochetState(Random(9))
        assertTrue(b.loadFromString(a.saveToString()))
        assertTrue(b.hasProgress && b.flying)
        a.finish(); b.finish()
        assertEquals(a.score, b.score)
        assertEquals(a.ballCount, b.ballCount)
        assertEquals(a.launchX, b.launchX, 0.05f)
        for (r in 2 until ROWS) for (c in 0 until COLS) assertEquals(a[c, r]?.hp, b[c, r]?.hp)
    }

    @Test
    fun `bad saves start fresh`() {
        val s = RicochetState(Random(1))
        assertFalse(s.loadFromString("1 50 3"))
        assertEquals(0, s.score)
        assertEquals(1, s.turn)
        assertNotNull((0 until COLS).firstNotNullOfOrNull { s[it, 1] })
    }

    @Test
    fun `pausing stops the balls`() {
        val s = empty()
        s.up()
        s.update(0.1f)
        val y = s.balls.single().y
        s.paused = true
        s.update(0.5f)
        assertEquals(y, s.balls.single().y, 0f)
    }
}
