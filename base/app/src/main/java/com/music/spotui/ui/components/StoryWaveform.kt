/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Onda determinista por canción (visual, como el selector de IG). */
fun waveformBars(seed: String, count: Int = 72): List<Float> {
    var h = seed.hashCode().toLong()
    return List(count) {
        h = h * 6364136223846793005L + 1442695040888963407L
        val v = ((h ushr 33) % 1000).toFloat() / 1000f
        0.25f + 0.75f * kotlin.math.abs(kotlin.math.sin(it * 0.55f) * 0.6f + v * 0.4f)
    }
}

/**
 * Selector de fragmento estilo IG: ventana proporcional a la duración
 * completa (sin ancho mínimo artificial), arrastrable 1:1 por el cuerpo y
 * redimensionable continuo (3-60 s) por las asas de los bordes, que fijan el
 * extremo opuesto. El gesto se decide al empezar y se aplica el
 * desplazamiento horizontal completo desde ese punto; el scroll vertical de
 * la hoja sigue funcionando porque solo se consumen arrastres horizontales.
 */
@Composable
fun StoryWaveform(
    seed: String,
    totalMs: Long,
    window: StoryTimeline.Window,
    playheadMs: Long,
    onWindow: (StoryTimeline.Window) -> Unit,
    onSettled: () -> Unit = {},
) {
    val bars = remember(seed) { waveformBars(seed) }
    val currentWindow by rememberUpdatedState(window)
    val currentOnWindow by rememberUpdatedState(onWindow)
    val currentOnSettled by rememberUpdatedState(onSettled)
    BoxWithConstraints(Modifier.fillMaxWidth().height(72.dp)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(totalMs) {
                var base = currentWindow
                var grab = StoryTimeline.Grab.BODY
                var accumulatedPx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        base = currentWindow
                        accumulatedPx = 0f
                        grab = StoryTimeline.grabAt(
                            offset.x, size.width.toFloat(), totalMs, base, 48.dp.toPx())
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedPx += dragAmount
                        val deltaMs = (accumulatedPx / size.width * totalMs).toLong()
                        currentOnWindow(StoryTimeline.drag(totalMs, base, grab, deltaMs))
                    },
                    onDragEnd = { currentOnSettled() },
                    onDragCancel = { currentOnSettled() },
                )
            }
        ) {
            val w = size.width
            val h = size.height
            val bodyH = 56.dp.toPx()
            val top = (h - bodyH) / 2f
            val (startFrac, endFrac) = StoryTimeline.fractions(totalMs, window)
            val startX = w * startFrac
            val endX = w * endFrac
            // Ventana elegida.
            drawRoundRect(
                color = storyAccentColor().copy(alpha = 0.18f),
                topLeft = Offset(startX, top),
                size = Size((endX - startX).coerceAtLeast(2f), bodyH),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
            // Onda completa: viva dentro de la ventana, atenuada fuera.
            val barW = 3.dp.toPx()
            bars.forEachIndexed { i, v ->
                val frac = if (bars.size <= 1) 0f else i.toFloat() / (bars.size - 1)
                val x = frac * (w - barW)
                val barH = (bodyH - 12.dp.toPx()) * v
                val inside = frac in startFrac..endFrac
                drawRoundRect(
                    color = if (inside) Color.White else Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(x, top + (bodyH - barH) / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f),
                )
            }
            // Marco + asas en los bordes (visibles aunque la ventana sea mínima).
            drawRoundRect(
                color = storyAccentColor(),
                topLeft = Offset(startX, top),
                size = Size((endX - startX).coerceAtLeast(2f), bodyH),
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(2.dp.toPx()),
            )
            val handleW = 12.dp.toPx()
            val handleH = 44.dp.toPx()
            listOf(startX, endX).forEach { edgeX ->
                val hx = (edgeX - handleW / 2f).coerceIn(0f, (w - handleW).coerceAtLeast(0f))
                drawRoundRect(
                    color = storyAccentColor(),
                    topLeft = Offset(hx, top + (bodyH - handleH) / 2f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(handleW / 2f),
                )
                // Agarre: dos líneas blancas.
                listOf(-2.5f, 2.5f).forEach { dx ->
                    drawLine(
                        color = Color.White,
                        start = Offset(hx + handleW / 2f + dx.dp.toPx() / 2f, top + bodyH / 2f - 8.dp.toPx()),
                        end = Offset(hx + handleW / 2f + dx.dp.toPx() / 2f, top + bodyH / 2f + 8.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
            }
            // Cabezal de reproducción en su posición real.
            if (totalMs > 0 && playheadMs in window.startMs..window.endMs) {
                val hx = w * playheadMs.toFloat() / totalMs
                drawLine(
                    color = Color.White,
                    start = Offset(hx, top + 4.dp.toPx()),
                    end = Offset(hx, top + bodyH - 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
    }
}
