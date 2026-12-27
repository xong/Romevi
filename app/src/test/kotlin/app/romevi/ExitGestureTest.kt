package app.romevi

import app.romevi.ExitGesture.Diagonal
import app.romevi.ExitGesture.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ExitGestureTest {
    private val gesture = ExitGesture(holdMs = 2_000, gapMs = 5_000)
    private val topLeft = Touch(20f, 30f)
    private val topRight = Touch(980f, 30f)
    private val bottomLeft = Touch(20f, 1970f)
    private val bottomRight = Touch(980f, 1970f)

    private fun touch(now: Long, vararg touches: Touch) =
        gesture.onTouches(touches.toList(), width = 1000f, height = 2000f, corner = 200f, now = now)

    /** Tickt wie die Activity alle 50 ms und liefert alle Ereignisse. */
    private fun run(from: Long, to: Long): List<Event> =
        (from..to step 50).map(gesture::tick).filter { it != Event.NONE }

    @Test
    fun `beide Diagonalen nacheinander beenden`() {
        touch(0, topLeft, bottomRight)
        assertEquals(listOf(Event.FIRST_DONE), run(0, 2_500))
        touch(2_500)
        touch(3_500, bottomLeft, topRight)
        assertEquals(listOf(Event.COMPLETE), run(3_500, 6_000))
        assertFalse(gesture.isRunning)
    }

    @Test
    fun `Reihenfolge der Diagonalen und Finger ist egal`() {
        touch(0, topRight, bottomLeft)
        assertEquals(listOf(Event.FIRST_DONE), run(0, 2_000))
        assertEquals(Diagonal.RISING, gesture.firstDone)
        touch(2_100)
        touch(2_200, bottomRight, topLeft)
        assertEquals(listOf(Event.COMPLETE), run(2_200, 4_200))
    }

    @Test
    fun `eine Diagonale dauerhaft zu halten beendet nicht`() {
        touch(0, topLeft, bottomRight)
        assertEquals(listOf(Event.FIRST_DONE), run(0, 60_000))
    }

    @Test
    fun `dieselbe Diagonale zweimal beendet nicht`() {
        touch(0, topLeft, bottomRight)
        run(0, 2_000)
        touch(2_100)
        touch(2_200, topLeft, bottomRight)
        assertEquals(emptyList<Event>(), run(2_200, 10_000))
    }

    @Test
    fun `zu kurzes Halten zaehlt nicht`() {
        touch(0, topLeft, bottomRight)
        assertEquals(emptyList<Event>(), run(0, 1_900))
        touch(1_900)
        touch(1_950, topLeft, bottomRight)
        assertEquals(emptyList<Event>(), run(1_950, 3_900))
    }

    @Test
    fun `nach zu langer Pause beginnt die Geste von vorn`() {
        touch(0, topLeft, bottomRight)
        run(0, 2_000)
        touch(2_000)
        run(2_000, 7_100)
        assertNull(gesture.firstDone)
        touch(7_200, bottomLeft, topRight)
        assertEquals(listOf(Event.FIRST_DONE), run(7_200, 9_300))
    }

    @Test
    fun `benachbarte Ecken, ein Finger, drei Finger und Bildmitte zaehlen nicht`() {
        val wrong = listOf(
            arrayOf(topLeft, topRight),
            arrayOf(topLeft, bottomLeft),
            arrayOf(bottomLeft, bottomRight),
            arrayOf(topLeft),
            arrayOf(topLeft, bottomRight, Touch(500f, 1000f)),
            arrayOf(topLeft, Touch(500f, 1000f)),
        )
        for (touches in wrong) {
            touch(0, *touches)
            assertFalse(gesture.isRunning)
        }
    }
}
