package com.music.spotui.ui.components

/*
 * Fondo de Sonet (Ajustes > Fondo): foto o video silencioso en loop detrás
 * de las pantallas, en los dos looks. La página se vuelve translúcida con
 * fondo puesto (AppBackground / Immersive.Page), así se ve a través del
 * liquid glass. El video se pausa cuando la app no está visible.
 */

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.music.spotui.data.preferences.WallpaperPref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El fondo puesto, detrás de todo, con su oscurecimiento. Sin fondo no pinta nada. */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun WallpaperBackground() {
    val uri = WallpaperPref.uri ?: return
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (WallpaperPref.video) {
            WallpaperVideo(uri)
        } else {
            GlideImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = WallpaperPref.dim)))
    }
}

/** Video de fondo: silencioso, en loop, pausado si la app no se ve. */
@Composable
private fun WallpaperVideo(uri: String) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val player = remember(uri) {
        androidx.media3.exoplayer.ExoPlayer.Builder(ctx.applicationContext).build().apply {
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
            volume = 0f
            setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(owner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> player.pause()
                Lifecycle.Event.ON_RESUME -> player.play()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    AndroidView(
        factory = { c ->
            androidx.media3.ui.PlayerView(c).apply {
                this.player = player
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * Los controles de Fondo que comparten los dos looks: elegir foto/video del
 * teléfono o por link, oscurecimiento y quitar. Cada look los pinta con sus
 * colores.
 */
@Composable
fun WallpaperControls(text: Color, muted: Color, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askLink by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { WallpaperPref.setFile(ctx, uri) } }
                .onFailure { toast(it.message ?: ctx.getString(R.string.wallpaper_error)) }
        }
    }

    @Composable
    fun Row_(title: String, detail: String?, onClick: () -> Unit) {
        Column(
            Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(title, color = text, fontSize = 16.sp)
            if (detail != null) Text(detail, color = muted, fontSize = 12.sp)
        }
    }

    Row_(
        stringResource(R.string.wallpaper_pick),
        if (WallpaperPref.active) stringResource(
            if (WallpaperPref.video) R.string.wallpaper_current_video else R.string.wallpaper_current_photo,
        ) else stringResource(R.string.wallpaper_none),
    ) { picker.launch(arrayOf("image/*", "video/*")) }
    Row_(stringResource(R.string.wallpaper_link), stringResource(R.string.wallpaper_link_detail)) {
        askLink = true
    }
    if (WallpaperPref.active) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.wallpaper_dim), color = text, fontSize = 16.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = WallpaperPref.dim,
                    onValueChange = { WallpaperPref.setDim(ctx, it) },
                    valueRange = 0f..0.9f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    modifier = Modifier.weight(1f),
                )
                Text("${(WallpaperPref.dim * 100).toInt()}%", color = muted, fontSize = 12.sp)
            }
        }
        Row_(stringResource(R.string.wallpaper_remove), null) { WallpaperPref.clear(ctx) }
    }

    if (askLink) {
        AlertDialog(
            onDismissRequest = { askLink = false },
            title = { Text(stringResource(R.string.wallpaper_link)) },
            text = {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    placeholder = { Text("https://…/fondo.mp4") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askLink = false
                    runCatching { WallpaperPref.setLink(ctx, link) }
                        .onFailure { toast(it.message ?: ctx.getString(R.string.wallpaper_error)) }
                    link = ""
                }) { Text(stringResource(R.string.wallpaper_apply)) }
            },
            dismissButton = {
                TextButton(onClick = { askLink = false }) {
                    Text(stringResource(R.string.wallpaper_cancel))
                }
            },
        )
    }
}
