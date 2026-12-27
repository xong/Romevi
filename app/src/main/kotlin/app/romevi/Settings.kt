package app.romevi

import android.content.Context
import androidx.core.content.edit

data class Settings(
    val albums: Set<String> = emptySet(),
    val photos: Boolean = true,
    val videos: Boolean = true,
    val shuffle: Boolean = false,
    val autoplay: Boolean = true,
    val lockVolume: Boolean = true,
    val gestureExplained: Boolean = false,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val default = Settings()
        return Settings(
            // Kopie, weil das zurückgegebene Set nicht verändert werden darf.
            albums = prefs.getStringSet("albums", null)?.toSet() ?: default.albums,
            photos = prefs.getBoolean("photos", default.photos),
            videos = prefs.getBoolean("videos", default.videos),
            shuffle = prefs.getBoolean("shuffle", default.shuffle),
            autoplay = prefs.getBoolean("autoplay", default.autoplay),
            lockVolume = prefs.getBoolean("lockVolume", default.lockVolume),
            gestureExplained = prefs.getBoolean("gestureExplained", default.gestureExplained),
        )
    }

    fun save(settings: Settings) = prefs.edit {
        putStringSet("albums", settings.albums)
        putBoolean("photos", settings.photos)
        putBoolean("videos", settings.videos)
        putBoolean("shuffle", settings.shuffle)
        putBoolean("autoplay", settings.autoplay)
        putBoolean("lockVolume", settings.lockVolume)
        putBoolean("gestureExplained", settings.gestureExplained)
    }
}
