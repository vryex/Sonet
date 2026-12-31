/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

/**
 * Reglas puras de Stories (sin Compose ni Android): ventana del fragmento,
 * geometría del selector y reloj monotónico del visor. Separadas pa poder
 * probarlas sin teléfono (StoryTimelineTest).
 *
 * La ventana es continua de 3 a 60 s, igual que el servidor. Una pista de
 * menos de 3 s se usa entera. Sin duración fiable no se inventa escala.
 */
object StoryTimeline {
    const val MIN_LEN_MS = 3_000L
    const val MAX_LEN_MS = 60_000L

    data class Window(val startMs: Long, val lenMs: Long) {
        val endMs: Long get() = startMs + lenMs
    }

    fun needsRewind(ended: Boolean, positionMs: Long) = ended || positionMs > 0L

    /**
     * Ventana de reproducción del visor (beta.81): el fragmento guardado en
     * el servidor ya empieza en 0, así que se recorta [0, largo); la canción
     * resuelta se recorta en su ventana real. El largo no cambia: letra y
     * barra del visor calculan aparte con el inicio del fragmento.
     */
    fun viewerWindow(range: Window, fragment: Boolean): Window =
        if (fragment) Window(0L, range.lenMs) else range

    /** Durante una consulta pendiente no hay tiempo reproducido que mostrar. */
    fun previewPosition(window: Window, previous: Long, positionMs: Long?): Long =
        (positionMs?.minus(window.startMs) ?: previous).coerceIn(0L, window.lenMs)

    fun viewerAllows(current: Boolean, manual: Boolean, background: Boolean, suspended: Boolean) =
        current && !manual && !background && !suspended

    enum class Grab { BODY, START, END }

    /** Longitud válida pa una pista de [totalMs] (total <= 0: desconocida). */
    fun clampLen(totalMs: Long, lenMs: Long): Long = when {
        totalMs in 1 until MIN_LEN_MS -> totalMs
        totalMs > 0 -> lenMs.coerceIn(MIN_LEN_MS, minOf(MAX_LEN_MS, totalMs))
        else -> lenMs.coerceIn(MIN_LEN_MS, MAX_LEN_MS)
    }

    /** Ventana dentro de la pista; con total desconocido solo se acota el largo. */
    fun clamp(totalMs: Long, startMs: Long, lenMs: Long): Window {
        val len = clampLen(totalMs, lenMs)
        val maxStart = if (totalMs > 0) (totalMs - len).coerceAtLeast(0L) else Long.MAX_VALUE / 4
        return Window(startMs.coerceIn(0L, maxStart), len)
    }

    /**
     * Arrastre 1:1: [base] es la ventana al empezar el gesto y [deltaMs] el
     * desplazamiento horizontal COMPLETO desde ese punto (no el delta parcial
     * de cada evento: ese era el bug que pegaba el cuadro). El cuerpo mueve la
     * ventana entera; cada asa fija el extremo opuesto.
     */
    fun drag(totalMs: Long, base: Window, grab: Grab, deltaMs: Long): Window {
        if (totalMs <= 0) return clamp(totalMs, base.startMs, base.lenMs)
        return when (grab) {
            Grab.BODY -> clamp(totalMs, base.startMs + deltaMs, base.lenMs)
            Grab.START -> {
                val end = base.endMs
                val minLen = minOf(MIN_LEN_MS, totalMs)
                val start = (base.startMs + deltaMs)
                    .coerceIn((end - MAX_LEN_MS).coerceAtLeast(0L), end - minLen)
                Window(start, end - start)
            }
            Grab.END -> {
                val minLen = minOf(MIN_LEN_MS, totalMs)
                val end = (base.endMs + deltaMs)
                    .coerceIn(base.startMs + minLen, minOf(totalMs, base.startMs + MAX_LEN_MS))
                Window(base.startMs, end - base.startMs)
            }
        }
    }

    /** Atajo de duración (chip): conserva el inicio si cabe, si no corre la ventana. */
    fun chip(totalMs: Long, base: Window, lenMs: Long): Window =
        clamp(totalMs, base.startMs, lenMs)

    /**
     * Qué se agarró según la x del toque. Las asas viven FUERA de cada borde
     * (zona de [handlePx] hacia afuera + una franja fina dentro): así el
     * cuerpo sigue agarrable aunque la ventana sea de 3 s en una canción
     * larga, y las asas siguen accesibles pegadas a los extremos.
     */
    fun grabAt(xPx: Float, widthPx: Float, totalMs: Long, window: Window, handlePx: Float): Grab {
        if (widthPx <= 0f || totalMs <= 0) return Grab.BODY
        val startX = widthPx * window.startMs / totalMs
        val endX = widthPx * window.endMs / totalMs
        val lip = handlePx / 4f
        val nearStart = xPx >= startX - handlePx && xPx <= startX + lip
        val nearEnd = xPx <= endX + handlePx && xPx >= endX - lip
        return when {
            nearStart && nearEnd ->
                if (kotlin.math.abs(xPx - startX) <= kotlin.math.abs(xPx - endX)) Grab.START else Grab.END
            nearStart -> Grab.START
            nearEnd -> Grab.END
            else -> Grab.BODY
        }
    }

    /** Fracciones exactas pa dibujar: sin ancho mínimo artificial. */
    fun fractions(totalMs: Long, window: Window): Pair<Float, Float> {
        if (totalMs <= 0) return 0f to 1f
        val start = (window.startMs.toFloat() / totalMs).coerceIn(0f, 1f)
        val end = (window.endMs.toFloat() / totalMs).coerceIn(start, 1f)
        return start to end
    }

    /**
     * Reloj del visor: un solo avance monotónico pa barra y letra.
     * - Sonando: manda la posición real del fragmento, nunca hacia atrás.
     * - Cargando/pausado: congelado.
     * - Sin audio (solo al agotar StoryStartGuard): corre el reloj monotónico.
     */
    data class Frame(
        val elapsedMs: Long = 0L,
        val started: Boolean = false,
        val silent: Boolean = false,
        val finished: Boolean = false,
    )

    fun step(
        frame: Frame,
        totalMs: Long,
        paused: Boolean,
        audioElapsedMs: Long?,
        audioEnded: Boolean,
        silentDeltaMs: Long,
        waitedMs: Long,
    ): Frame {
        if (frame.finished) return frame
        val total = totalMs.coerceAtLeast(1L)
        if (audioEnded) return frame.copy(elapsedMs = total, started = true, finished = true)
        if (paused) return frame
        var next = frame
        if (next.silent && audioElapsedMs != null && audioElapsedMs > 0L) {
            // El audio arrancó tarde (después de pasar a reloj silencioso):
            // resincronizar a su posición real, aunque la barra retroceda un
            // pelo; si no, barra y letra quedan adelantadas pa siempre.
            next = next.copy(
                elapsedMs = audioElapsedMs.coerceIn(0L, total),
                started = true, silent = false)
        } else if (!next.silent) {
            if (audioElapsedMs != null) {
                // Posición real: solo hacia adelante, sin proyectar futuro.
                val heard = audioElapsedMs.coerceIn(0L, total)
                if (heard > next.elapsedMs || !next.started) {
                    next = next.copy(elapsedMs = maxOf(next.elapsedMs, heard), started = true)
                }
            } else if (waitedMs >= SILENT_AFTER_MS) {
                // Sin fuente utilizable: desde aquí corre el reloj, sin sonido.
                next = next.copy(silent = true, started = true)
            }
        }
        if (next.silent && silentDeltaMs > 0) {
            next = next.copy(elapsedMs = (next.elapsedMs + silentDeltaMs).coerceAtMost(total))
        }
        if (next.elapsedMs >= total) next = next.copy(elapsedMs = total, finished = true)
        return next
    }

    const val SILENT_AFTER_MS = 5_000L

    /**
     * Promoción de la siguiente precargada: solo si es la misma historia que
     * toca abrir; cualquier otra se descarta (volver atrás = visita nueva).
     */
    fun promote(preparedId: String?, wantedId: String): Boolean =
        preparedId != null && preparedId == wantedId
}
