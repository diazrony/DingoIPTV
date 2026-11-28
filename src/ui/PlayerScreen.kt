package com.dingoiptv.tv.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.ProviderException
import com.dingoiptv.tv.data.XtreamClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Reproductor básico de un solo video. Dice con claridad cuando la señal tarda o falla. */
@Composable
fun PlayerScreen(vm: AppViewModel, content: Content, startMs: Long) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var attempt by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>("Conectando con el proveedor…") }
    var failure by remember { mutableStateOf<String?>(null) }
    val live = content.kind == ContentKind.LIVE

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> status = if (player.currentPosition > 0 || live) "La señal va lenta. Cargando…" else "Cargando video…"
                    Player.STATE_READY -> { status = null; failure = null }
                    Player.STATE_ENDED -> if (!live) vm.saveProgress(content, 0, finished = true)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                status = null
                failure = "La señal del proveedor falló (${error.errorCodeName}). Puedes reintentar o volver."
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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    this.player = player
                    isFocusable = true
                    requestFocus()
                }
            },
        )
        status?.let {
            Text(
                it, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.BottomStart).padding(40.dp).background(Color(0xCC1E120A)).padding(16.dp),
            )
        }
        failure?.let { message ->
            Column(
                Modifier.align(Alignment.Center).background(Color(0xE61E120A)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(message, color = Desierto.Error, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { attempt++ }, colors = primaryButtonColors()) { Text("Reintentar") }
                    Button(onClick = vm::back, colors = quietButtonColors()) { Text("Volver") }
                }
            }
        }
    }
}
