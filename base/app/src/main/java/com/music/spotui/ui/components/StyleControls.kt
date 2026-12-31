package com.music.spotui.ui.components

/*
 * La página de Estilos que comparten los dos looks: Sonet por defecto, pack
 * de fábrica e importados, cada uno con una mini vista previa de su forma
 * (esquinas, cristal, mini-reproductor), importar un look.json desde archivo
 * o link, y borrar estilos importados. Ver StylePref y docs/LOOKS.md.
 */

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.data.preferences.StyleParams
import com.music.spotui.data.preferences.StylePref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mini vista previa de un estilo: tarjeta, portada y mini-reproductor con su forma. */
@Composable
private fun StylePreview(params: StyleParams, accent: Color, muted: Color) {
    val card = RoundedCornerShape(params.corner.dp)
    val cover = RoundedCornerShape(params.coverCorner.dp)
    val player = if (params.pillPlayer) CircleShape else RoundedCornerShape(params.corner.dp)
    Column(
        Modifier.width(72.dp).clip(card)
            .background(Color.White.copy(alpha = 0.10f * params.surfaceAlpha + 0.04f))
            .border(1.dp, Color.White.copy(alpha = params.edgeAlpha), card)
            .padding((6 * params.spacing).dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp).clip(cover).background(accent))
            Spacer(Modifier.width(5.dp))
            Column {
                Box(Modifier.width(30.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                Spacer(Modifier.height(3.dp))
                Box(Modifier.width(20.dp).height(4.dp).clip(CircleShape).background(muted.copy(alpha = 0.7f)))
            }
        }
        Spacer(Modifier.height((5 * params.spacing).dp))
        Box(
            Modifier.fillMaxWidth().height(12.dp).clip(player)
                .background(Color.White.copy(alpha = 0.16f * params.glassAlpha + 0.03f))
                .border(1.dp, Color.White.copy(alpha = params.edgeAlpha), player),
        )
    }
}

@Composable
private fun StyleRow(
    title: String,
    detail: String?,
    params: StyleParams,
    selected: Boolean,
    text: Color,
    muted: Color,
    accent: Color,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StylePreview(params, accent, muted)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (detail != null) Text(detail, color = muted, fontSize = 12.sp)
        }
        if (selected) Icon(Icons.Default.Check, null, tint = accent)
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, stringResource(R.string.styles_delete), tint = muted)
            }
        }
    }
}

/**
 * La lista completa de estilos con importar/borrar. [text], [muted] y
 * [accent] son los colores del look que la muestra.
 */
@Composable
fun StylesList(text: Color, muted: Color, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askLink by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { StylePref.installFile(ctx, uri) }
            .onSuccess { spec ->
                StylePref.select(ctx, spec.id)
                toast(ctx.getString(R.string.styles_installed, spec.name))
            }
            .onFailure { toast(it.message ?: "No se pudo instalar el estilo.") }
    }

    Column {
        Text(
            stringResource(R.string.styles_detail), color = muted, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        // Volver al aspecto de siempre en un toque.
        StyleRow(
            title = stringResource(R.string.styles_default),
            detail = stringResource(R.string.styles_default_detail),
            params = StyleParams(),
            selected = StylePref.selectedId == null,
            text = text, muted = muted, accent = accent,
            onClick = { StylePref.select(ctx, null) },
        )
        StylePref.all.forEach { spec ->
            val detail = listOfNotNull(
                spec.detail,
                spec.author?.takeIf { !spec.builtin }?.let { ctx.getString(R.string.themes_by, it) },
            ).joinToString(" · ").ifEmpty { null }
            StyleRow(
                title = spec.name,
                detail = detail,
                params = spec.params,
                selected = StylePref.selectedId == spec.id,
                text = text, muted = muted, accent = accent,
                onClick = { StylePref.select(ctx, spec.id) },
                onDelete = if (spec.builtin) null else ({ StylePref.delete(ctx, spec.id) }),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 20.dp)) {
            TextButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Text(stringResource(R.string.styles_import_file), color = accent)
            }
            TextButton(onClick = { askLink = true }) {
                Text(stringResource(R.string.styles_import_link), color = accent)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (askLink) {
        AlertDialog(
            onDismissRequest = { if (!busy) askLink = false },
            title = { Text(stringResource(R.string.styles_import_link)) },
            text = {
                OutlinedTextField(
                    value = link, onValueChange = { link = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.styles_link_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && link.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { StylePref.installLink(ctx, link) }
                            }
                            busy = false
                            result.onSuccess { spec ->
                                StylePref.select(ctx, spec.id)
                                toast(ctx.getString(R.string.styles_installed, spec.name))
                                askLink = false
                                link = ""
                            }.onFailure { toast(it.message ?: "No se pudo bajar el estilo.") }
                        }
                    },
                ) { Text(stringResource(R.string.themes_import)) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { askLink = false }) {
                    Text(stringResource(R.string.themes_cancel))
                }
            },
        )
    }
}
