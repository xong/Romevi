package app.romevi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayTimeTest {
    @Test
    fun `Limit greift nach der angesehenen Zeit`() {
        val time = PlayTime(limitMs = 1_000)
        time.tick(5_000, watching = true)
        time.tick(5_900, watching = true)
        assertFalse(time.isOver)
        time.tick(6_000, watching = true)
        assertTrue(time.isOver)
    }

    @Test
    fun `ungesperrt und im Hintergrund zaehlt nicht`() {
        val time = PlayTime(limitMs = 1_000)
        time.tick(0, watching = false)
        time.tick(10_000, watching = false)
        time.tick(20_000, watching = true)
        time.tick(20_500, watching = true)
        time.pause()
        time.tick(90_000, watching = true)
        time.tick(90_100, watching = true)
        assertEquals(600, time.usedMs)
    }

    @Test
    fun `gespeicherte Zeit zaehlt weiter`() = assertTrue(PlayTime(limitMs = 1_000, usedMs = 1_000).isOver)

    @Test
    fun `ohne Limit endet nichts`() {
        val time = PlayTime(limitMs = null)
        time.tick(0, watching = true)
        time.tick(Long.MAX_VALUE / 2, watching = true)
        assertFalse(time.isOver)
    }

    @Test
    fun `Lautstaerkegrenze rundet und wird nie stumm`() {
        assertEquals(9, DeviceGuard.volumeLimit(max = 15, percent = 60))
        assertEquals(15, DeviceGuard.volumeLimit(max = 15, percent = 100))
        assertEquals(1, DeviceGuard.volumeLimit(max = 5, percent = 5))
    }
}
