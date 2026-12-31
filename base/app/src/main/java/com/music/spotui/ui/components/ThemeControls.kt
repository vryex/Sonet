package com.music.spotui.ui.components

/*
 * La página de Temas que comparten los dos looks: tema por defecto, pack de
 * fábrica e instalados con sus esquemas y puntitos de colores, importar un
 * theme.json desde archivo o link, y borrar temas instalados. Cada look la
 * pinta con sus colores (ver ThemePref y docs/THEMES.md).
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
import com.music.spotui.data.preferences.ThemeColors
import com.music.spotui.data.preferences.ThemePref
import com.music.spotui.data.preferences.ThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Puntitos de vista previa: fondo, tarjetas y acento de un esquema. */
@Composable
fun ThemeDots(colors: ThemeColors, modifier: Modifier = Modifier) {
    Row(modifier) {
        listOfNotNull(colors.background, colors.surface, colors.accent).forEach { c ->
            Box(
                Modifier.size(14.dp).clip(CircleShape).background(Color(c))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            )
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun ThemeRow(
    title: String,
    detail: String?,
    dots: ThemeColors?,
    selected: Boolean,
    text: Color,
    muted: Color,
    accent: Color,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (detail != null) Text(detail, color = muted, fontSize = 12.sp)
        }
        if (dots != null) ThemeDots(dots)
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Default.Check, null, tint = accent)
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, stringResource(R.string.themes_delete), tint = muted)
            }
        }
    }
}

/**
 * La lista completa de temas con importar/borrar. [text], [muted] y [accent]
 * son los colores del look que la muestra.
 */
@Composable
fun ThemesList(text: Color, muted: Color, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askLink by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ThemePref.installFile(ctx, uri) }
            .onSuccess { spec ->
                ThemePref.select(ctx, spec.id, spec.schemes.keys.first())
                toast(ctx.getString(R.string.themes_installed, spec.name))
            }
            .onFailure { toast(it.message ?: "No se pudo instalar el tema.") }
    }

    Column {
        Text(
            stringResource(R.string.themes_detail), color = muted, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        // Volver al aspecto de siempre en un toque.
        ThemeRow(
            title = stringResource(R.string.themes_default),
            detail = stringResource(R.string.themes_default_detail),
            dots = ThemeColors(accent = 0xFFF8027D.toInt(), background = 0xFF000000.toInt(), surface = 0xFF1C1016.toInt()),
            selected = ThemePref.selectedId == null,
            text = text, muted = muted, accent = accent,
            onClick = { ThemePref.select(ctx, null, null) },
        )
        ThemePref.all.forEach { spec ->
            val schemeNames = spec.schemes.keys.toList()
            val chosenScheme = if (ThemePref.selectedId == spec.id) ThemePref.selectedScheme else null
            val detail = buildString {
                spec.author?.let { append(ctx.getString(R.string.themes_by, it)) }
                if (schemeNames.size > 1) {
                    if (isNotEmpty()) append(" · ")
                    append(ctx.getString(R.string.themes_schemes, schemeNames.size))
                }
            }.ifEmpty { null }
            ThemeRow(
                title = spec.name,
                detail = detail,
                dots = spec.schemes[chosenScheme] ?: spec.schemes.values.first(),
                selected = ThemePref.selectedId == spec.id,
                text = text, muted = muted, accent = accent,
                onClick = { ThemePref.select(ctx, spec.id, chosenScheme ?: schemeNames.first()) },
                onDelete = if (spec.builtin) null else ({ ThemePref.delete(ctx, spec.id) }),
            )
            // Esquemas del tema elegido, cada uno con sus puntitos.
            if (ThemePref.selectedId == spec.id && schemeNames.size > 1) {
                schemeNames.forEach { scheme ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { ThemePref.select(ctx, spec.id, scheme) }
                            .padding(start = 40.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(scheme, color = text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        ThemeDots(spec.schemes.getValue(scheme))
                        if (chosenScheme == scheme || (chosenScheme == null && scheme == schemeNames.first())) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Check, null, tint = accent)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 20.dp)) {
            TextButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Text(stringResource(R.string.themes_import_file), color = accent)
            }
            TextButton(onClick = { askLink = true }) {
                Text(stringResource(R.string.themes_import_link), color = accent)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (askLink) {
        AlertDialog(
            onDismissRequest = { if (!busy) askLink = false },
            title = { Text(stringResource(R.string.themes_import_link)) },
            text = {
                OutlinedTextField(
                    value = link, onValueChange = { link = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.themes_link_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && link.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { ThemePref.installLink(ctx, link) }
                            }
                            busy = false
                            result.onSuccess { spec ->
                                ThemePref.select(ctx, spec.id, spec.schemes.keys.first())
                                toast(ctx.getString(R.string.themes_installed, spec.name))
                                askLink = false
                                link = ""
                            }.onFailure { toast(it.message ?: "No se pudo bajar el tema.") }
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
