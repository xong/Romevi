package app.romevi

import android.content.Context
import androidx.core.content.edit

/** Auswahl einzelner Medien über ihre MediaStore-Adresse. Gilt unabhängig von der Albumauswahl. */
data class Selection(
    val hidden: Set<String> = emptySet(),
    val favorites: Set<String> = emptySet(),
) {
    /** Ausgeblendet gewinnt: Ein ausgeblendeter Favorit bleibt unsichtbar. */
    fun allows(key: String, onlyFavorites: Boolean): Boolean =
        key !in hidden && (!onlyFavorites || key in favorites)

    fun toggleHidden(key: String) = copy(hidden = hidden.toggle(key))

    fun toggleFavorite(key: String) = copy(favorites = favorites.toggle(key))

    private fun Set<String>.toggle(key: String) = if (key in this) this - key else this + key
}

val MediaItem.key: String get() = uri.toString()

fun List<MediaItem>.allowedBy(selection: Selection, onlyFavorites: Boolean): List<MediaItem> =
    filter { selection.allows(it.key, onlyFavorites) }

class SelectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("selection", Context.MODE_PRIVATE)

    fun load() = Selection(
        // Kopien, weil die zurückgegebenen Sets nicht verändert werden dürfen.
        hidden = prefs.getStringSet("hidden", null)?.toSet().orEmpty(),
        favorites = prefs.getStringSet("favorites", null)?.toSet().orEmpty(),
    )

    fun save(selection: Selection) = prefs.edit {
        putStringSet("hidden", selection.hidden)
        putStringSet("favorites", selection.favorites)
    }
}
