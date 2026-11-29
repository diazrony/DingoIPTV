package com.dingoiptv.tv.ui

import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.data.BackAction
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.ProviderException
import com.dingoiptv.tv.data.SeekPlanner
import com.dingoiptv.tv.data.XtreamClient
import com.dingoiptv.tv.data.backAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val HIDE_CONTROLS_MS = 4_000L

/**
 * Reproductor de un solo video, con el comportamiento de las apps de streaming grandes:
 * ← y → saltan 10 s (mantener acelera), OK pausa, y «Atrás» primero oculta los controles y solo
 * sale del video si ya estaban ocultos. Dice con claridad cuando la señal tarda o falla.
 */
@Composable
fun PlayerScreen(vm: AppViewModel, content: Content, startMs: Long) {
    val context = LocalContext.current
    val player = remember {
        // Películas y episodios suelen redirigir de HTTPS a un servidor de video en HTTP: sin esto ExoPlayer lo rechaza.
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(20_000)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(http))
            .build()
    }
    var attempt by remember { mutableIntStateOf(0) }
    // El video se ve acostado; al salir, la app vuelve a girar libremente.
    DisposableEffect(Unit) {
        val activity = context as? android.app.Activity
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    var status by remember { mutableStateOf<String?>("Conectando con el proveedor…") }
    var failure by remember { mutableStateOf<String?>(null) }
    val live = content.kind == ContentKind.LIVE

    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) } // cada pulsación reinicia el temporizador de ocultar
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    val planner = remember { SeekPlanner() }
    var pending by remember { mutableLongStateOf(0L) } // espejo observable del salto acumulado
    val rootFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }

    fun reveal() {
        controlsVisible = true
        interaction++
    }

    fun hideControls() {
        planner.cancel()
        pending = 0L
        controlsVisible = false
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
        reveal()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> status = if (player.currentPosition > 0 || live) "La señal va lenta. Cargando…" else "Cargando video…"
                    Player.STATE_READY -> { status = null; failure = null }
                    Player.STATE_ENDED -> if (!live) vm.saveProgress(content, 0, finished = true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                status = null
                failure = playbackMessage(error)
            }
        }
        player.addListener(listener)
        onDispose {
            if (!live && player.currentPosition > 0 && player.playbackState != Player.STATE_ENDED) {
                vm.saveProgress(content, player.currentPosition, finished = false)
            }
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(content.key, attempt) {
        failure = null
        status = "Conectando con el proveedor…"
        val client = vm.client()
        if (client == null) {
            failure = XtreamClient.GENERIC_FAILURE
            status = null
            return@LaunchedEffect
        }
        try {
            val url = if (live) client.resolveLive(content, "m3u8") else client.account.streamUrl(content)
            player.setMediaItem(MediaItem.fromUri(url))
            if (startMs > 0) player.seekTo(startMs)
            player.prepare()
            player.playWhenReady = true
            if (live) vm.saveProgress(content, 0, finished = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderException) {
            failure = e.message
            status = null
        } catch (e: Exception) {
            failure = XtreamClient.GENERIC_FAILURE
            status = null
        }
    }

    // Guarda el punto donde va cada pocos segundos, por si la TV se apaga.
    LaunchedEffect(content.key) {
        while (!live) {
            delay(5000)
            if (player.isPlaying) vm.saveProgress(content, player.currentPosition, finished = false)
        }
    }

    // Posición y duración para la barra.
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            delay(400)
        }
    }

    // Los controles se ocultan solos a los 4 s, salvo si el video está en pausa o hay un salto en curso.
    LaunchedEffect(controlsVisible, interaction, playing, pending, failure) {
        if (controlsVisible && playing && pending == 0L && failure == null) {
            delay(HIDE_CONTROLS_MS)
            controlsVisible = false
        }
    }

    // Los saltos se suman y se aplican juntos cuando la persona deja de pulsar.
    LaunchedEffect(pending) {
        if (pending != 0L) {
            delay(SeekPlanner.COMMIT_DELAY_MS)
            planner.commit(player.currentPosition, duration)?.let {
                player.seekTo(it)
                position = it
            }
            pending = 0L
        }
    }

    LaunchedEffect(Unit) { rootFocus.requestFocus() }

    // La TV no debe dormirse ni poner el protector de pantalla mientras hay video en marcha o cargando.
    val hostView = androidx.compose.ui.platform.LocalView.current
    val keepAwake = failure == null && (playing || status != null)
    DisposableEffect(keepAwake) {
        hostView.keepScreenOn = keepAwake
        onDispose { hostView.keepScreenOn = false }
    }
    LaunchedEffect(failure) { if (failure != null) runCatching { retryFocus.requestFocus() } }

    // «Atrás»: primero oculta los controles (y cancela un salto a medias); ya ocultos, sale del video.
    BackHandler(enabled = failure == null && backAction(controlsVisible, pending != 0L) == BackAction.HIDE_CONTROLS) {
        hideControls()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (failure != null) return@onPreviewKeyEvent false
                val key = event.key
                val direction = when (key) {
                    Key.DirectionLeft, Key.MediaRewind, Key.MediaSkipBackward -> -1
                    Key.DirectionRight, Key.MediaFastForward, Key.MediaSkipForward -> 1
                    else -> 0
                }
                val isDown = event.type == KeyEventType.KeyDown
                when {
                    direction != 0 -> {
                        if (isDown) {
                            reveal()
                            if (!live && planner.press(direction, event.nativeKeyEvent.repeatCount > 0, SystemClock.uptimeMillis())) {
                                pending = planner.pendingMs
                            }
                        }
                        true
                    }
                    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter || key == Key.MediaPlayPause -> {
                        if (isDown && event.nativeKeyEvent.repeatCount == 0) {
                            if (pending != 0L) {
                                // Con un salto a medias, OK lo aplica al instante (como en las apps grandes).
                                planner.commit(player.currentPosition, duration)?.let { player.seekTo(it); position = it }
                                pending = 0L
                                reveal()
                            } else {
                                togglePlay()
                            }
                        }
                        true
                    }
                    key == Key.MediaPlay -> { if (isDown) { player.play(); reveal() }; true }
                    key == Key.MediaPause -> { if (isDown) { player.pause(); reveal() }; true }
                    key == Key.MediaStop -> { if (isDown) vm.back(); true }
                    // ↑ con los controles a la vista los quita (igual que Atrás); oculta, muestra la barra de avance.
                    key == Key.DirectionUp -> { if (isDown) { if (controlsVisible) hideControls() else reveal() }; true }
                    key == Key.DirectionDown -> { if (isDown && !controlsVisible) reveal(); true }
                    else -> false
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    useController = false // los controles son los de Dingo, no los de Media3
                    isFocusable = false
                    this.player = player
                }
            },
        )
        // Con el dedo: tocar el video muestra u oculta los controles.
        Box(
            Modifier.fillMaxSize().androidxClickable { if (controlsVisible) controlsVisible = false else reveal() },
        )
        status?.let {
            Text(
                it, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.TopStart).padding(if (isCompact()) 16.dp else 40.dp).background(Color(0xCC1E120A)).padding(16.dp),
            )
        }
        AnimatedVisibility(
            visible = controlsVisible && failure == null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PlayerControls(
                title = content.title, live = live,
                position = position, duration = duration, pending = pending,
                onSeekTo = { fraction ->
                    if (duration > 0) {
                        val to = (fraction * duration).toLong()
                        player.seekTo(to)
                        position = to
                        reveal()
                    }
                },
            )
        }
        // En pausa se ve un Play grande; con el dedo se toca para reanudar.
        if (!playing && failure == null && status == null) {
            Box(
                Modifier.align(Alignment.Center).size(96.dp).clip(CircleShape).background(Color(0xAA1E120A))
                    .androidxClickable { togglePlay() },
                contentAlignment = Alignment.Center,
            ) { Glyph(Glyph.Play, size = 56.dp, tint = Desierto.Arena) }
        }
        failure?.let { message ->
            Column(
                Modifier.align(Alignment.Center).background(Color(0xE61E120A)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(message, color = Desierto.Error, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { attempt++ }, colors = primaryButtonColors(), modifier = Modifier.focusRequester(retryFocus)) { Text("Reintentar") }
                    Button(onClick = vm::back, colors = quietButtonColors()) { Text("Volver") }
                }
            }
        }
    }
}

/**
 * Controles al estilo de las apps de streaming: solo el título y la barra de avance con su marcador.
 * No hay botones: ← y → mueven el marcador, OK pausa (o aplica el salto) y ↑/Atrás ocultan todo.
 */
@Composable
private fun PlayerControls(
    title: String,
    live: Boolean,
    position: Long,
    duration: Long,
    pending: Long,
    onSeekTo: (Float) -> Unit,
) {
    val seeking = pending != 0L
    val shown = if (seeking) SeekPlanner.target(position, pending, duration) else position
    val fraction = if (duration > 0) shown.toFloat() / duration else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD1E120A))))
            .padding(horizontal = if (isCompact()) 20.dp else 56.dp, vertical = if (isCompact()) 16.dp else 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        if (live) {
            Text("EN VIVO", color = Desierto.Ocre, style = MaterialTheme.typography.labelLarge)
        } else {
            ScrubBar(fraction, active = seeking, onSeekTo = onSeekTo)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    clock(shown), style = MaterialTheme.typography.bodyLarge,
                    color = if (seeking) Desierto.Ocre else Desierto.Arena,
                )
                if (seeking) {
                    Text(
                        "  " + (if (pending > 0) "+" else "−") + kotlin.math.abs(pending) / 1000 + " s",
                        color = Desierto.Ocre, style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (duration > 0) {
                    Text(clock(duration), style = MaterialTheme.typography.bodyLarge, color = Desierto.ArenaApagada)
                }
            }
        }
    }
}

/** Barra de avance con marcador; crece mientras se salta. Con el dedo se toca o se arrastra. */
@Composable
private fun ScrubBar(fraction: Float, active: Boolean, onSeekTo: (Float) -> Unit) {
    val thumb = if (active) 30.dp else 22.dp
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(36.dp)
            .pointerInput(Unit) { detectTapGestures { o -> onSeekTo((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeekTo((change.position.x / size.width).coerceIn(0f, 1f)) } },
        contentAlignment = Alignment.CenterStart,
    ) {
        ProgressBar(fraction, height = if (active) 12.dp else 8.dp)
        Box(
            Modifier.offset(x = (maxWidth - thumb) * fraction.coerceIn(0f, 1f)).size(thumb)
                .clip(CircleShape).background(Desierto.Arena),
        )
    }
}

/** Toque sobre el video sin volverlo enfocable: el control remoto no debe pasar por aquí. */
private fun Modifier.androidxClickable(onClick: () -> Unit): Modifier =
    this.pointerInput(Unit) { detectTapGestures { onClick() } }

/** Explica en lenguaje claro qué pasó con la señal, sin códigos internos. */
private fun playbackMessage(error: PlaybackException): String {
    val http = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    return when {
        http != null -> "El servidor de video del proveedor respondió con HTTP ${http.responseCode}. Puedes reintentar o volver."
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "No se pudo conectar con el servidor de video. Revisa tu conexión o consulta al proveedor."
        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "Este video llegó dañado o en un formato que la TV no puede reproducir."
        else -> "La señal del proveedor falló (${error.errorCodeName}). Puedes reintentar o volver."
    }
}
