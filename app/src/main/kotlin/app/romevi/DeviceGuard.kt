package app.romevi

import android.app.NotificationManager
import android.app.NotificationManager.Policy
import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.core.content.edit
import kotlin.math.roundToInt

/**
 * Schaltet für die Kinderansicht „Nicht stören“ ein und begrenzt die Lautstärke.
 *
 * Die vorherigen Werte liegen in den SharedPreferences. So lassen sie sich auch dann
 * zurücksetzen, wenn Android die App zwischendurch beendet hat.
 */
class DeviceGuard(context: Context) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences("guard", Context.MODE_PRIVATE)

    val canUseDoNotDisturb: Boolean get() = notifications.isNotificationPolicyAccessGranted

    fun begin(settings: Settings) {
        if (settings.doNotDisturb && canUseDoNotDisturb && !prefs.getBoolean(DND_ACTIVE, false)) startDoNotDisturb()
        limitVolume(settings.maxVolumePercent)
    }

    /** Senkt die Medienlautstärke auf die Obergrenze. Leiser stellt die App nie wieder lauter. */
    fun limitVolume(percent: Int) {
        if (percent >= 100 || audio.isVolumeFixed) return
        val limit = volumeLimit(audio.getStreamMaxVolume(STREAM), percent)
        val current = audio.getStreamVolume(STREAM)
        if (current <= limit) return
        if (!prefs.contains(OLD_VOLUME)) {
            prefs.edit(commit = true) {
                putInt(OLD_VOLUME, current)
                putInt(SET_VOLUME, limit)
            }
        }
        audio.setStreamVolume(STREAM, limit, 0)
    }

    /** Stellt alles wieder her. Mehrfaches Aufrufen schadet nicht. */
    fun restore() {
        if (prefs.contains(OLD_VOLUME)) {
            // Wer die Lautstärke inzwischen selbst geändert hat, behält seinen Wert.
            if (audio.getStreamVolume(STREAM) == prefs.getInt(SET_VOLUME, -1)) {
                audio.setStreamVolume(STREAM, prefs.getInt(OLD_VOLUME, 0), 0)
            }
            prefs.edit(commit = true) {
                remove(OLD_VOLUME)
                remove(SET_VOLUME)
            }
        }
        if (prefs.getBoolean(DND_ACTIVE, false)) {
            // Ohne Erlaubnis hat Android unsere Einstellung schon selbst aufgehoben oder verbietet das Ändern.
            if (canUseDoNotDisturb) stopDoNotDisturb()
            prefs.edit(commit = true) { putBoolean(DND_ACTIVE, false) }
        }
    }

    private fun startDoNotDisturb() {
        val old = notifications.notificationPolicy
        prefs.edit(commit = true) {
            putBoolean(DND_ACTIVE, true)
            putInt(OLD_FILTER, notifications.currentInterruptionFilter)
            putInt(OLD_CATEGORIES, old.priorityCategories)
            putInt(OLD_CALLS, old.priorityCallSenders)
            putInt(OLD_MESSAGES, old.priorityMessageSenders)
            putInt(OLD_EFFECTS, old.suppressedVisualEffects)
            if (Build.VERSION.SDK_INT >= 30) putInt(OLD_CONVERSATIONS, old.priorityConversationSenders)
        }
        notifications.notificationPolicy = quietPolicy()
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    private fun stopDoNotDisturb() {
        if (Build.VERSION.SDK_INT >= 35) {
            // Ab Android 15 hat jede App ihre eigene Regel. ALL schaltet nur unsere ab.
            notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            return
        }
        val categories = prefs.getInt(OLD_CATEGORIES, 0)
        val calls = prefs.getInt(OLD_CALLS, 0)
        val messages = prefs.getInt(OLD_MESSAGES, 0)
        val effects = prefs.getInt(OLD_EFFECTS, 0)
        notifications.notificationPolicy = if (Build.VERSION.SDK_INT >= 30) {
            Policy(categories, calls, messages, effects, prefs.getInt(OLD_CONVERSATIONS, Policy.CONVERSATION_SENDERS_NONE))
        } else {
            Policy(categories, calls, messages, effects)
        }
        val filter = prefs.getInt(OLD_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
        notifications.setInterruptionFilter(
            if (filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else filter,
        )
    }

    /** Nur Wecker und Medienton bleiben. Alles andere ist stumm und wird auch nicht eingeblendet. */
    private fun quietPolicy(): Policy =
        if (Build.VERSION.SDK_INT >= 28) {
            Policy(
                Policy.PRIORITY_CATEGORY_ALARMS or Policy.PRIORITY_CATEGORY_MEDIA,
                Policy.PRIORITY_SENDERS_ANY,
                Policy.PRIORITY_SENDERS_ANY,
                Policy.SUPPRESSED_EFFECT_PEEK or
                    Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT or
                    Policy.SUPPRESSED_EFFECT_STATUS_BAR or
                    Policy.SUPPRESSED_EFFECT_AMBIENT or
                    Policy.SUPPRESSED_EFFECT_LIGHTS,
            )
        } else {
            @Suppress("DEPRECATION")
            Policy(
                0, // Vor Android 9 sind Wecker und Medien immer erlaubt.
                Policy.PRIORITY_SENDERS_ANY,
                Policy.PRIORITY_SENDERS_ANY,
                Policy.SUPPRESSED_EFFECT_SCREEN_ON or Policy.SUPPRESSED_EFFECT_SCREEN_OFF,
            )
        }

    companion object {
        private const val STREAM = AudioManager.STREAM_MUSIC
        private const val DND_ACTIVE = "dndActive"
        private const val OLD_FILTER = "oldFilter"
        private const val OLD_CATEGORIES = "oldCategories"
        private const val OLD_CALLS = "oldCalls"
        private const val OLD_MESSAGES = "oldMessages"
        private const val OLD_CONVERSATIONS = "oldConversations"
        private const val OLD_EFFECTS = "oldEffects"
        private const val OLD_VOLUME = "oldVolume"
        private const val SET_VOLUME = "setVolume"

        /** Rechnet Prozent in Androids Lautstärkestufen um. Ganz stumm wird es dadurch nie. */
        fun volumeLimit(max: Int, percent: Int): Int = (max * percent / 100f).roundToInt().coerceIn(1, max)
    }
}
