package app.romevi

import android.content.Context
import androidx.core.content.edit

data class Settings(
    val albums: Set<String> = emptySet(),
    val photos: Boolean = true,
    val videos: Boolean = true,
    val shuffle: Boolean = false,
    val autoplay: Boolean = true,
    val onlyFavorites: Boolean = false,
    val lockVolume: Boolean = true,
    /** Wirkt nur, wenn Android der App den Zugriff auf „Nicht stören“ erlaubt. */
    val doNotDisturb: Boolean = true,
    /** 0 bedeutet kein Zeitlimit. */
    val timeLimitMinutes: Int = 0,
    /** Obergrenze in Prozent der Gerätelautstärke, 100 bedeutet keine Obergrenze. */
    val maxVolumePercent: Int = 60,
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
            onlyFavorites = prefs.getBoolean("onlyFavorites", default.onlyFavorites),
            lockVolume = prefs.getBoolean("lockVolume", default.lockVolume),
            doNotDisturb = prefs.getBoolean("doNotDisturb", default.doNotDisturb),
            timeLimitMinutes = prefs.getInt("timeLimitMinutes", default.timeLimitMinutes),
            maxVolumePercent = prefs.getInt("maxVolumePercent", default.maxVolumePercent),
            gestureExplained = prefs.getBoolean("gestureExplained", default.gestureExplained),
        )
    }

    fun save(settings: Settings) = prefs.edit {
        putStringSet("albums", settings.albums)
        putBoolean("photos", settings.photos)
        putBoolean("videos", settings.videos)
        putBoolean("shuffle", settings.shuffle)
        putBoolean("autoplay", settings.autoplay)
        putBoolean("onlyFavorites", settings.onlyFavorites)
        putBoolean("lockVolume", settings.lockVolume)
        putBoolean("doNotDisturb", settings.doNotDisturb)
        putInt("timeLimitMinutes", settings.timeLimitMinutes)
        putInt("maxVolumePercent", settings.maxVolumePercent)
        putBoolean("gestureExplained", settings.gestureExplained)
    }
}
