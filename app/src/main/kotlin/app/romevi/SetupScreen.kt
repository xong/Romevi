package app.romevi

import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

private const val STEPS = 3

/** Geführte Ersteinrichtung: Beenden üben, PIN beim Lösen, „Nicht stören“. */
@Composable
fun SetupScreen(
    canUseDoNotDisturb: Boolean,
    onOpenSecurity: () -> Unit,
    onAllowDoNotDisturb: () -> Unit,
    onGesturePractised: () -> Unit,
    onDone: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val next: () -> Unit = { if (step < STEPS - 1) step++ else onDone() }
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.testTag("setup_$step")) {
        when (step) {
            0 -> GesturePractice(onGesturePractised, next)
            1 -> SetupStep(step, R.string.pin_title, next) {
                Text(stringResource(R.string.pin_text), textAlign = TextAlign.Center)
                OutlinedButton(onOpenSecurity) { Text(stringResource(R.string.pin_button)) }
            }
            else -> SetupStep(step, R.string.setup_dnd_title, next) {
                Text(stringResource(R.string.setup_dnd_text), textAlign = TextAlign.Center)
                if (canUseDoNotDisturb) {
                    Text(stringResource(R.string.setup_dnd_ok), color = MaterialTheme.colorScheme.primary)
                } else {
                    OutlinedButton(onAllowDoNotDisturb) { Text(stringResource(R.string.setup_dnd_button)) }
                }
            }
        }
    }
}

@Composable
private fun SetupStep(
    step: Int,
    title: Int,
    onNext: () -> Unit,
    onSkip: (() -> Unit)? = null,
    nextEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.setup_step, step + 1, STEPS), style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Column(
            Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onSkip != null) {
                TextButton(onSkip, Modifier.testTag("setup_later")) { Text(stringResource(R.string.setup_later)) }
            }
            Button(onNext, Modifier.testTag("setup_next"), enabled = nextEnabled) {
                Text(stringResource(if (step < STEPS - 1) R.string.setup_next else R.string.setup_done))
            }
        }
    }
}

/** Übungsfeld mit derselben Erkennung wie in der Kinderansicht. */
@Composable
private fun GesturePractice(onPractised: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val practised by rememberUpdatedState(onPractised)
    val gesture = remember { ExitGesture() }
    var firstDone by remember { mutableStateOf<ExitGesture.Diagonal?>(null) }
    var complete by rememberSaveable { mutableStateOf(false) }

    // Wie in der Kinderansicht: Sonst liegen die unteren Ecken unter Androids Navigationsleiste.
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    LaunchedEffect(complete) {
        while (!complete) {
            when (gesture.tick(SystemClock.uptimeMillis())) {
                ExitGesture.Event.FIRST_DONE -> context.vibrateShortly()
                ExitGesture.Event.COMPLETE -> {
                    context.vibrateShortly()
                    complete = true
                    practised()
                }
                ExitGesture.Event.NONE -> Unit
            }
            firstDone = gesture.firstDone
            delay(50)
        }
    }

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            val corner = minOf(ExitGesture.CORNER_DP.dp.toPx(), minOf(size.width, size.height) / 3f)
            awaitPointerEventScope {
                while (true) {
                    // Initial: Die Berührungen zählen auch dann, wenn ein Element darüber sie verarbeitet.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val touches = event.changes.filter { it.pressed }.map { Touch(it.position.x, it.position.y) }
                    gesture.onTouches(
                        touches, size.width.toFloat(), size.height.toFloat(), corner, SystemClock.uptimeMillis(),
                    )
                }
            }
        },
    ) {
        if (!complete) {
            val target = when (firstDone) {
                null, ExitGesture.Diagonal.RISING -> ExitGesture.Diagonal.FALLING
                ExitGesture.Diagonal.FALLING -> ExitGesture.Diagonal.RISING
            }
            CornerMarks(target, MaterialTheme.colorScheme.primary)
        }
        SetupStep(
            step = 0,
            title = R.string.setup_gesture_title,
            onNext = onNext,
            onSkip = onNext.takeIf { !complete },
            nextEnabled = complete,
        ) {
            Text(
                stringResource(
                    when {
                        complete -> R.string.setup_gesture_ok
                        firstDone != null -> R.string.setup_gesture_second
                        else -> R.string.setup_gesture_text
                    },
                ),
                Modifier.testTag(if (complete) "setup_gesture_ok" else "setup_gesture"),
                textAlign = TextAlign.Center,
            )
        }
    }
}
