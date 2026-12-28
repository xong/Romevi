package app.romevi

/**
 * Zählt die Zeit, in der die Kinderansicht gesperrt und sichtbar ist.
 * Bei ausgeschaltetem Bildschirm läuft die Uhr nicht weiter.
 */
class PlayTime(private val limitMs: Long?, usedMs: Long = 0) {
    var usedMs = usedMs
        private set
    private var lastTick: Long? = null

    val isOver: Boolean get() = limitMs != null && usedMs >= limitMs

    /** Regelmäßig aufrufen. [now] ist eine fortlaufende Uhr in Millisekunden. */
    fun tick(now: Long, watching: Boolean) {
        val last = lastTick
        if (watching && last != null) usedMs += now - last
        lastTick = if (watching) now else null
    }

    /** Beim Verlassen des Vordergrunds aufrufen, damit die Zeit bis zur Rückkehr nicht zählt. */
    fun pause() {
        lastTick = null
    }
}
