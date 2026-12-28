package app.romevi

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SelectionState(
    /** null, solange noch geladen wird. */
    val albums: List<Album>? = null,
    val selection: Selection = Selection(),
)

class SelectionViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SelectionStore(application)
    private val repository = MediaRepository(application)
    private var started = false

    private val _state = MutableStateFlow(SelectionState(selection = store.load()))
    val state: StateFlow<SelectionState> = _state.asStateFlow()

    fun load(albums: Set<String>, photos: Boolean, videos: Boolean) {
        if (started) return // Nach dem Drehen ist schon alles da.
        started = true
        viewModelScope.launch {
            val loaded = repository.load(photos, videos).filter { it.albumId in albums }.toAlbums()
            _state.update { it.copy(albums = loaded) }
        }
    }

    fun change(selection: Selection) {
        store.save(selection)
        _state.update { it.copy(selection = selection) }
    }
}

/** Für Eltern: einzelne Medien der gewählten Alben ausblenden oder als Favorit markieren. */
class SelectionActivity : ComponentActivity() {

    private val viewModel: SelectionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.load(
            albums = intent.getStringArrayExtra(EXTRA_ALBUMS).orEmpty().toSet(),
            photos = intent.getBooleanExtra(EXTRA_PHOTOS, true),
            videos = intent.getBooleanExtra(EXTRA_VIDEOS, true),
        )
        setContent {
            RomeviTheme {
                val state = viewModel.state.collectAsStateWithLifecycle()
                SelectionScreen(state.value, onChange = viewModel::change, onDone = ::finish)
            }
        }
    }

    companion object {
        private const val EXTRA_ALBUMS = "albums"
        private const val EXTRA_PHOTOS = "photos"
        private const val EXTRA_VIDEOS = "videos"

        fun intent(context: Context, albums: Set<String>, photos: Boolean, videos: Boolean): Intent =
            Intent(context, SelectionActivity::class.java)
                .putExtra(EXTRA_ALBUMS, albums.toTypedArray())
                .putExtra(EXTRA_PHOTOS, photos)
                .putExtra(EXTRA_VIDEOS, videos)
    }
}
