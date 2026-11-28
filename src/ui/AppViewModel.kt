package com.dingoiptv.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dingoiptv.tv.CatalogSyncWorker
import com.dingoiptv.tv.AppContainer
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.Progress
import com.dingoiptv.tv.data.SavedItem
import com.dingoiptv.tv.data.Shelf
import com.dingoiptv.tv.data.ProviderAccount
import com.dingoiptv.tv.data.db.ProfileEntity
import com.dingoiptv.tv.data.ProviderException
import com.dingoiptv.tv.data.XtreamClient
import com.dingoiptv.tv.data.catalog.SectionProgress
import java.util.TreeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Dónde está la persona. El flujo es Conectar Proveedor → Perfil → Catálogo. */
sealed interface Screen {
    data object Starting : Screen
    data object Connect : Screen
    data object CreateProfile : Screen
    data object Catalog : Screen
    data object Profiles : Screen
    data class Detail(val content: Content) : Screen
    data class Player(val content: Content, val startMs: Long) : Screen
}

sealed interface ConnectState {
    data object Idle : ConnectState
    data object Testing : ConnectState
    data class Failed(val message: String) : ConnectState
}

sealed interface EpisodesState {
    data object Loading : EpisodesState
    data class Ready(val seasons: TreeMap<Int, List<Content>>) : EpisodesState
    data class Failed(val message: String) : EpisodesState
}

class AppViewModel(private val container: AppContainer, private val appContext: android.content.Context) : ViewModel() {
    private val repository = container.repository
    private val catalog = container.catalog

    private val _screen = MutableStateFlow<Screen>(Screen.Starting)
    val screen: StateFlow<Screen> = _screen

    private val _connect = MutableStateFlow<ConnectState>(ConnectState.Idle)
    val connect: StateFlow<ConnectState> = _connect

    private val _episodes = MutableStateFlow<EpisodesState>(EpisodesState.Loading)
    val episodes: StateFlow<EpisodesState> = _episodes

    private val _progress = MutableStateFlow<Progress?>(null)
    /** Dónde se quedó la persona en el contenido abierto, si se quedó. */
    val progress: StateFlow<Progress?> = _progress

    private val _available = MutableStateFlow(true)
    /** Falso si el contenido abierto ya no está en el Catálogo del Proveedor. */
    val available: StateFlow<Boolean> = _available

    /** Últimos vistos; null mientras se lee por primera vez (así la pantalla sabe cuándo decidir con qué abrir). */
    val recent: StateFlow<List<Progress>?> =
        repository.recent().map<List<Progress>, List<Progress>?> { it }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val favorites: StateFlow<List<SavedItem>> =
        repository.saved(Shelf.FAVORITES).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val planned: StateFlow<List<SavedItem>> =
        repository.saved(Shelf.PLANNED).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val profiles: StateFlow<List<ProfileEntity>> =
        repository.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val activeProfile: StateFlow<String?> = repository.activeProfile

    /** Pestaña del Catálogo (0 = Inicio, 1..3 = secciones; -1 = sin decidir) y categoría elegida: se conservan al volver de un detalle. */
    var catalogTab by androidx.compose.runtime.mutableIntStateOf(-1)
    var catalogCategory by androidx.compose.runtime.mutableStateOf<String?>(null)

    private var account: ProviderAccount? = null
    private var currentDetail: Content? = null

    /** Avance real de la descarga de cada sección del Catálogo. */
    val sections: StateFlow<Map<ContentKind, SectionProgress>> =
        catalog.progress().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        viewModelScope.launch {
            account = repository.provider()
            val profile = repository.existingProfile()
            _screen.value = when {
                account == null -> Screen.Connect
                profile == null -> Screen.CreateProfile
                // Cada persona su espacio: con más de un Perfil se pregunta quién va a ver.
                repository.profiles.first().size > 1 -> Screen.Profiles
                else -> Screen.Catalog
            }
            // Siempre se pide: si el Catálogo está al día no hace nada; si quedó a medias, continúa.
            if (account != null) CatalogSyncWorker.enqueue(appContext)
        }
    }

    // ---- Conectar Proveedor ----

    fun connect(server: String, user: String, password: String) {
        val candidate = try {
            ProviderAccount.of(server.trim(), user.trim(), password)
        } catch (e: IllegalArgumentException) {
            _connect.value = ConnectState.Failed("Introduce una URL HTTPS válida, usuario y contraseña.")
            return
        }
        _connect.value = ConnectState.Testing
        viewModelScope.launch {
            try {
                XtreamClient(candidate).verify()
                repository.saveProvider(candidate)
                account = candidate
                // La descarga empieza ya y sigue mientras se crea el Perfil.
                CatalogSyncWorker.enqueue(appContext, force = true)
                _connect.value = ConnectState.Idle
                _screen.value = if (repository.existingProfile() == null) Screen.CreateProfile else Screen.Catalog
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException) {
                _connect.value = ConnectState.Failed(e.message ?: XtreamClient.GENERIC_FAILURE)
            } catch (e: Exception) {
                _connect.value = ConnectState.Failed(XtreamClient.GENERIC_FAILURE)
            }
        }
    }

    // ---- Perfil ----

    fun createProfile(name: String) {
        viewModelScope.launch {
            repository.addProfile(name.ifBlank { com.dingoiptv.tv.data.DingoRepository.DEFAULT_PROFILE_NAME })
            _screen.value = Screen.Catalog
        }
    }

    fun openProfiles() { _screen.value = Screen.Profiles }

    /** Cambia de Perfil: favoritos y últimos vistos pasan a ser los de esa persona. */
    fun chooseProfile(id: String) {
        repository.select(id)
        catalogTab = -1
        catalogCategory = null
        _screen.value = Screen.Catalog
    }

    /** Crea un Perfil adicional y entra con él. */
    fun addProfile(name: String) {
        viewModelScope.launch {
            val id = repository.addProfile(name.ifBlank { com.dingoiptv.tv.data.DingoRepository.DEFAULT_PROFILE_NAME })
            chooseProfile(id)
        }
    }

    fun removeProfile(id: String) {
        viewModelScope.launch { repository.removeProfile(id) }
    }

    // ---- Catálogo ----

    fun items(kind: ContentKind, categoryId: String?) = catalog.items(kind, categoryId)
    fun categories(kind: ContentKind) = catalog.categories(kind)

    /** Reanuda lo pendiente (p. ej. tras un error de una sección). */
    fun retry() = CatalogSyncWorker.enqueue(appContext)

    fun refresh() = CatalogSyncWorker.enqueue(appContext, force = true)

    fun open(content: Content) {
        currentDetail = content
        _progress.value = null
        _available.value = true
        viewModelScope.launch { _available.value = catalog.isAvailable(content) }
        _episodes.value = EpisodesState.Loading
        _screen.value = Screen.Detail(content)
        viewModelScope.launch { _progress.value = repository.progressOf(content) }
        if (content.kind == ContentKind.SERIES) loadEpisodes(content)
    }

    fun loadEpisodes(series: Content) {
        val client = account?.let { XtreamClient(it) } ?: return
        _episodes.value = EpisodesState.Loading
        viewModelScope.launch {
            _episodes.value = try {
                EpisodesState.Ready(client.episodes(series))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException) {
                EpisodesState.Failed(e.message ?: XtreamClient.GENERIC_FAILURE)
            } catch (e: Exception) {
                EpisodesState.Failed(XtreamClient.GENERIC_FAILURE)
            }
        }
    }

    // ---- Favoritos y Para ver ----

    fun toggleFavorite(content: Content) {
        viewModelScope.launch { repository.toggleSaved(Shelf.FAVORITES, content) }
    }

    /** Agrega a Para ver, con [scheduledAt] si es un Recordatorio (0 = sin hora). Si ya estaba, lo actualiza. */
    fun plan(content: Content, scheduledAt: Long = 0) {
        viewModelScope.launch { repository.save(Shelf.PLANNED, content, scheduledAt) }
    }

    fun unplan(content: Content) {
        viewModelScope.launch { repository.unsave(Shelf.PLANNED, content) }
    }

    /** Abre un guardado de Favoritos o Para ver. */
    fun openSaved(item: SavedItem) = open(item.content)

    /**
     * Abre un elemento de Últimos vistos. Un Episodio sin terminar se reanuda directo; si ya está Visto
     * se sigue con el siguiente, y si no hay siguiente se abre la Serie.
     */
    fun openRecent(entry: Progress) {
        val content = entry.content
        if (content.kind != ContentKind.EPISODE) {
            open(content)
            return
        }
        val series = Content(ContentKind.SERIES, content.seriesId, content.seriesTitle, cover = content.cover)
        if (!entry.available) {
            open(series)
            return
        }
        currentDetail = null
        if (!entry.finished) {
            play(content)
            return
        }
        val client = account?.let { XtreamClient(it) }
        if (client == null) {
            open(series)
            return
        }
        viewModelScope.launch {
            val next = try {
                val all = client.episodes(series).values.flatten()
                all.getOrNull(all.indexOfFirst { it.id == content.id } + 1).takeIf { all.any { e -> e.id == content.id } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (next != null) play(next) else open(series)
        }
    }

    // ---- Reproducción ----

    fun play(content: Content, fromStart: Boolean = false) {
        viewModelScope.launch {
            val saved = if (fromStart) null else repository.progressOf(content)
            val start = if (saved != null && !saved.finished) saved.positionMs else 0L
            _screen.value = Screen.Player(content, start)
        }
    }

    fun client(): XtreamClient? = account?.let { XtreamClient(it) }

    fun saveProgress(content: Content, positionMs: Long, finished: Boolean) {
        viewModelScope.launch { repository.saveProgress(content, positionMs, finished) }
    }

    fun back() {
        when (val current = _screen.value) {
            is Screen.Player -> currentDetail?.let { open(it) } ?: run { _screen.value = Screen.Catalog }
            is Screen.Detail -> {
                currentDetail = null
                _screen.value = Screen.Catalog
            }
            Screen.Profiles -> _screen.value = Screen.Catalog
            else -> Unit
        }
    }
}
