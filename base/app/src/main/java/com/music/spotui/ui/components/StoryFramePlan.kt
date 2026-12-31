/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

/**
 * El reloj de salida nunca depende de la llegada del decodificador. Elegimos el último
 * PTS visible en cada instante. Los paquetes se conservan en orden de decodificación.
 */
internal object StoryFramePlan {
    const val FPS = 60
    fun timeUs(index: Int) = index * 1_000_000L / FPS
    fun count(durationUs: Long) = ((durationUs * FPS + 999_999L) / 1_000_000L).toInt()

    data class Tick(val pass: Int, val sourceUs: Long)

    fun build(
        packetPts: List<Long>, durationUs: Long, declaredUs: Long,
        clipTargets: LongArray?,
    ): List<Tick> {
        val sorted = packetPts.distinct().sorted()
        require(sorted.size >= 2) { "cover has fewer than two timestamps" }
        val step = sorted.zipWithNext { a, b -> b - a }.sorted()[(sorted.size - 2) / 2]
        val span = sorted.last() - sorted.first()
        // Algunos contenedores incluyen el PTS inicial en la duración o no la publican.
        val period = if (declaredUs > span && declaredUs - span <= step * 2)
            declaredUs else span + step
        val tolerance = maxOf(250_000L, step * 3)
        var pass = 0
        var previous = Long.MIN_VALUE
        val ticks = List(count(durationUs)) { index ->
            val target = if (clipTargets == null) {
                val t = timeUs(index)
                pass = (t / period).toInt()
                sorted.first() + t % period
            } else {
                clipTargets[index]
            }
            // El contenedor puede redondear 66 666,67 us a 66 667 us o a 67 ms.
            // Sin esta tolerancia se repetiría el fotograma anterior en esos ticks.
            val hit = sorted.binarySearch(target)
            val next = -hit - 1
            val pts = when {
                hit >= 0 -> sorted[hit]
                next < sorted.size && sorted[next] - target <= minOf(1_000L, step / 4) -> sorted[next]
                else -> sorted[(next - 1).coerceAtLeast(0)]
            }
            require(kotlin.math.abs(target - pts) <= tolerance) {
                "cover gap at $target us, nearest $pts us"
            }
            if (clipTargets != null && pts < previous) pass++ // cambio de tramo hacia atrás
            previous = pts
            Tick(pass, pts)
        }
        require(ticks.size < 2 || ticks.any { it.sourceUs != ticks.first().sourceUs }) {
            "cover would be static"
        }
        return ticks
    }
}

/** Nunca escribir una excepción de red, cabeceras o una URL sin filtrar en Logcat. */
internal object StoryExportLog {
    private val address = Regex("""(?i)(?:[a-z][a-z0-9+.-]*:(?:/{1,2}|%2f)|www\.|/|\?)[^\s]*""")
    private val credentials = Regex(
        """(?i)\b(?:authorization|bearer|basic|cookie|set-cookie|token|access_token|refresh_token|password|signature|secret|api[-_]?key|sp_dc|headers?)\b.*""")
    private val opaque = Regex("""\S*[=?&]\S*|[A-Za-z0-9_.+%-]{28,}""")

    fun message(t: Throwable): String {
        val raw = t.message.orEmpty().replace(Regex("""[\p{Cntrl}]+"""), " ")
        return opaque.replace(address.replace(credentials.replace(raw, "[redacted]"), "[uri]"),
            "[redacted]").take(240).ifBlank { "(no message)" }
    }
}
