package app.romevi

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_ZOOM = 4f

/**
 * Vergrößert mit zwei Fingern und springt beim Loslassen zurück. Ein Kleinkind kann so nie in einem
 * vergrößerten Bild festhängen. Ein einzelner Finger bleibt zum Wischen frei.
 */
@Composable
fun Modifier.pinchZoom(onZooming: (Boolean) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val zooming by rememberUpdatedState(onZooming)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    return this
        .pointerInput(Unit) {
            var release: Job? = null
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var active = false
                try {
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2) {
                            if (!active) {
                                active = true
                                release?.cancel()
                                zooming(true)
                            }
                            val old = scale
                            scale = (old * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                            // Der Punkt zwischen den Fingern bleibt unter den Fingern.
                            val focus = event.calculateCentroid(useCurrent = false) - size.center.toOffset()
                            val moved = focus - (focus - offset) * (scale / old) + event.calculatePan()
                            val maxX = size.width * (scale - 1) / 2
                            val maxY = size.height * (scale - 1) / 2
                            offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
                        }
                        if (active) event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    if (active) {
                        zooming(false)
                        val fromScale = scale
                        val fromOffset = offset
                        release = scope.launch {
                            animate(1f, 0f) { rest, _ ->
                                scale = 1f + (fromScale - 1f) * rest
                                offset = fromOffset * rest
                            }
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        }
}
