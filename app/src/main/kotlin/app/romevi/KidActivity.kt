package app.romevi

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kinderansicht. Sie zeigt nur Medien, solange Android die App angepinnt hat.
 * Angepinnt sind Home, App-Wechsel und Benachrichtigungsleiste vom System blockiert.
 */
class KidActivity : ComponentActivity() {

    private var locked by mutableStateOf(false)
    private var items by mutableStateOf<List<MediaItem>?>(null)
    private var pendingCorners by mutableStateOf<ExitGesture.Diagonal?>(null)

    private var timeOver by mutableStateOf(false)

    private lateinit var settings: Settings
    private lateinit var guard: DeviceGuard
    private lateinit var playTime: PlayTime
    private val exitGesture = ExitGesture()
    private var gestureTimer: Job? = null
    private var swallowTouches = false
    private var lockRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore(this).load()
        guard = DeviceGuard(this)
        playTime = PlayTime(
            limitMs = settings.timeLimitMinutes.takeIf { it > 0 }?.let { it * 60_000L },
            usedMs = savedInstanceState?.getLong(STATE_USED_MS) ?: 0,
        )
        timeOver = playTime.isOver
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Zurück ist gesperrt. Ohne aktive Sperre darf man die Ansicht normal verlassen.
        onBackPressedDispatcher.addCallback(this) { if (!isPinned()) finish() }

        lifecycleScope.launch {
            val seed = intent.getLongExtra(EXTRA_SEED, 0).takeIf { settings.shuffle }
            val selection = SelectionStore(this@KidActivity).load()
            items = MediaRepository(this@KidActivity)
                .load(settings.photos, settings.videos)
                .allowedBy(selection, settings.onlyFavorites)
                .forKid(settings.albums, seed)
        }
        // Android meldet Änderungen am Pin-Status nur an Geräteverwaltungs-Apps, daher regelmäßig abfragen.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playTime.pause()
                while (true) {
                    val pinned = isPinned()
                    if (pinned != locked) {
                        // Vollbild erst nach dem Anpinnen, sonst überlagern sich zwei Android-Hinweise.
                        showSystemBars(!pinned)
                        if (pinned) guard.begin(settings) else guard.restore()
                    }
                    locked = pinned
                    // Auch Kopfhörer und Lautsprecher können lauter stellen, daher laufend prüfen.
                    if (pinned) guard.limitVolume(settings.maxVolumePercent)
                    playTime.tick(SystemClock.elapsedRealtime(), watching = pinned)
                    timeOver = playTime.isOver
                    delay(250)
                }
            }
        }

        setContent {
            RomeviTheme {
                KidScreen(
                    items = items,
                    locked = locked,
                    timeOver = timeOver,
                    autoplay = settings.autoplay,
                    cornerHint = pendingCorners,
                    onLock = ::requestPin,
                    onLeave = ::finish,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_USED_MS, playTime.usedMs)
    }

    override fun onStop() {
        super.onStop()
        // Über Androids eigene Geste verlassen. Bei ausgeschaltetem Bildschirm bleibt die App angepinnt.
        if (!isPinned()) guard.restore()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        if (locked) showSystemBars(false)
        // Erst mit Fokus ist die Activity im Vordergrund, vorher lehnt Android das Anpinnen ab.
        if (!lockRequested && !isPinned()) requestPin()
        lockRequested = true
    }

    @SuppressLint("RestrictedApi") // Fehlalarm von Lint: dispatchKeyEvent ist öffentliche Android-API.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolume = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        if (isVolume && settings.lockVolume && isPinned()) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!locked) return super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !exitGesture.isRunning) swallowTouches = false

        val lifted = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        val touches = if (lifted) emptyList() else buildList {
            for (i in 0 until event.pointerCount) {
                val isLeaving = event.actionMasked == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex
                if (!isLeaving) add(Touch(event.getX(i), event.getY(i)))
            }
        }
        val view = window.decorView
        val corner = minOf(CORNER_DP * resources.displayMetrics.density, minOf(view.width, view.height) / 3f)
        exitGesture.onTouches(touches, view.width.toFloat(), view.height.toFloat(), corner, SystemClock.uptimeMillis())

        if (exitGesture.isRunning) {
            startGestureTimer()
            if (!swallowTouches) {
                // Begonnene Tipp- oder Wischgesten abbrechen, damit die Ecken-Geste nichts auslöst.
                swallowTouches = true
                val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
            }
        }
        // Verschluckt wird bis zur nächsten neuen Berührung nach dem Ende der Geste.
        return swallowTouches || super.dispatchTouchEvent(event)
    }

    private fun startGestureTimer() {
        if (gestureTimer?.isActive == true) return
        gestureTimer = lifecycleScope.launch {
            while (exitGesture.isRunning) {
                when (exitGesture.tick(SystemClock.uptimeMillis())) {
                    ExitGesture.Event.FIRST_DONE -> vibrate()
                    ExitGesture.Event.COMPLETE -> {
                        vibrate()
                        leave()
                    }
                    ExitGesture.Event.NONE -> Unit
                }
                pendingCorners = exitGesture.firstDone
                delay(50)
            }
        }
    }

    private fun leave() {
        if (isPinned()) stopLockTask()
        guard.restore()
        finish()
    }

    private fun requestPin() {
        try {
            startLockTask()
        } catch (_: IllegalArgumentException) {
            // Activity ist gerade nicht im Vordergrund. Der Knopf zum Sperren bleibt sichtbar.
        }
    }

    private fun isPinned(): Boolean =
        getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    private fun showSystemBars(visible: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val bars = WindowInsetsCompat.Type.systemBars()
            if (visible) show(bars) else hide(bars)
        }
    }

    private fun vibrate() {
        val vibrator = getSystemService<Vibrator>() ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(VIBRATION_MS)
        }
    }

    companion object {
        private const val EXTRA_SEED = "seed"
        private const val STATE_USED_MS = "usedMs"
        private const val CORNER_DP = 120
        private const val VIBRATION_MS = 120L

        fun intent(context: Context): Intent =
            Intent(context, KidActivity::class.java).putExtra(EXTRA_SEED, System.nanoTime())
    }
}
