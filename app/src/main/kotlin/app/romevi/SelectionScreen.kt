package app.romevi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Was ein Tipp auf ein Bild bewirkt. */
private enum class TapMode { HIDE, FAVORITE }

@Composable
fun SelectionScreen(state: SelectionState, onChange: (Selection) -> Unit, onDone: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(TapMode.HIDE) }
    Scaffold(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        topBar = { SelectionHeader(mode) { mode = it } },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Button(
                    onDone,
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(56.dp)
                        .testTag("selection_done"),
                ) { Text(stringResource(R.string.selection_done), style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) { padding ->
        val albums = state.albums
        if (albums == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else {
            SelectionGrid(albums, state.selection, mode, padding, onChange)
        }
    }
}

@Composable
private fun SelectionHeader(mode: TapMode, onMode: (TapMode) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.selection_title), style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == TapMode.HIDE,
                    onClick = { onMode(TapMode.HIDE) },
                    label = { Text(stringResource(R.string.selection_mode_hide)) },
                    modifier = Modifier.testTag("mode_hide"),
                )
                FilterChip(
                    selected = mode == TapMode.FAVORITE,
                    onClick = { onMode(TapMode.FAVORITE) },
                    label = { Text(stringResource(R.string.selection_mode_favorite)) },
                    modifier = Modifier.testTag("mode_favorite"),
                )
            }
            Text(
                stringResource(
                    if (mode == TapMode.HIDE) R.string.selection_hint_hide else R.string.selection_hint_favorite,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SelectionGrid(
    albums: List<Album>,
    selection: Selection,
    mode: TapMode,
    padding: PaddingValues,
    onChange: (Selection) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = Modifier.fillMaxSize().padding(padding).testTag("selection_grid"),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        albums.forEach { album ->
            item(key = "title_${album.id}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    album.name ?: stringResource(R.string.album_unnamed),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(album.items, key = { it.key }) { item ->
                SelectionTile(
                    item = item,
                    hidden = item.key in selection.hidden,
                    favorite = item.key in selection.favorites,
                    mode = mode,
                ) {
                    onChange(
                        when (mode) {
                            TapMode.HIDE -> selection.toggleHidden(item.key)
                            TapMode.FAVORITE -> selection.toggleFavorite(item.key)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionTile(
    item: MediaItem,
    hidden: Boolean,
    favorite: Boolean,
    mode: TapMode,
    onToggle: () -> Unit,
) {
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .toggleable(
                value = if (mode == TapMode.HIDE) hidden else favorite,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .testTag("selection_item"),
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = stringResource(if (item.isVideo) R.string.selection_video else R.string.selection_photo),
            modifier = Modifier.fillMaxSize().alpha(if (hidden) 0.25f else 1f),
            error = painterResource(R.drawable.ic_broken),
            contentScale = ContentScale.Crop,
        )
        if (item.isVideo) Badge(R.drawable.ic_play, null, Modifier.align(Alignment.BottomStart))
        if (hidden) Badge(R.drawable.ic_hidden, R.string.selection_is_hidden, Modifier.align(Alignment.Center))
        if (favorite) Badge(R.drawable.ic_heart, R.string.selection_is_favorite, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Badge(icon: Int, description: Int?, modifier: Modifier) {
    Icon(
        painterResource(icon),
        contentDescription = description?.let { stringResource(it) },
        tint = Color.White,
        modifier = modifier
            .padding(6.dp)
            .size(28.dp)
            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            .padding(5.dp),
    )
}

/** Abschnitt auf der Startseite für Eltern. */
@Composable
fun SelectionSection(enabled: Boolean, onOpen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onOpen, Modifier.testTag("choose_items"), enabled = enabled) {
            Text(stringResource(R.string.selection_open))
        }
        Text(stringResource(R.string.selection_open_hint), style = MaterialTheme.typography.bodySmall)
    }
}
