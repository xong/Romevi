package app.romevi

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil3.compose.AsyncImage

@Composable
fun KidScreen(
    items: List<MediaItem>?,
    locked: Boolean,
    timeOver: Boolean,
    autoplay: Boolean,
    cornerHint: ExitGesture.Diagonal?,
    onLock: () -> Unit,
    onLeave: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .semantics { testTagsAsResourceId = true },
    ) {
        when {
            !locked -> LockScreen(onLock, onLeave)
            timeOver -> TimeOverScreen()
            items == null -> Unit
            items.isEmpty() -> Text(
                stringResource(R.string.kid_empty),
                Modifier.align(Alignment.Center).padding(32.dp),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            else -> MediaPager(items, autoplay)
        }
        if (locked && cornerHint != null) CornerDots(cornerHint)
    }
}

/** Zeigt nach dem ersten Schritt der Eltern-Geste, welche Ecken als Nächstes dran sind. */
@Composable
private fun CornerDots(done: ExitGesture.Diagonal) {
    val corners = when (done) {
        ExitGesture.Diagonal.FALLING -> listOf(Alignment.BottomStart, Alignment.TopEnd)
        ExitGesture.Diagonal.RISING -> listOf(Alignment.TopStart, Alignment.BottomEnd)
    }
    Box(Modifier.fillMaxSize().testTag("corner_hint")) {
        corners.forEach {
            Box(Modifier.align(it).padding(40.dp).size(24.dp).background(Color.White.copy(alpha = 0.7f), CircleShape))
        }
    }
}

@Composable
private fun LockScreen(onLock: () -> Unit, onLeave: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.lock_title),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(R.string.lock_text),
            Modifier.widthIn(max = 420.dp),
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
        Button(onLock) { Text(stringResource(R.string.lock_button)) }
        TextButton(onLeave) { Text(stringResource(R.string.lock_back), color = Color.White) }
    }
}

/** Bleibt angepinnt: Weiter geht es nur mit der Eltern-Geste. */
@Composable
private fun TimeOverScreen() {
    Column(
        Modifier.fillMaxSize().padding(32.dp).testTag("time_over"),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_moon),
            contentDescription = null,
            tint = Color(0xFFF2A63B),
            modifier = Modifier.size(160.dp),
        )
        Text(
            stringResource(R.string.time_over),
            color = Color.White,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MediaPager(items: List<MediaItem>, autoplay: Boolean) {
    val pagerState = rememberPagerState { items.size }
    val video = rememberVideoState()

    // Ein einziger Player für alle Seiten: Es kann nie mehr als ein Video laufen.
    LaunchedEffect(pagerState.settledPage) {
        val item = items[pagerState.settledPage]
        if (item.isVideo) video.open(item, autoplay) else video.close()
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize().testTag("pager"),
        beyondViewportPageCount = 1,
        key = { items[it].uri.toString() },
    ) { page ->
        val item = items[page]
        val isCurrent = page == pagerState.settledPage
        Box(Modifier.fillMaxSize().testTag(if (isCurrent) "page_$page" else "")) {
            // Bei Videos ist das ein Standbild, bis der Player das erste Bild liefert.
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                error = painterResource(R.drawable.ic_broken),
                contentScale = ContentScale.Fit,
            )
            if (item.isVideo) VideoLayer(video.takeIf { isCurrent })
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoLayer(video: VideoState?) {
    if (video != null && !video.failed) {
        // TextureView statt SurfaceView, damit das Video beim Wischen sauber mitläuft.
        ContentFrame(
            player = video.player,
            modifier = Modifier.fillMaxSize(),
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            shutter = {},
        )
    }
    val showButton = video == null || (!video.playing && !video.failed)
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = video != null,
            ) { video?.toggle() },
        contentAlignment = Alignment.Center,
    ) {
        if (showButton) {
            Icon(
                painterResource(R.drawable.ic_play),
                contentDescription = stringResource(R.string.play),
                tint = Color.White,
                modifier = Modifier
                    .alpha(0.9f)
                    .size(112.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(20.dp)
                    .testTag("play"),
            )
        }
    }
}

private class VideoState(val player: ExoPlayer) : Player.Listener {
    /** Soll gerade laufen, auch während kurz nachgeladen wird. */
    var playing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun open(item: MediaItem, autoplay: Boolean) {
        failed = false
        player.setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
        player.prepare()
        player.playWhenReady = autoplay
        update()
    }

    fun close() {
        player.stop()
        player.clearMediaItems()
    }

    fun toggle() {
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }
            player.playWhenReady -> player.pause()
            else -> player.play()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = update()

    override fun onPlaybackStateChanged(playbackState: Int) = update()

    override fun onPlayerError(error: PlaybackException) {
        failed = true
        update()
    }

    private fun update() {
        playing = player.playWhenReady &&
            (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY)
    }
}

@Composable
private fun rememberVideoState(): VideoState {
    val context = LocalContext.current
    val view = LocalView.current
    val state = remember {
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val player = ExoPlayer.Builder(context)
            .setAudioAttributes(audio, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        VideoState(player).also(player::addListener)
    }
    DisposableEffect(state) { onDispose { state.player.release() } }
    LifecycleStartEffect(state) { onStopOrDispose { state.player.pause() } }
    // Bildschirm nur während eines laufenden Videos wach halten.
    DisposableEffect(state.playing) {
        view.keepScreenOn = state.playing
        onDispose { view.keepScreenOn = false }
    }
    return state
}
