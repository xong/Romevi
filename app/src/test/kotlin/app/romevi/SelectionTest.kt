package app.romevi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTest {
    private val selection = Selection(hidden = setOf("a", "b"), favorites = setOf("b", "c"))

    @Test
    fun hiddenItemsNeverShow() {
        assertFalse(selection.allows("a", onlyFavorites = false))
        assertFalse(selection.allows("b", onlyFavorites = false))
        assertFalse("Ausblenden schlägt Favorit", selection.allows("b", onlyFavorites = true))
    }

    @Test
    fun onlyFavoritesFiltersTheRest() {
        assertTrue(selection.allows("c", onlyFavorites = true))
        assertTrue(selection.allows("d", onlyFavorites = false))
        assertFalse(selection.allows("d", onlyFavorites = true))
    }

    @Test
    fun togglingTwiceChangesNothing() {
        assertEquals(selection, selection.toggleHidden("x").toggleHidden("x"))
        assertEquals(selection, selection.toggleFavorite("b").toggleFavorite("b"))
    }
}
