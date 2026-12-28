package app.romevi

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.OutputStream

/** Spielt den ganzen Weg auf einem echten Android durch: auswählen, anpinnen, wischen, ausbrechen, beenden. */
@RunWith(AndroidJUnit4::class)
class KidModeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val inserted = mutableListOf<Uri>()

    @Before
    fun prepare() {
        // Ein frisch gestarteter Emulator zeigt gern Sperrbildschirm oder „App reagiert nicht“-Dialoge.
        device.executeShellCommand("settings put global hide_error_dialogs 1")
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        val app = AppStore(context)
        app.profiles().drop(1).forEach { app.deleteProfile(it.id) }
        app.activeProfile = Profile.FIRST_ID
        app.setupDone = true
        app.gestureExplained = false
        SettingsStore(context).save(Settings())
        SelectionStore(context).save(Selection())
        val permissions = if (Build.VERSION.SDK_INT >= 33) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissions.forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        waitUntil("Speicher ist nicht bereit") {
            Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED &&
                context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null, null, null)
                    ?.use { true } == true
        }

        // Die App zeigt Neuestes zuerst: Bild 1, Video, Bild 2. Mit Abstand eingefügt stimmt die
        // Reihenfolge auch dann, wenn Androids Medienscanner das Aufnahmedatum verwirft.
        insertPhoto("2", Color.rgb(47, 107, 79))
        SystemClock.sleep(2_000)
        insertVideo()
        SystemClock.sleep(2_000)
        insertPhoto("1", Color.rgb(242, 166, 59))
        device.setOrientationNatural()
    }

    @After
    fun cleanUp() {
        device.executeShellCommand("cmd notification disallow_dnd ${context.packageName}")
        inserted.forEach { context.contentResolver.delete(it, null, null) }
        device.unfreezeRotation()
    }

    @Test
    fun kidCanSwipeButNotLeave() {
        device.executeShellCommand("cmd notification allow_dnd ${context.packageName}")
        val notifications = context.getSystemService(NotificationManager::class.java)
        waitUntil("Zugriff auf Nicht stören fehlt") { notifications.isNotificationPolicyAccessGranted }
        val filterBefore = notifications.currentInterruptionFilter
        val policyBefore = systemPolicy()
        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val loud = maxVolume - 1
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, loud, 0)

        openKidMode()

        // Solange die Android-Abfrage offen ist, darf nichts zu sehen sein.
        val confirm = device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_ok_button")), TIMEOUT)
        assertNotNull("Android-Abfrage zum Anpinnen fehlt", confirm)
        assertNull(find("pager"))
        screenshot("3-anpinnen")
        confirm.click()

        waitFor("page_0")
        assertTrue(isPinned())
        // Android erklärt beim allerersten Vollbild, wie man es verlässt.
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        SystemClock.sleep(3_000)
        screenshot("4-foto")
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notifications.currentInterruptionFilter)
        assertNotEquals(policyBefore, systemPolicy())
        val limit = DeviceGuard.volumeLimit(maxVolume, Settings().maxVolumePercent)
        assertEquals(limit, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, 0) // wie über Kopfhörertasten
        SystemClock.sleep(1_000)
        assertEquals(limit, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertVolumeLocked()
        assertZoomSpringsBack()

        swipeLeft()
        waitFor("page_1")
        SystemClock.sleep(1_500)
        assertNull("Video startet nicht automatisch", find("play"))
        screenshot("5-video")
        tapCenter()
        waitFor("play")
        screenshot("6-video-pause")
        tapCenter()
        assertTrue(device.wait(Until.gone(By.res("play")), TIMEOUT))
        waitFor("play") // Video ist zu Ende
        swipeLeft()
        waitFor("page_2")
        swipeRight()
        waitFor("page_1")

        // Ausbruchsversuche
        device.pressBack()
        device.pressHome()
        device.pressRecentApps()
        device.openNotification()
        SystemClock.sleep(1_500)
        screenshot("7-ausbruch")
        assertTrue(isPinned())
        assertNotNull(find("page_1"))
        assertVolumeLocked()

        // Nur eine Diagonale reicht nicht, und danach muss Wischen wieder gehen.
        hold(falling = true)
        waitFor("corner_hint")
        screenshot("8-geste")
        SystemClock.sleep(6_000)
        assertNull(find("corner_hint"))
        assertTrue(isPinned())
        swipeLeft()
        waitFor("page_2")

        // Eltern-Geste
        hold(falling = true)
        hold(falling = false)
        waitFor("start")
        assertFalse(isPinned())
        waitUntil("Nicht stören bleibt an") { notifications.currentInterruptionFilter == filterBefore }
        assertEquals(policyBefore, systemPolicy())
        assertEquals(loud, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun timeLimitEndsShowButKeepsLock() {
        SettingsStore(context).save(Settings(timeLimitMinutes = 1))
        openKidMode()
        device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_ok_button")), TIMEOUT).click()
        waitFor("page_0")
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        SystemClock.sleep(35_000)
        assertNotNull("Zeitlimit greift zu früh", find("page_0"))
        assertNotNull(device.wait(Until.findObject(By.res("time_over")), 45_000))
        assertNull(find("pager"))
        screenshot("9-schluss")
        device.pressHome()
        SystemClock.sleep(1_000)
        assertTrue(isPinned())
        hold(falling = true)
        hold(falling = false)
        waitFor("start")
        assertFalse(isPinned())
    }

    @Test
    fun hiddenItemsAndFavoritesLimitTheShow() {
        openParents()
        waitForCount(3)
        openSelection()
        val items = device.wait(Until.findObjects(By.res("selection_item")), TIMEOUT)
        assertEquals(3, items.size)
        items[0].click() // Bild 1 ausblenden
        waitFor("mode_favorite").click()
        val again = device.findObjects(By.res("selection_item"))
        again[0].click() // Favorit, aber ausgeblendet
        again[2].click() // Bild 2
        SystemClock.sleep(1_000)
        screenshot("10-einzelbilder")
        waitFor("selection_done").click()
        waitForCount(2)

        val option = By.text(context.getString(R.string.option_only_favorites))
        device.findObject(By.res("parent_list")).scrollUntil(Direction.DOWN, Until.findObject(option)).click()
        waitForCount(1)
        screenshot("11-nur-favoriten")

        startKidMode()
        device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_ok_button")), TIMEOUT).click()
        waitFor("page_0")
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        SystemClock.sleep(3_000)
        screenshot("12-favorit")
        swipeLeft()
        SystemClock.sleep(1_500)
        assertNotNull("Es darf nur ein Bild geben", find("page_0"))
        assertNull(find("page_1"))
        hold(falling = true)
        hold(falling = false)
        waitFor("start")
        assertFalse(isPinned())
    }

    @Test
    fun setupTeachesExitGesture() {
        AppStore(context).setupDone = false
        openMain()
        waitFor("setup_gesture")
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        SystemClock.sleep(1_000)
        screenshot("13-einrichtung-geste")
        hold(falling = true)
        hold(falling = false)
        waitFor("setup_gesture_ok")
        waitFor("setup_next").click()
        waitFor("setup_1")
        screenshot("14-einrichtung-pin")
        waitFor("setup_next").click()
        waitFor("setup_2")
        waitFor("setup_next").click()
        waitFor("album_$ALBUM")
        assertTrue(AppStore(context).setupDone)
        assertTrue(AppStore(context).gestureExplained)
    }

    @Test
    fun profilesKeepTheirOwnAlbums() {
        openParents()
        waitForCount(3)
        waitFor("profile_add").click()
        waitFor("profile_name").text = "Ben"
        waitFor("profile_save").click()
        waitFor("profile_Ben")
        val hint = By.text(context.getString(R.string.start_hint))
        assertNotNull("Neues Profil muss leer beginnen", device.wait(Until.findObject(hint), TIMEOUT))
        screenshot("15-profile")
        waitFor("profile_").click()
        waitForCount(3)
    }

    @Test
    fun slideshowRunsThroughAndStartsOver() {
        SettingsStore(context).save(Settings(slideshowSeconds = 3))
        openKidMode()
        device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_ok_button")), TIMEOUT).click()
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        // Drei Medien: Seite 3 ist wieder das erste Bild. Dazwischen lief das Video bis zum Ende.
        assertNotNull("Diashow läuft nicht durch", device.wait(Until.findObject(By.res("page_3")), 60_000))
        assertTrue(isPinned())
        hold(falling = true)
        hold(falling = false)
        waitFor("start")
        assertFalse(isPinned())
    }

    @Test
    fun declinedPinningShowsNothing() {
        openKidMode()
        val decline = device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_cancel_button")), TIMEOUT)
        assertNotNull(decline)
        decline.click()
        assertNotNull(device.wait(Until.findObject(By.text(context.getString(R.string.lock_title))), TIMEOUT))
        assertNull(find("pager"))
        device.findObject(By.text(context.getString(R.string.lock_back))).click()
        waitFor("start")
    }

    @Test
    fun appCannotWriteOrGoOnline() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions.orEmpty().toList()
        assertFalse(requested.toString(), Manifest.permission.WRITE_EXTERNAL_STORAGE in requested)
        assertFalse(requested.toString(), Manifest.permission.MANAGE_EXTERNAL_STORAGE in requested)
        assertFalse(requested.toString(), Manifest.permission.INTERNET in requested)
        assertFalse(requested.toString(), Manifest.permission.ACCESS_NETWORK_STATE in requested)
    }

    private fun openSelection() {
        device.findObject(By.res("parent_list"))
            .scrollUntil(Direction.DOWN, Until.findObject(By.res("choose_items"))).click()
        waitFor("selection_grid")
    }

    private fun waitForCount(count: Int) {
        val text = context.resources.getQuantityString(R.plurals.start_count, count, count)
        assertNotNull("Erwartet: $text", device.wait(Until.findObject(By.text(text)), TIMEOUT))
    }

    private fun openMain() = context.startActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun openParents() {
        openMain()
        waitFor("album_$ALBUM").click()
        SystemClock.sleep(1_000)
    }

    private fun openKidMode() {
        openParents()
        screenshot("1-eltern")
        device.findObject(By.res("parent_list")).scroll(Direction.DOWN, 0.8f)
        screenshot("1b-einstellungen")
        startKidMode()
    }

    private fun startKidMode() {
        waitFor("start").click()
        val start = waitFor("dialog_start")
        screenshot("2-erklaerung")
        start.click()
    }

    /** Das Foto füllt nur die Mitte. Vergrößert reicht es bis in den schwarzen Rand darüber. */
    private fun assertZoomSpringsBack() {
        fun isBlackAbove(): Boolean {
            val shot = instrumentation.uiAutomation.takeScreenshot()
            return shot.getPixel(shot.width / 2, shot.height / 5) == Color.BLACK
        }
        assertTrue("Rand ist nicht schwarz", isBlackAbove())
        val y = device.displayHeight / 2f
        val center = device.displayWidth / 2f
        var zoomed = false
        twoFingers(listOf(center - 60 to y, center + 60 to y)) { move ->
            for (step in 1..10) move(listOf(center - 60 - step * 35 to y, center + 60 + step * 35 to y))
            SystemClock.sleep(500)
            zoomed = !isBlackAbove()
        }
        assertTrue("Zoom vergrößert nicht", zoomed)
        SystemClock.sleep(1_500)
        assertTrue("Zoom springt nicht zurück", isBlackAbove())
        assertNotNull(find("page_0"))
    }

    /** Zwei Finger 2,4 s in gegenüberliegende Ecken legen. */
    private fun hold(falling: Boolean) {
        val inset = 60f
        val w = device.displayWidth.toFloat()
        val h = device.displayHeight.toFloat()
        val points = if (falling) {
            listOf(inset to inset, w - inset to h - inset)
        } else {
            listOf(inset to h - inset, w - inset to inset)
        }
        twoFingers(points) { SystemClock.sleep(2_400) }
    }

    /** Legt zwei Finger auf, führt [whileDown] aus und hebt sie wieder ab. */
    private fun twoFingers(
        points: List<Pair<Float, Float>>,
        whileDown: (move: (List<Pair<Float, Float>>) -> Unit) -> Unit,
    ) {
        val properties = Array(2) { PointerProperties().apply { id = it; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(2) {
            PointerCoords().apply { x = points[it].first; y = points[it].second; pressure = 1f; size = 1f }
        }
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, count: Int) {
            val event = MotionEvent.obtain(
                down, SystemClock.uptimeMillis(), action, count, properties, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
            val delivered = instrumentation.uiAutomation.injectInputEvent(event, true)
            // Beim Loslassen darf die Kinderansicht schon geschlossen sein, dann fehlt der Empfänger.
            if (action == MotionEvent.ACTION_DOWN) assertTrue(delivered)
            event.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1)
        send(MotionEvent.ACTION_POINTER_DOWN or second, 2)
        whileDown { moved ->
            moved.forEachIndexed { i, (x, y) -> coords[i].x = x; coords[i].y = y }
            send(MotionEvent.ACTION_MOVE, 2)
        }
        send(MotionEvent.ACTION_POINTER_UP or second, 2)
        send(MotionEvent.ACTION_UP, 1)
    }

    private fun swipeLeft() = swipe(0.8f, 0.2f)
    private fun swipeRight() = swipe(0.2f, 0.8f)
    private fun swipe(from: Float, to: Float) {
        val y = device.displayHeight / 2
        device.swipe((device.displayWidth * from).toInt(), y, (device.displayWidth * to).toInt(), y, 12)
    }

    private fun tapCenter() {
        device.click(device.displayWidth / 2, device.displayHeight / 2)
    }

    private fun find(tag: String): UiObject2? = device.findObject(By.res(tag))

    private fun waitFor(tag: String): UiObject2 {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        var found: UiObject2? = null
        while (found == null && SystemClock.uptimeMillis() < end) {
            // Auf langsamen Emulatoren meldet sich manchmal der Launcher als „reagiert nicht“.
            device.findObject(By.res("android:id/aerr_wait"))?.click()
            found = device.wait(Until.findObject(By.res(tag)), 1_000)
        }
        if (found == null) screenshot("fehler-$tag")
        return checkNotNull(found) { "Nicht gefunden: $tag" }
    }

    /** Die geräteweit gültige Regel. Ab Android 15 liefert die API einer App nur noch deren eigene. */
    private fun systemPolicy(): String {
        val line = device.executeShellCommand("dumpsys notification").lines().find { "mConsolidatedPolicy=" in it }
        // SCREEN_ON ergänzt Android beim Neuberechnen selbst, sobald PEEK gesetzt ist (ZenModeConfig).
        return checkNotNull(line) { "Regel für „Nicht stören“ nicht gefunden" }
            .trim().replace("SUPPRESSED_EFFECT_SCREEN_ON,", "")
    }

    private fun assertVolumeLocked() {
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        repeat(2) { device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN) }
        SystemClock.sleep(500)
        val focus = device.executeShellCommand("dumpsys window").lines().filter { "mCurrentFocus" in it }
        assertEquals("Fokus: $focus", volume, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 60_000
        while (!condition()) {
            assertTrue(message, SystemClock.uptimeMillis() < end)
            SystemClock.sleep(500)
        }
    }

    private fun isPinned() = context.getSystemService(ActivityManager::class.java).lockTaskModeState !=
        ActivityManager.LOCK_TASK_MODE_NONE

    private fun screenshot(name: String) {
        // Der Android-Build holt diesen Ordner nach dem Test vom Gerät.
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        device.takeScreenshot(File(dir, "$name.png"), 0.4f, 90)
    }

    private fun insertPhoto(label: String, color: Int) {
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(color)
            drawText(label, 600f, 600f, Paint().apply {
                this.color = Color.WHITE
                textSize = 500f
                textAlign = Paint.Align.CENTER
            })
        }
        insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "foto-$label.jpg", "image/jpeg") {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
    }

    private fun insertVideo() =
        insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video.mp4", "video/mp4") { out ->
            instrumentation.context.assets.open("test.mp4").use { it.copyTo(out) }
        }

    private fun insert(collection: Uri, name: String, mime: String, write: (OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val takenAt = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/$ALBUM")
            put(MediaStore.MediaColumns.DATE_TAKEN, takenAt)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        // Kurz nach dem Start des Emulators nimmt der Speicher noch nichts an, obwohl Lesen schon klappt.
        var created: Uri? = null
        waitUntil("Speicher nimmt $name nicht an") {
            created = resolver.insert(collection, values)
            created != null
        }
        val uri = checkNotNull(created)
        inserted += uri
        checkNotNull(resolver.openOutputStream(uri)).use(write)
        val done = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            put(MediaStore.MediaColumns.DATE_TAKEN, takenAt) // Der Medienscanner kann den Wert überschreiben.
        }
        resolver.update(uri, done, null, null)
    }

    private companion object {
        const val ALBUM = "Urlaub"
        const val TIMEOUT = 15_000L
    }
}
