package app.romevi

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Access { NONE, PARTIAL, FULL }

data class ParentState(
    val access: Access = Access.NONE,
    val albums: List<Album>? = null,
    val settings: Settings = Settings(),
    val canUseDoNotDisturb: Boolean = false,
    val profiles: List<Profile> = emptyList(),
    val activeProfile: String = Profile.FIRST_ID,
    val gestureExplained: Boolean = false,
    val setupDone: Boolean = false,
    val selection: Selection = Selection(),
) {
    val selectedCount: Int
        get() = albums.orEmpty().filter { it.id in settings.albums }
            .sumOf { album -> album.items.count { selection.allows(it.key, settings.onlyFavorites) } }
}

class ParentViewModel(application: Application) : AndroidViewModel(application) {
    private val app = AppStore(application)
    private val repository = MediaRepository(application)
    private val guard = DeviceGuard(application)
    private val selectionStore = SelectionStore(application)
    private var loading: Job? = null

    private val _state = MutableStateFlow(
        ParentState(
            profiles = app.profiles(),
            activeProfile = app.activeProfile,
            gestureExplained = app.gestureExplained,
            setupDone = app.setupDone,
        ).withStoredSettings(),
    )
    val state: StateFlow<ParentState> = _state.asStateFlow()

    private fun ParentState.withStoredSettings() =
        copy(settings = SettingsStore(getApplication(), activeProfile).load())

    private fun refresh(access: Access) {
        _state.update { it.copy(access = access) }
        loading?.cancel()
        if (access == Access.NONE) return
        loading = viewModelScope.launch {
            val settings = _state.value.settings
            val albums = repository.load(settings.photos, settings.videos).toAlbums()
            _state.update { it.copy(albums = albums) }
        }
    }

    /** Bei jeder Rückkehr zur Startseite, auch aus den Android-Einstellungen. */
    fun onReturn(access: Access) {
        guard.restore() // Falls die Kinderansicht nicht regulär beendet wurde.
        _state.update { it.copy(canUseDoNotDisturb = guard.canUseDoNotDisturb, selection = selectionStore.load()) }
        refresh(access)
    }

    fun change(settings: Settings) {
        val old = _state.value.settings
        SettingsStore(getApplication(), _state.value.activeProfile).save(settings)
        _state.update { it.copy(settings = settings) }
        if (old.photos != settings.photos || old.videos != settings.videos) refresh(_state.value.access)
    }

    fun onGestureExplained() {
        app.gestureExplained = true
        _state.update { it.copy(gestureExplained = true) }
    }

    fun setSetupDone(done: Boolean) {
        app.setupDone = done
        _state.update { it.copy(setupDone = done) }
    }

    val profileActions = object : ProfileActions {
        override fun select(id: String) {
            app.activeProfile = id
            reload()
        }

        override fun add(name: String) = select(app.addProfile(name).id)

        override fun rename(id: String, name: String) {
            app.rename(id, name)
            reload()
        }

        override fun delete(id: String) {
            app.deleteProfile(id)
            SettingsStore(getApplication(), id).delete()
            reload()
        }

        private fun reload() {
            _state.update {
                it.copy(profiles = app.profiles(), activeProfile = app.activeProfile).withStoredSettings()
            }
            // Das andere Profil kann Fotos oder Videos ausblenden, dann ändern sich die Alben.
            refresh(_state.value.access)
        }
    }
}

/** Startseite für Eltern: Alben auswählen, Einstellungen, Kinderansicht starten. */
class MainActivity : ComponentActivity() {

    private val viewModel: ParentViewModel by viewModels()

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            // Nach zweimaligem Ablehnen zeigt Android keinen Dialog mehr, dann hilft nur die Einstellungsseite.
            val blocked = currentAccess() == Access.NONE &&
                result.keys.none { shouldShowRequestPermissionRationale(it) }
            if (blocked) openAppSettings()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RomeviTheme {
                ParentScreen(
                    stateFlow = viewModel.state,
                    onRequestAccess = { permissionRequest.launch(mediaPermissions) },
                    onChange = viewModel::change,
                    onOpenSecurity = { open(Intent(SystemSettings.ACTION_SECURITY_SETTINGS)) },
                    onAllowDoNotDisturb = {
                        open(Intent(SystemSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    },
                    profiles = viewModel.profileActions,
                    onSupport = { open(Intent(Intent.ACTION_VIEW, SUPPORT_URL.toUri())) },
                    onGestureExplained = viewModel::onGestureExplained,
                    onSetupDone = viewModel::setSetupDone,
                    onChooseItems = {
                        val settings = viewModel.state.value.settings
                        startActivity(
                            SelectionActivity.intent(this, settings.albums, settings.photos, settings.videos),
                        )
                    },
                    onStart = { startActivity(KidActivity.intent(this)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onReturn(currentAccess())
    }

    private fun currentAccess(): Access = when {
        Build.VERSION.SDK_INT < 33 -> if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.FULL else Access.NONE
        granted(Manifest.permission.READ_MEDIA_IMAGES) && granted(Manifest.permission.READ_MEDIA_VIDEO) -> Access.FULL
        granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO) -> Access.PARTIAL
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.PARTIAL
        else -> Access.NONE
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun openAppSettings() =
        open(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(SystemSettings.ACTION_SETTINGS))
        }
    }

    private companion object {
        val mediaPermissions: Array<String> = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT == 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
