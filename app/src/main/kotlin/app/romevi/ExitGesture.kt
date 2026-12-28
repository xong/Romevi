package app.romevi

/** Position eines Fingers in Pixeln. */
data class Touch(val x: Float, val y: Float)

/**
 * Erkennt die Eltern-Geste: zwei Finger halten zwei diagonal gegenüberliegende Ecken,
 * danach halten zwei Finger die beiden anderen Ecken.
 *
 * Zwei Schritte, weil ein Kind das Handy beim Festhalten zufällig an einer Diagonale greifen kann.
 * Die Klasse kennt kein Android und bekommt die Zeit übergeben, damit sie sich direkt testen lässt.
 */
class ExitGesture(
    private val holdMs: Long = 2_000,
    private val gapMs: Long = 5_000,
) {
    enum class Diagonal { FALLING, RISING }
    enum class Event { NONE, FIRST_DONE, COMPLETE }

    private var held: Diagonal? = null
    private var heldSince = 0L
    private var firstDoneAt = 0L

    /** Die bereits gehaltene Diagonale, solange die Geste auf den zweiten Schritt wartet. */
    var firstDone: Diagonal? = null
        private set

    val isRunning: Boolean get() = held != null || firstDone != null

    /** Bei jeder Änderung der aufliegenden Finger aufrufen. */
    fun onTouches(touches: List<Touch>, width: Float, height: Float, corner: Float, now: Long) {
        val diagonal = diagonalOf(touches, width, height, corner)
        if (diagonal != held) {
            held = diagonal
            heldSince = now
        }
    }

    /** Regelmäßig aufrufen: Ruhende Finger erzeugen keine Touch-Ereignisse. */
    fun tick(now: Long): Event {
        val current = held
        val first = firstDone
        if (current != null && current != first && now - heldSince >= holdMs) {
            if (first != null) {
                reset()
                return Event.COMPLETE
            }
            firstDone = current
            firstDoneAt = now
            return Event.FIRST_DONE
        }
        if (first != null) {
            when (current) {
                first -> firstDoneAt = now // Die Frist beginnt erst beim Loslassen.
                null -> if (now - firstDoneAt > gapMs) firstDone = null
                else -> Unit // Zweiter Schritt läuft gerade.
            }
        }
        return Event.NONE
    }

    fun reset() {
        held = null
        firstDone = null
    }

    private fun diagonalOf(touches: List<Touch>, width: Float, height: Float, corner: Float): Diagonal? {
        if (touches.size != 2) return null
        val (left, right) = touches.sortedBy { it.x }
        if (left.x > corner || right.x < width - corner) return null
        fun Touch.isTop() = y <= corner
        fun Touch.isBottom() = y >= height - corner
        return when {
            left.isTop() && right.isBottom() -> Diagonal.FALLING
            left.isBottom() && right.isTop() -> Diagonal.RISING
            else -> null
        }
    }

    companion object {
        /** Größe der Eckbereiche, höchstens ein Drittel der kürzeren Bildschirmseite. */
        const val CORNER_DP = 120
    }
}
