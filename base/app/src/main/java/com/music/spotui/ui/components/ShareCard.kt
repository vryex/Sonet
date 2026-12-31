package com.music.spotui.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.myspoti.engine.R
import com.bumptech.glide.Glide
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * La tarjeta de historia 1080x1920 (degradado con los colores de la portada,
 * portada grande, título, artista) que usan el editor, el visor y la
 * exportación a video. La hoja de «Compartir tarjeta» se quitó en beta.43:
 * en su lugar se descarga la historia como video.
 */
enum class ShareCardStyle(val key: String) {
    GLASS("cristal"), LYRICS("letra"), MINIMAL("minimal"), COVER("portada");
    companion object { fun fromKey(key: String) = entries.firstOrNull { it.key == key } ?: GLASS }
}

object ShareCard {
    private const val W = 1080
    private const val H = 1920

    // Zonas de letra como fracción del alto de la tarjeta: el editor y el
    // visor colocan ahí la letra animada y nada más vive en ese espacio.
    const val LYRICS_ZONE_TOP = 0.345f
    const val LYRICS_ZONE_HEIGHT = 0.27f
    const val COVER_ZONE_TOP = 0.36f
    const val COVER_ZONE_HEIGHT = 0.28f

    /** Rect de la portada como fracción de la tarjeta (x, y, ancho, alto) y
     *  su radio de esquina como fracción del ancho: ahí va el video (Canvas)
     *  encima del bitmap, en el mismo encuadre que la preview (beta.40).
     *  Replica la geometría de render() por estilo. */
    fun coverRect(style: ShareCardStyle, title: String, artist: String, durationMs: Long): FloatArray {
        fun layoutHeight(text: String, size: Float, bold: Boolean, width: Int = 790, maxLines: Int = 2): Int {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
                .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build().height
        }
        val barHeight = if (durationMs > 0) 92f else 10f
        return when (style) {
            ShareCardStyle.COVER -> floatArrayOf(0f, 0f, 1f, 1f, 0f)
            ShareCardStyle.LYRICS -> {
                val side = 440f
                floatArrayOf((W - side) / 2f / W, 170f / H, side / W, side / H, 36f / W)
            }
            ShareCardStyle.MINIMAL -> {
                val t = layoutHeight(title, 80f, true)
                val a = layoutHeight(artist, 52f, false, maxLines = 1)
                val side = minOf(790f, H - 300f - 56f - t - 24f - a - 44f - barHeight - 130f)
                floatArrayOf((W - side) / 2f / W, 300f / H, side / W, side / H, 28f / W)
            }
            ShareCardStyle.GLASS -> {
                val t = layoutHeight(title, 64f, true)
                val a = layoutHeight(artist, 47f, false, maxLines = 1)
                val side = minOf(790f, 1640f - 335f - 50f - t - 22f - a - 44f - barHeight - 48f)
                floatArrayOf((W - side) / 2f / W, 335f / H, side / W, side / H, 40f / W)
            }
        }
    }

    /**
     * Rect de la barra de progreso como fracción de la tarjeta (x, y, ancho):
     * ahí va la barra EN VIVO de Historias encima del bitmap (beta.41: la
     * horneada quedaba quieta en la posición inicial). Replica la geometría
     * de render() por estilo, igual que coverRect.
     */
    fun progressRect(style: ShareCardStyle, title: String, artist: String, durationMs: Long): FloatArray {
        fun layoutHeight(text: String, size: Float, bold: Boolean, maxLines: Int = 2): Int {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, 790)
                .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build().height
        }
        val barHeight = if (durationMs > 0) 92f else 10f
        return when (style) {
            ShareCardStyle.COVER -> floatArrayOf(90f / W, (H - 130f - barHeight) / H, 900f / W)
            ShareCardStyle.LYRICS -> {
                val t = layoutHeight(title, 56f, true)
                val a = layoutHeight(artist, 46f, false, maxLines = 1)
                val y = H * LYRICS_ZONE_TOP + H * LYRICS_ZONE_HEIGHT + 56f + t + 18f + a + 44f
                floatArrayOf(145f / W, y / H, 790f / W)
            }
            ShareCardStyle.MINIMAL -> {
                val t = layoutHeight(title, 80f, true)
                val a = layoutHeight(artist, 52f, false, maxLines = 1)
                val side = minOf(790f, H - 300f - 56f - t - 24f - a - 44f - barHeight - 130f)
                floatArrayOf(145f / W, (300f + side + 56f + t + 24f + a + 44f) / H, 790f / W)
            }
            ShareCardStyle.GLASS -> {
                val t = layoutHeight(title, 64f, true)
                val a = layoutHeight(artist, 47f, false, maxLines = 1)
                val side = minOf(790f, 1640f - 335f - 50f - t - 22f - a - 44f - barHeight - 48f)
                floatArrayOf(145f / W, (335f + side + 50f + t + 22f + a + 44f) / H, 790f / W)
            }
        }
    }

    /**
     * [reserveLyricZone]: Stories deja la zona de letra vacía en el bitmap
     * porque ahí va la letra animada sincronizada; sin esto, Letra sin línea
     * estática caería a Cristal y ambos estilos se verían iguales.
     */
    suspend fun render(context: Context, target: ShareTarget, style: ShareCardStyle = ShareCardStyle.GLASS,
                       reserveLyricZone: Boolean = false, liveProgress: Boolean = false, hideCoverTitle: Boolean = false): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cover = loadCover(context, target.coverUri)
                render(context, target, cover, style, reserveLyricZone, liveProgress, hideCoverTitle)
            }.getOrNull()
        }

    private fun loadCover(context: Context, uri: String): Bitmap? {
        if (uri.isBlank()) return null
        val bmp = runCatching {
            Glide.with(context.applicationContext).asBitmap().load(app.myspoti.host.android.Covers.large(uri)).submit(1000, 1000).get()
        }.getOrNull() ?: return null
        return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    /** Color medio de una mitad de la portada, pa el degradado de fondo. */
    private fun averageColor(cover: Bitmap, topHalf: Boolean): Int {
        val small = Bitmap.createScaledBitmap(cover, 24, 24, true)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val yRange = if (topHalf) 0 until 12 else 12 until 24
        for (y in yRange) for (x in 0 until 24) {
            val px = small.getPixel(x, y)
            r += Color.red(px); g += Color.green(px); b += Color.blue(px); n++
        }
        if (small !== cover) small.recycle()
        return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    /** A colour darkened toward black by [fraction] (0 = same, 1 = black). */
    private fun darken(color: Int, fraction: Float): Int {
        val keep = 1f - fraction
        return Color.rgb(
            (Color.red(color) * keep).toInt(),
            (Color.green(color) * keep).toInt(),
            (Color.blue(color) * keep).toInt(),
        )
    }

    private fun render(context: Context, target: ShareTarget, cover: Bitmap?, style: ShareCardStyle, reserveLyricZone: Boolean = false, liveProgress: Boolean = false, hideCoverTitle: Boolean = false): Bitmap {
        val title = target.title; val artist = target.subtitle
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val accent = storyAccentColor().toArgb()
        val progress = if (target.durationMs > 0 && target.positionMs > 0)
            (target.positionMs.toFloat() / target.durationMs).coerceIn(0f, 1f) else 0.35f
        val effective = if (style == ShareCardStyle.LYRICS && target.lyric.isBlank() && !reserveLyricZone) ShareCardStyle.GLASS else style

        // Fondo: degradado suave con los colores de la portada, sin estirar
        // la imagen (beta.39: la miniatura 16×16 estirada se veía pixelada).
        // Portada a pantalla completa solo en COVER.
        if (cover != null && effective == ShareCardStyle.COVER) {
            paint.shader = LinearGradient(0f, 0f, 0f, H.toFloat(),
                intArrayOf(darken(accent, 0.45f), darken(accent, 0.8f), Color.BLACK), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
            paint.shader = null
            c.drawBitmap(cover, null, RectF(-420f, 0f, W + 420f, H.toFloat()), paint)
        } else {
            val top = cover?.let { averageColor(it, topHalf = true) } ?: accent
            val bottom = cover?.let { averageColor(it, topHalf = false) } ?: accent
            val strength = if (effective == ShareCardStyle.MINIMAL) 0.72f else 0.58f
            paint.shader = LinearGradient(0f, 0f, 0f, H.toFloat(),
                intArrayOf(darken(top, strength), darken(bottom, strength + 0.18f), Color.BLACK),
                null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
            paint.shader = null
        }
        // Sin velo ni degradado oscuro encima: la portada se ve limpia tal
        // cual la imagen en los 4 estilos (beta.38). El
        // fondo de los demás estilos ya es oscuro de por sí.

        fun drawCover(box: RectF, radius: Float) {
            // Sin sombra/elevación bajo la portada.
            if (cover != null) {
                val layer = c.saveLayer(box, null)
                c.drawRoundRect(box, radius, radius, paint.apply { color = Color.BLACK })
                paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
                c.drawBitmap(cover, null, box, paint)
                paint.xfermode = null
                c.restoreToCount(layer)
            } else {
                paint.color = Color.rgb(40, 40, 40)
                c.drawRoundRect(box, radius, radius, paint)
            }
        }
        // One shared margin grid so every style lines up exactly (nothing crooked):
        // outer margin 90, inner content 145..935 (790 wide, centred).
        fun textLayout(text: String, size: Float, bold: Boolean, alpha: Int, maxLines: Int, align: Layout.Alignment, width: Int = 790, shadow: Boolean = false): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alpha, 255, 255, 255); textSize = size
                if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                // Solo sombra del texto (Portada sobre la imagen limpia),
                // nunca un velo sobre la portada entera.
                if (shadow) setShadowLayer(18f, 0f, 4f, Color.argb(200, 0, 0, 0))
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
                .setAlignment(align).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
        }
        fun drawText(layout: StaticLayout, top: Float, left: Float = 145f) {
            c.save(); c.translate(left, top); layout.draw(c); c.restore()
        }

        // Barra de progreso + tiempos en su propia zona; devuelve el alto usado.
        // Con liveProgress (Historias) no se hornea nada: la barra y los
        // tiempos van en vivo encima (progressRect), avanzando con el audio.
        fun drawProgress(top: Float, left: Float = 145f, width: Float = 790f): Float {
            if (liveProgress) return if (target.durationMs > 0) 92f else 10f
            paint.color = Color.argb(90, 255, 255, 255)
            c.drawRoundRect(RectF(left, top, left + width, top + 10f), 5f, 5f, paint)
            paint.color = accent
            c.drawRoundRect(RectF(left, top, left + width * progress, top + 10f), 5f, 5f, paint)
            if (target.durationMs <= 0) return 10f
            val total = target.durationMs / 1000
            val at = (target.positionMs / 1000).coerceAtMost(total)
            val label = "%d:%02d  ·  %d:%02d".format(at / 60, at % 60, total / 60, total % 60)
            val times = textLayout(label, 36f, false, 190, 1, Layout.Alignment.ALIGN_NORMAL, width.toInt())
            drawText(times, top + 28f, left)
            return 28f + times.height
        }
        // Letra estática (compartir) que se achica hasta caber en su zona.
        fun lyricLayout(zoneHeight: Float, width: Int = 790): StaticLayout {
            var size = 84f
            var layout = textLayout(target.lyric, size, true, 255, 6, Layout.Alignment.ALIGN_CENTER, width)
            while (layout.height > zoneHeight && size > 42f) {
                size -= 6f
                layout = textLayout(target.lyric, size, true, 255, 6, Layout.Alignment.ALIGN_CENTER, width)
            }
            return layout
        }

        when (effective) {
            ShareCardStyle.LYRICS -> {
                // Zonas que nunca se pisan: portada, letra, título/artista, barra.
                val side = 440f
                drawCover(RectF((W - side) / 2f, 170f, (W + side) / 2f, 170f + side), 36f)
                val zoneTop = H * LYRICS_ZONE_TOP
                val zoneHeight = H * LYRICS_ZONE_HEIGHT
                if (target.lyric.isNotBlank()) {
                    val lyric = lyricLayout(zoneHeight)
                    drawText(lyric, zoneTop + (zoneHeight - lyric.height) / 2f)
                }
                var y = zoneTop + zoneHeight + 56f
                val t = textLayout(title, 56f, true, 235, 2, Layout.Alignment.ALIGN_CENTER)
                drawText(t, y); y += t.height + 18f
                val a = textLayout(artist, 46f, false, 205, 1, Layout.Alignment.ALIGN_CENTER)
                drawText(a, y); y += a.height + 44f
                drawProgress(y)
            }
            ShareCardStyle.COVER -> {
                // Letra opcional centrada en medio; abajo título/artista/barra.
                if (target.lyric.isNotBlank()) {
                    val zoneTop = H * COVER_ZONE_TOP
                    val zoneHeight = H * COVER_ZONE_HEIGHT
                    val lyric = lyricLayout(zoneHeight, 900)
                    drawText(lyric, zoneTop + (zoneHeight - lyric.height) / 2f, 90f)
                }
                val t = textLayout(title, 76f, true, 255, 2, Layout.Alignment.ALIGN_NORMAL, 900, shadow = true)
                val a = textLayout(artist, 52f, false, 220, 1, Layout.Alignment.ALIGN_NORMAL, 900, shadow = true)
                val barHeight = if (target.durationMs > 0) 92f else 10f
                var y = H - 130f - barHeight - 44f - a.height - 20f - t.height
                // Portada en Historias: título/artista van SIEMPRE en overlay
                // (con y sin video, misma posición); hornearlos duplicaba el
                // título al encender el video (beta.50).
                if (!hideCoverTitle) {
                    drawText(t, y, 90f); y += t.height + 20f
                    drawText(a, y, 90f)
                }
                y += a.height + 44f
                drawProgress(y, 90f, 900f)
            }
            ShareCardStyle.MINIMAL -> {
                val t = textLayout(title, 80f, true, 255, 2, Layout.Alignment.ALIGN_CENTER)
                val a = textLayout(artist, 52f, false, 210, 1, Layout.Alignment.ALIGN_CENTER)
                val barHeight = if (target.durationMs > 0) 92f else 10f
                // La portada se achica antes de que algo se superponga.
                val side = minOf(790f, H - 300f - 56f - t.height - 24f - a.height - 44f - barHeight - 130f)
                drawCover(RectF((W - side) / 2f, 300f, (W + side) / 2f, 300f + side), 28f)
                var y = 300f + side + 56f
                drawText(t, y); y += t.height + 24f
                drawText(a, y); y += a.height + 44f
                drawProgress(y)
            }
            ShareCardStyle.GLASS -> {
                // Panel de cristal con zonas: portada, título/artista, barra.
                paint.color = Color.argb(70, 255, 255, 255)
                c.drawRoundRect(RectF(90f, 280f, 990f, 1640f), 56f, 56f, paint)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
                paint.color = Color.argb(110, 255, 255, 255)
                c.drawRoundRect(RectF(90f, 280f, 990f, 1640f), 56f, 56f, paint)
                paint.style = Paint.Style.FILL
                val t = textLayout(title, 64f, true, 255, 2, Layout.Alignment.ALIGN_NORMAL)
                val a = textLayout(artist, 47f, false, 205, 1, Layout.Alignment.ALIGN_NORMAL)
                val barHeight = if (target.durationMs > 0) 92f else 10f
                val side = minOf(790f, 1640f - 335f - 50f - t.height - 22f - a.height - 44f - barHeight - 48f)
                drawCover(RectF((W - side) / 2f, 335f, (W + side) / 2f, 335f + side), 40f)
                var y = 335f + side + 50f
                drawText(t, y); y += t.height + 22f
                drawText(a, y); y += a.height + 44f
                drawProgress(y)
            }
        }
        return out
    }
}
