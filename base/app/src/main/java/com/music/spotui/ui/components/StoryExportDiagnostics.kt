/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.media.MediaCodec
import android.util.Log
import kotlinx.coroutines.CancellationException

internal const val EXPORT_TAG = "StoryVideo"

internal fun logStoryFailure(stage: String, error: Throwable) {
    if (error is CancellationException && error !is kotlinx.coroutines.TimeoutCancellationException) return
    val detail = generateSequence(error) { it.cause }.take(4).joinToString(" <- ") {
        val diagnostic = if (it is MediaCodec.CodecException)
            " code=${it.errorCode} diagnostic=${it.diagnosticInfo}" else ""
        "${it.javaClass.simpleName}$diagnostic ${StoryExportLog.message(it)}"
    }
    val message = "export stage=$stage $detail"
    Log.w(EXPORT_TAG, message)
    runCatching { app.myspoti.host.android.Logbook.log("$EXPORT_TAG $message") }
}

internal inline fun <T> exportStage(stage: String, block: () -> T): T =
    try { block() } catch (e: Exception) {
        logStoryFailure(stage, e)
        throw e
    }
