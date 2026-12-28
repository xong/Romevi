package app.romevi

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Nimmt die Bilder für den Eintrag im Play Store auf, mit gezeichneten Beispielbildern statt echter Fotos.
 * Läuft nur mit dem Argument storeScreenshots=true und braucht Android 13 oder neuer (Sprache je App).
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val inserted = mutableListOf<Uri>()
    private val shots = File(context.cacheDir, "store").apply {
        deleteRecursively()
        mkdirs()
    }

    @Before
    fun prepare() {
        assumeTrue(arguments.getString("storeScreenshots") == "true")
        shell("settings put global hide_error_dialogs 1")
        shell("settings put secure immersive_mode_confirmations confirmed")
        device.wakeUp()
        shell("wm dismiss-keyguard")
        // Aufgeräumte Statusleiste: feste Uhrzeit, voller Akku, keine Benachrichtigungen.
        shell("settings put global sysui_demo_allowed 1")
        demo("enter")
        demo("clock -e hhmm 1000")
        demo("battery -e level 100 -e plugged false")
        demo("network -e wifi show -e level 4 -e fully true")
        demo("notifications -e visible false")
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        device.setOrientationNatural()
    }

    @After
    fun cleanUp() {
        inserted.forEach { context.contentResolver.delete(it, null, null) }
        if (arguments.getString("storeScreenshots") != "true") return
        demo("exit")
        shell("cmd locale set-app-locales ${context.packageName} --locales ''")
        device.unfreezeRotation()
    }

    @Test
    fun germanAndEnglish() {
        val zoo = "Zoo" to listOf("duck", "penguin", "lion")
        val winter = "Winter" to listOf("snowman")
        val holiday = listOf("tent", "balloon", "beach")
        shoot("de-DE", listOf("Urlaub" to holiday, "Geburtstag" to listOf("cake"), winter, zoo))
        shoot("en-US", listOf("Vacation" to holiday, "Birthday" to listOf("cake"), winter, zoo))

        // Erst jetzt ablegen: Der Zielordner erscheint sonst als eigenes Album in den Bildern.
        val target = File(checkNotNull(arguments.getString("additionalTestOutputDir")))
        shots.listFiles().orEmpty().forEach { it.copyTo(File(target, it.name), overwrite = true) }
    }

    private fun shoot(locale: String, albums: List<Pair<String, List<String>>>) {
        shell("cmd locale set-app-locales ${context.packageName} --locales $locale")
        albums.forEach { (album, pictures) -> pictures.forEach { insert(album, it) } }
        val app = AppStore(context)
        app.profiles().drop(1).forEach { app.deleteProfile(it.id) }
        app.rename(Profile.FIRST_ID, "Emma")
        app.addProfile("Ben")
        app.activeProfile = Profile.FIRST_ID
        app.gestureExplained = true
        SelectionStore(context).save(Selection())
        SettingsStore(context).save(Settings(timeLimitMinutes = 20))

        app.setupDone = false
        openMain()
        waitFor("setup_gesture")
        screenshot(locale, "5-beenden")

        app.setupDone = true
        openMain()
        listOf(albums[0].first, albums[3].first).forEach { waitFor("album_$it").click() }
        screenshot(locale, "2-alben")
        device.findObject(By.res("parent_list")).scrollUntil(Direction.DOWN, Until.findObject(By.res("choose_items")))
        repeat(2) { device.findObject(By.res("parent_list")).scroll(Direction.DOWN, 0.6f) }
        device.findObject(By.res("parent_list")).scroll(Direction.DOWN, 0.4f) // bis das Zeitlimit zu sehen ist
        screenshot(locale, "4-einstellungen")

        waitFor("start").click()
        device.wait(Until.findObject(By.res("com.android.systemui", "screen_pinning_ok_button")), TIMEOUT).click()
        waitFor("page_0")
        device.wait(Until.findObject(By.text("Got it")), 5_000)?.click()
        SystemClock.sleep(6_000) // Androids Hinweis „App ist angepinnt“ verschwindet.
        screenshot(locale, "1-loewe")
        val y = device.displayHeight / 2
        device.swipe(device.displayWidth * 4 / 5, y, device.displayWidth / 5, y, 12)
        waitFor("page_1")
        screenshot(locale, "3-pinguin")
        hold(falling = true)
        hold(falling = false)
        waitFor("start")
        inserted.forEach { context.contentResolver.delete(it, null, null) }
        inserted.clear()
    }

    private fun openMain() = context.startActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun waitFor(tag: String) =
        checkNotNull(device.wait(Until.findObject(By.res(tag)), TIMEOUT)) {
            val texts = device.findObjects(By.textContains("")).mapNotNull { it.text }
            "$tag fehlt. Zu sehen ist ${device.currentPackageName}: $texts\n${shell("logcat -b crash -d -t 40")}"
        }

    private fun shell(command: String) = device.executeShellCommand(command)

    private fun demo(command: String) = shell("am broadcast -a com.android.systemui.demo -e command $command")

    private fun screenshot(locale: String, name: String) {
        SystemClock.sleep(2_000)
        device.takeScreenshot(File(shots, "store-$locale-$name.png"), 1f, 100)
    }

    /** Zwei Finger 2,4 s in gegenüberliegende Ecken legen. */
    private fun hold(falling: Boolean) {
        val inset = 60f
        val right = device.displayWidth - inset
        val bottom = device.displayHeight - inset
        val points = if (falling) listOf(inset to inset, right to bottom) else listOf(right to inset, inset to bottom)
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, count: Int) {
            val properties = Array(count) { PointerProperties().apply { id = it } }
            val coords = Array(count) {
                PointerCoords().apply {
                    x = points[it].first
                    y = points[it].second
                    pressure = 1f
                    size = 1f
                }
            }
            val event = MotionEvent.obtain(
                start, SystemClock.uptimeMillis(), action, count, properties, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1)
        send(MotionEvent.ACTION_POINTER_DOWN or second, 2)
        repeat(24) {
            SystemClock.sleep(100)
            send(MotionEvent.ACTION_MOVE, 2)
        }
        send(MotionEvent.ACTION_POINTER_UP or second, 2)
        send(MotionEvent.ACTION_UP, 1)
        SystemClock.sleep(300)
    }

    private fun insert(album: String, picture: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$picture.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/$album")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var created: Uri? = null
        repeat(60) {
            if (created == null) {
                created = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (created == null) SystemClock.sleep(1_000)
            }
        }
        val uri = checkNotNull(created) { "Speicher nimmt $picture nicht an" }
        inserted += uri
        checkNotNull(resolver.openOutputStream(uri)).use { out ->
            instrumentation.context.assets.open("store/$picture.jpg").use { it.copyTo(out) }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        SystemClock.sleep(1_100) // Die App sortiert nach dem Sekundenzeitpunkt.
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
