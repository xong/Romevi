package app.romevi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ParentScreen(
    stateFlow: StateFlow<ParentState>,
    onRequestAccess: () -> Unit,
    onChange: (Settings) -> Unit,
    onOpenSecurity: () -> Unit,
    onStart: () -> Unit,
) {
    val state by stateFlow.collectAsStateWithLifecycle()
    var explainGesture by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        bottomBar = {
            if (state.access != Access.NONE) {
                StartBar(state.selectedCount) {
                    if (state.settings.gestureExplained) onStart() else explainGesture = true
                }
            }
        },
    ) { padding ->
        if (state.access == Access.NONE) {
            PermissionRequest(Modifier.padding(padding), onRequestAccess)
        } else {
            ParentContent(state, padding, onRequestAccess, onChange, onOpenSecurity)
        }
    }

    if (explainGesture) {
        AlertDialog(
            onDismissRequest = { explainGesture = false },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            title = { Text(stringResource(R.string.exit_title)) },
            text = { ExitSteps() },
            confirmButton = {
                Button(
                    onClick = {
                        explainGesture = false
                        onChange(state.settings.copy(gestureExplained = true))
                        onStart()
                    },
                    modifier = Modifier.testTag("dialog_start"),
                ) { Text(stringResource(R.string.dialog_start)) }
            },
            dismissButton = {
                TextButton({ explainGesture = false }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }
}

@Composable
private fun PermissionRequest(modifier: Modifier, onRequestAccess: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.permission_text), style = MaterialTheme.typography.bodyLarge)
        Button(onRequestAccess, Modifier.testTag("grant")) { Text(stringResource(R.string.permission_grant)) }
    }
}

@Composable
private fun StartBar(count: Int, onStart: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (count > 0) {
                    pluralStringResource(R.plurals.start_count, count, count)
                } else {
                    stringResource(R.string.start_hint)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onStart,
                Modifier.fillMaxWidth().height(56.dp).testTag("start"),
                enabled = count > 0,
            ) { Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun ParentContent(
    state: ParentState,
    padding: PaddingValues,
    onRequestAccess: () -> Unit,
    onChange: (Settings) -> Unit,
    onOpenSecurity: () -> Unit,
) {
    val settings = state.settings
    val albums = state.albums
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = Modifier.fillMaxSize().padding(padding).testTag("parent_list"),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        fullWidth("albums_title") {
            Column {
                Text(stringResource(R.string.albums_title), style = MaterialTheme.typography.headlineSmall)
                Row {
                    TextButton({ onChange(settings.copy(albums = albums.orEmpty().map { it.id }.toSet())) }) {
                        Text(stringResource(R.string.albums_all))
                    }
                    TextButton({ onChange(settings.copy(albums = emptySet())) }) {
                        Text(stringResource(R.string.albums_none))
                    }
                }
                if (state.access == Access.PARTIAL) {
                    Text(stringResource(R.string.permission_partial))
                    TextButton(onRequestAccess) { Text(stringResource(R.string.permission_partial_change)) }
                }
            }
        }
        when {
            albums == null -> fullWidth("loading") {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() }
            }
            albums.isEmpty() -> fullWidth("empty") { Text(stringResource(R.string.albums_empty)) }
            else -> items(albums, key = { "album_${it.id}" }) { album ->
                AlbumTile(album, album.id in settings.albums) { selected ->
                    val ids = if (selected) settings.albums + album.id else settings.albums - album.id
                    onChange(settings.copy(albums = ids))
                }
            }
        }
        fullWidth("options") {
            Column {
                Text(stringResource(R.string.options_title), style = MaterialTheme.typography.titleLarge)
                Option(R.string.option_photos, settings.photos) { onChange(settings.copy(photos = it)) }
                Option(R.string.option_videos, settings.videos) { onChange(settings.copy(videos = it)) }
                Option(R.string.option_shuffle, settings.shuffle) { onChange(settings.copy(shuffle = it)) }
                Option(R.string.option_autoplay, settings.autoplay) { onChange(settings.copy(autoplay = it)) }
                Option(R.string.option_volume, settings.lockVolume) { onChange(settings.copy(lockVolume = it)) }
            }
        }
        fullWidth("exit") {
            InfoCard(R.string.exit_title) { ExitSteps() }
        }
        fullWidth("pin") {
            InfoCard(R.string.pin_title) {
                Text(stringResource(R.string.pin_text))
                OutlinedButton(onOpenSecurity) { Text(stringResource(R.string.pin_button)) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.fullWidth(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun AlbumTile(album: Album, selected: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .clip(shape)
            .toggleable(selected, role = Role.Checkbox, onValueChange = onSelect)
            .testTag("album_${album.name}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            AsyncImage(
                model = album.items.first().uri,
                contentDescription = null,
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(colors.surfaceContainerHighest)
                    .then(if (selected) Modifier.border(4.dp, colors.primary, shape) else Modifier),
                contentScale = ContentScale.Crop,
            )
            if (selected) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .background(colors.primary, CircleShape)
                        .padding(4.dp),
                )
            }
        }
        Text(
            album.name ?: stringResource(R.string.album_unnamed),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("${album.items.size}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Option(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun InfoCard(title: Int, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ExitSteps() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.exit_step_1))
        Text(stringResource(R.string.exit_step_2))
    }
}
