package com.dingoiptv.tv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dingoiptv.tv.DingoApp

/** Entrada de la app en Android TV: Conectar Proveedor → Perfil → Catálogo. */
class TvActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as DingoApp
        setContent {
            DingoTheme {
                val vm: AppViewModel = viewModel(
                    factory = viewModelFactory { initializer { AppViewModel(app.container, app) } },
                )
                DingoRoot(vm)
            }
        }
    }
}

@Composable
private fun DingoRoot(vm: AppViewModel) {
    val screen by vm.screen.collectAsState()
    val sections by vm.sections.collectAsState()
    val connect by vm.connect.collectAsState()
    BackHandler(enabled = screen is Screen.Detail || screen is Screen.Player || screen is Screen.Profiles || screen is Screen.Search) { vm.back() }

    Box(Modifier.fillMaxSize().background(Desierto.Fondo)) {
        Crossfade(targetState = screen, animationSpec = tween(250), label = "pantalla") { current ->
            Box(Modifier.fillMaxSize().then(if (current is Screen.Player) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))) {
            when (current) {
                Screen.Starting -> Unit
                Screen.Connect -> ConnectScreen(connect, vm::connect)
                Screen.CreateProfile -> ProfileScreen(sections, vm::createProfile, vm::retry)
                Screen.Catalog -> CatalogScreen(vm)
                Screen.Profiles -> ProfilePickerScreen(vm)
                Screen.Search -> SearchScreen(vm)
                is Screen.Detail -> DetailScreen(vm, current.content)
                is Screen.Player -> PlayerScreen(vm, current.content, current.startMs)
            }
            }
        }
    }
}
