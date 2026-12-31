package com.music.spotui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.RemoteViews
import app.myspoti.engine.R
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Home screen widgets Sonet (ancho 4x1 y compacto 2x2, negro/rosa): the
 * current track with previous, play / pause and next. [show] is called with
 * each now-playing change; the buttons drive [SongPlayer] and touching the
 * cover opens Sonet.
 */
open class NowPlayingWidget : AppWidgetProvider() {

    open val layout: Int get() = R.layout.widget_now_playing

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        render(context, manager, ids, layout)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PREVIOUS -> SongPlayer.previous()
            ACTION_TOGGLE -> {
                // Flip the button at once: waiting for the page to report the
                // new state left the widget showing the old one for seconds
                // (beta.23). The real state reconciles it right after.
                flipPlaying(context)
                if (SongPlayer.isPlaying()) SongPlayer.pause(by = "widget") else SongPlayer.play(by = "widget")
            }
            ACTION_NEXT -> SongPlayer.next()
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val ACTION_PREVIOUS = "app.myspoti.widget.PREVIOUS"
        private const val ACTION_TOGGLE = "app.myspoti.widget.TOGGLE"
        private const val ACTION_NEXT = "app.myspoti.widget.NEXT"

        private data class Shown(val title: String, val artist: String, val coverUrl: String?, val playing: Boolean, val positionMs: Long = 0L, val durationMs: Long = 0L, val at: Long = 0L)

        @Volatile private var shown = Shown("", "", null, false)
        @Volatile private var cover: Bitmap? = null
        @Volatile private var coverUrl: String? = null
        // Last covers with their gradients: going back a song (or replaying
        // one) redraws with its cover at once instead of downloading it
        // again while the launcher icon sits there (beta.23).
        private val coverCache = object : LinkedHashMap<String, Pair<Bitmap, Bitmap>>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Bitmap, Bitmap>>) = size > 8
        }
        private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val http by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build() }

        /** The track on screen changed (or its play state): redraw the widgets, if any. */
        fun show(context: Context, title: String, artist: String, coverUrl: String?, playing: Boolean, positionMs: Long = 0L, durationMs: Long = 0L) {
            val next = Shown(title, artist, coverUrl, playing, positionMs, durationMs, SystemClock.elapsedRealtime())
            // Position alone does not redraw in full: the ticker estimates it.
            // But a jump (a seek in the app, beta.24) pushes the bar at once:
            // waiting for the 2 s ticker left it behind, and paused it never came.
            if (next.title == shown.title && next.artist == shown.artist &&
                next.coverUrl == shown.coverUrl && next.playing == shown.playing &&
                next.durationMs == shown.durationMs) {
                val estimated = if (shown.playing && shown.durationMs > 0)
                    (shown.positionMs + (next.at - shown.at)).coerceIn(0L, shown.durationMs) else shown.positionMs
                shown = next
                if (kotlin.math.abs(positionMs - estimated) > 1_500L) pushProgress(context)
                return
            }
            shown = next
            // A cover already downloaded (previous song, replay) is on screen
            // in the first draw, not after a network round trip.
            if (coverUrl != null && coverUrl != this.coverUrl) synchronized(coverCache) { coverCache[coverUrl] }?.let {
                cover = it.first; gradient = it.second; this.coverUrl = coverUrl
            }
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val wide = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
            val small = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetSmall::class.java))
            if (wide.isEmpty() && small.isEmpty()) return
            fun draw() {
                if (wide.isNotEmpty()) render(app, manager, wide, R.layout.widget_now_playing)
                if (small.isNotEmpty()) render(app, manager, small, R.layout.widget_now_playing_small)
            }
            draw()
            scheduleTick(app)
            if (coverUrl != null && coverUrl != this.coverUrl) io.launch {
                val bmp = runCatching {
                    http.newCall(Request.Builder().url(coverUrl).build()).execute().use { r ->
                        // Sampled decode: the full cover (640px+) was decoded
                        // whole just to shrink it to 160.
                        val bytes = r.body.bytes()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 160 && bounds.outHeight / (sample * 2) >= 160) sample *= 2
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                            BitmapFactory.Options().apply { inSampleSize = sample })
                            ?.let { Bitmap.createScaledBitmap(it, 160, 160, true) }
                    }
                }.getOrNull() ?: return@launch
                val grad = gradientFrom(bmp)
                synchronized(coverCache) { coverCache[coverUrl] = bmp to grad }
                // A later track may have replaced it meanwhile.
                if (shown.coverUrl != coverUrl) return@launch
                cover = bmp
                gradient = grad
                this@Companion.coverUrl = coverUrl
                draw()
            }
        }

        /** The widget's own play/pause tap: show the new state now, not when the page reports it. */
        fun flipPlaying(context: Context) {
            val s = shown
            if (s.title.isBlank()) return
            val pos = if (s.playing && s.durationMs > 0)
                (s.positionMs + (SystemClock.elapsedRealtime() - s.at)).coerceIn(0L, s.durationMs) else s.positionMs
            shown = s.copy(playing = !s.playing, positionMs = pos, at = SystemClock.elapsedRealtime())
            refresh(context)
            scheduleTick(context.applicationContext)
        }

        /** A seek in the app: the bar jumps now, not at the next ticker (beta.24). */
        fun seeked(context: Context, positionMs: Long) {
            val s = shown
            if (s.title.isBlank() || s.durationMs <= 0) return
            shown = s.copy(positionMs = positionMs.coerceIn(0L, s.durationMs), at = SystemClock.elapsedRealtime())
            pushProgress(context)
            scheduleTick(context.applicationContext)
        }

        /** Partial update, progress only: no bitmaps resent. */
        private fun pushProgress(context: Context) {
            val app = context.applicationContext
            val s = shown
            if (s.durationMs <= 0) return
            val manager = AppWidgetManager.getInstance(app)
            val wide = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
            val small = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetSmall::class.java))
            fun partial(layout: Int, ids: IntArray) {
                val views = RemoteViews(app.packageName, layout).apply {
                    setProgressBar(R.id.widget_progress, 1000, (s.positionMs * 1000L / s.durationMs).toInt(), false)
                }
                manager.partiallyUpdateAppWidget(ids, views)
            }
            if (wide.isNotEmpty()) partial(R.layout.widget_now_playing, wide)
            if (small.isNotEmpty()) partial(R.layout.widget_now_playing_small, small)
        }

        /** Accent/theme changed in the app: redraw widgets in place, no re-adding them. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val wide = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
            val small = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetSmall::class.java))
            if (wide.isNotEmpty()) render(app, manager, wide, R.layout.widget_now_playing)
            if (small.isNotEmpty()) render(app, manager, small, R.layout.widget_now_playing_small)
        }

        /** Play/pause button in the active accent (beta.22: it was fixed Sonet pink). */
        private fun playButton(context: Context, playing: Boolean): Bitmap {
            runCatching { com.music.spotui.data.api.SupportReminder.init(context) }
            runCatching { com.music.spotui.data.preferences.ThemePref.load(context) }
            val accent = runCatching {
                val c = if (com.music.spotui.data.preferences.LookPref.look == com.music.spotui.data.preferences.Look.IMMERSIVE)
                    com.music.spotui.ui.immersive.Immersive.Accent else com.music.spotui.ui.theme.AppAccent
                android.graphics.Color.rgb((c.red*255).toInt(), (c.green*255).toInt(), (c.blue*255).toInt())
            }.getOrDefault(android.graphics.Color.rgb(0xF8,0x02,0x7D))
            buttonCache[accent to playing]?.let { return it }
            val size = 132
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = accent
            canvas.drawCircle(size/2f, size/2f, size/2f, paint)
            paint.color = android.graphics.Color.WHITE
            if (playing) {
                canvas.drawRoundRect(RectF(44f,40f,60f,92f), 6f, 6f, paint)
                canvas.drawRoundRect(RectF(72f,40f,88f,92f), 6f, 6f, paint)
            } else {
                val path = Path().apply { moveTo(52f,38f); lineTo(96f,66f); lineTo(52f,94f); close() }
                canvas.drawPath(path, paint)
            }
            buttonCache[accent to playing] = out
            return out
        }

        private val buttonCache = mutableMapOf<Pair<Int, Boolean>, Bitmap>()
        @Volatile private var gradient: Bitmap? = null
        private val ticker = Handler(Looper.getMainLooper())
        private var ticking = false

        /** While playing, advance the bar every 2 s with a partial update
         * (progress only: resending the whole RemoteViews with its bitmaps
         * every tick made the launcher lag behind, beta.23); paused costs nothing. */
        private fun scheduleTick(app: Context) {
            if (ticking) return
            if (!shown.playing || shown.durationMs <= 0) return
            ticking = true
            ticker.postDelayed(object : Runnable {
                override fun run() {
                    val manager = AppWidgetManager.getInstance(app)
                    val wide = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
                    val small = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetSmall::class.java))
                    if (!shown.playing || shown.durationMs <= 0 || (wide.isEmpty() && small.isEmpty())) {
                        ticking = false; return
                    }
                    val s = shown
                    val pos = (s.positionMs + (SystemClock.elapsedRealtime() - s.at)).coerceIn(0L, s.durationMs)
                    fun partial(layout: Int, ids: IntArray) {
                        val views = RemoteViews(app.packageName, layout).apply {
                            setProgressBar(R.id.widget_progress, 1000, (pos * 1000L / s.durationMs).toInt(), false)
                        }
                        manager.partiallyUpdateAppWidget(ids, views)
                    }
                    if (wide.isNotEmpty()) partial(R.layout.widget_now_playing, wide)
                    if (small.isNotEmpty()) partial(R.layout.widget_now_playing_small, small)
                    ticker.postDelayed(this, 2_000L)
                }
            }, 2_000L)
        }

        /** Dark gradient from the cover's dominant (most saturated) colour. Square on purpose:
     * the root clips it to the widget outline. Baking corners into the bitmap and stretching
     * it with fitXY made elliptical, asymmetric corners (beta.22 fix). */
        private fun gradientFrom(bmp: Bitmap): Bitmap {
            val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
            var r = 0.0; var g = 0.0; var b = 0.0; var w = 0.0
            for (y in 0 until 24) for (x in 0 until 24) {
                val c = small.getPixel(x, y)
                val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
                val weight = 0.15 + hsv[1].toDouble() * hsv[2].toDouble()
                r += Color.red(c) * weight; g += Color.green(c) * weight; b += Color.blue(c) * weight; w += weight
            }
            fun dark(v: Double, f: Double) = (v / w * f).toInt().coerceIn(0, 255)
            val top = Color.rgb(dark(r, 0.55), dark(g, 0.55), dark(b, 0.55))
            val out = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 240f, 120f, top, Color.rgb(5, 5, 8), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(RectF(0f, 0f, 240f, 120f), paint)
            return out
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, layout: Int) {
            val s = shown
            val views = RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widget_title, s.title.ifBlank { context.getString(R.string.app_name) })
                setTextViewText(R.id.widget_artist, s.artist)
                // Sonet beta.20: progress bar (estimated between updates) and
                // a dark gradient from the cover's dominant colour, like the
                // player. No pink outline any more.
                val pos = if (s.playing && s.durationMs > 0)
                    (s.positionMs + (SystemClock.elapsedRealtime() - s.at)).coerceIn(0L, s.durationMs) else s.positionMs
                setProgressBar(R.id.widget_progress, 1000,
                    if (s.durationMs > 0) (pos * 1000L / s.durationMs).toInt() else 0, false)
                gradient?.let { setImageViewBitmap(R.id.widget_bg, it) }
                val bmp = cover.takeIf { coverUrl == s.coverUrl }
                if (bmp != null) setImageViewBitmap(R.id.widget_cover, bmp) else setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
                setImageViewBitmap(R.id.widget_play, playButton(context, s.playing))
                setOnClickPendingIntent(R.id.widget_previous, action(context, ACTION_PREVIOUS, 1))
                setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 2))
                setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT, 3))
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                if (open != null) setOnClickPendingIntent(R.id.widget_root,
                    PendingIntent.getActivity(context, 4, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            manager.updateAppWidget(ids, views)
        }

        private fun action(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** El widget compacto 2x2: misma reproducción y controles, portada grande. */
class NowPlayingWidgetSmall : NowPlayingWidget() {
    override val layout: Int get() = R.layout.widget_now_playing_small
}
