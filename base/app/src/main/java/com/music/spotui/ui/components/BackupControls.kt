/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.data.SonetBackup
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.pages.ImmersiveGroupRow
import com.music.spotui.ui.immersive.pages.ImmersiveSwitchRow
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.screens.OptionRow
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.system.exitProcess

/**
 * Settings' backup rows, in both looks: export one file, import one back, or pick the
 * file Sonet refreshes by itself once a day (see [SonetBackup]). Importing asks first,
 * then offers the restart that makes every screen read the restored values cleanly.
 */
@Composable
fun BackupRows() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val immersive = isImmersive()
    var busy by remember { mutableStateOf(false) }
    var autoOn by remember { mutableStateOf(SonetBackup.autoUri(ctx) != null) }
    var autoLast by remember { mutableLongStateOf(SonetBackup.autoLastAt(ctx)) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var imported by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()

    fun fail(e: Throwable) {
        busy = false
        toast(ctx.getString(R.string.backup_failed, e.message ?: e.javaClass.simpleName))
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri, "wt")?.use { SonetBackup.export(ctx, it) }
                        ?: error("no stream")
                }
            }.onSuccess {
                busy = false
                toast(ctx.getString(R.string.backup_export_done))
            }.onFailure { fail(it) }
        }
    }

    val autoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        SonetBackup.setAuto(ctx, uri)
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { SonetBackup.writeAuto(ctx) }
            busy = false
            autoOn = true
            autoLast = SonetBackup.autoLastAt(ctx)
            if (ok) toast(ctx.getString(R.string.backup_export_done))
            else toast(ctx.getString(R.string.backup_failed, uri.lastPathSegment ?: ""))
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingImport = uri }

    val autoDetail = if (autoOn) {
        val whenText = if (autoLast > 0) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(autoLast))
        } else "—"
        stringResource(R.string.backup_auto_detail_on, whenText)
    } else {
        stringResource(R.string.backup_auto_detail_off)
    }

    Column {
        if (immersive) {
            ImmersiveGroupRow(
                stringResource(R.string.backup_export),
                detail = stringResource(R.string.backup_export_detail),
                enabled = !busy,
                onClick = { exportLauncher.launch(SonetBackup.suggestedFileName()) },
            )
            ImmersiveGroupRow(
                stringResource(R.string.backup_import),
                detail = stringResource(R.string.backup_import_detail),
                enabled = !busy,
                onClick = { importLauncher.launch(arrayOf("*/*")) },
            )
            ImmersiveSwitchRow(
                stringResource(R.string.backup_auto),
                checked = autoOn,
                detail = autoDetail,
                enabled = !busy,
                onChecked = { on ->
                    if (on) autoLauncher.launch(SonetBackup.suggestedFileName())
                    else {
                        SonetBackup.clearAuto(ctx)
                        autoOn = false
                        autoLast = 0L
                    }
                },
            )
        } else {
            BackupClassicRow(
                stringResource(R.string.backup_export),
                stringResource(R.string.backup_export_detail),
                enabled = !busy,
            ) { exportLauncher.launch(SonetBackup.suggestedFileName()) }
            BackupClassicRow(
                stringResource(R.string.backup_import),
                stringResource(R.string.backup_import_detail),
                enabled = !busy,
            ) { importLauncher.launch(arrayOf("*/*")) }
            OptionRow(
                label = stringResource(R.string.backup_auto),
                detail = autoDetail,
                checked = autoOn,
                enabled = !busy,
                onChecked = { on ->
                    if (on) autoLauncher.launch(SonetBackup.suggestedFileName())
                    else {
                        SonetBackup.clearAuto(ctx)
                        autoOn = false
                        autoLast = 0L
                    }
                },
            )
        }
        if (busy) {
            Text(
                stringResource(R.string.backup_working),
                color = if (immersive) Immersive.TextSecondary else AppMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = if (immersive) 16.dp else 20.dp, vertical = 6.dp),
            )
        }
    }

    pendingImport?.let { uri ->
        LookAlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = if (immersive) Color.Transparent else tone(0xFF282828),
            title = {
                Text(
                    stringResource(R.string.backup_import_confirm_title),
                    color = if (immersive) Immersive.Text else AppText,
                )
            },
            text = {
                Text(
                    stringResource(R.string.backup_import_confirm_body),
                    color = if (immersive) Immersive.TextSecondary else AppMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    busy = true
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                ctx.contentResolver.openInputStream(uri)?.use { SonetBackup.import(ctx, it) }
                                    ?: error("no stream")
                            }
                        }.onSuccess {
                            busy = false
                            imported = true
                        }.onFailure { fail(it) }
                    }
                }) {
                    Text(
                        stringResource(R.string.backup_import),
                        color = if (immersive) Immersive.Accent else AppAccent,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(
                        stringResource(R.string.add_to_playlist_button_cancel),
                        color = if (immersive) Immersive.Text else AppText,
                    )
                }
            },
        )
    }

    if (imported) {
        LookAlertDialog(
            onDismissRequest = { imported = false },
            containerColor = if (immersive) Color.Transparent else tone(0xFF282828),
            title = {
                Text(
                    stringResource(R.string.backup_import_done),
                    color = if (immersive) Immersive.Text else AppText,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    if (intent != null) ctx.startActivity(intent)
                    exitProcess(0)
                }) {
                    Text(
                        stringResource(R.string.backup_restart_now),
                        color = if (immersive) Immersive.Accent else AppAccent,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { imported = false }) {
                    Text(
                        stringResource(R.string.add_to_playlist_button_cancel),
                        color = if (immersive) Immersive.Text else AppText,
                    )
                }
            },
        )
    }
}

@Composable
private fun BackupClassicRow(title: String, detail: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(title, color = if (enabled) AppText else AppMuted, fontSize = 16.sp)
        Text(detail, color = AppMuted, fontSize = 12.sp)
    }
}
