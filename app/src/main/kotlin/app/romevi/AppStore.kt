package app.romevi

import android.content.Context
import androidx.core.content.edit
import java.util.UUID

/** Ein Kind mit eigenen Alben und Einstellungen. [name] ist null, solange niemand einen vergeben hat. */
data class Profile(val id: String, val name: String?) {
    companion object {
        const val FIRST_ID = "first"
    }
}

/** Alles, was für die ganze App gilt und nicht nur für ein Profil. */
class AppStore(context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) = prefs.edit { putBoolean("setupDone", value) }

    var gestureExplained: Boolean
        get() = prefs.getBoolean("gestureExplained", false)
        set(value) = prefs.edit { putBoolean("gestureExplained", value) }

    var activeProfile: String
        get() = prefs.getString("activeProfile", null) ?: Profile.FIRST_ID
        set(value) = prefs.edit { putString("activeProfile", value) }

    /** Mindestens ein Profil, in der Reihenfolge des Anlegens. */
    fun profiles(): List<Profile> {
        val ids = prefs.getString("profiles", null)?.split(",") ?: listOf(Profile.FIRST_ID)
        return ids.map { Profile(it, prefs.getString("name_$it", null)) }
    }

    fun addProfile(name: String): Profile {
        val profile = Profile(UUID.randomUUID().toString(), name)
        saveProfiles(profiles() + profile)
        return profile
    }

    fun rename(id: String, name: String) =
        saveProfiles(profiles().map { if (it.id == id) it.copy(name = name) else it })

    /** Das letzte Profil bleibt immer erhalten. */
    fun deleteProfile(id: String) {
        val rest = profiles().filter { it.id != id }
        if (rest.isEmpty()) return
        saveProfiles(rest)
        prefs.edit { remove("name_$id") }
        if (activeProfile == id) activeProfile = rest.first().id
    }

    private fun saveProfiles(profiles: List<Profile>) = prefs.edit {
        putString("profiles", profiles.joinToString(",") { it.id })
        profiles.forEach { putString("name_${it.id}", it.name) }
    }
}
