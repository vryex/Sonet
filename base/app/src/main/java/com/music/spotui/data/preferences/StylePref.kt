package com.music.spotui.data.preferences

/*
 * Estilos de Sonet: looks completos que cambian la forma de la app, no solo
 * los colores (eso es ThemePref). Un estilo declara esquinas, espaciado,
 * tamaño de texto, opacidad de superficies/cristal, forma del
 * mini-reproductor y si oculta partes que estorban. Se combina con el tema
 * de colores elegido: el tema manda en colores, el estilo en forma. Un look
 * de extensión (ui.style) sigue mandando en lo que declare. Formato de
 * look.json documentado en docs/LOOKS.md.
 */

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Los parámetros de forma de un estilo. Los valores por defecto = Sonet. */
data class StyleParams(
    /** Radio de esquina de tarjetas y botones, en dp. */
    val corner: Float = 14f,
    /** Radio de esquina de las portadas, en dp. */
    val coverCorner: Float = 10f,
    /** Espaciado general: 1 = el de siempre, más = más aire. */
    val spacing: Float = 1f,
    /** Tamaño de texto: 1 = el de siempre. */
    val textScale: Float = 1f,
    /** Opacidad de tarjetas y superficies (0.3–1). */
    val surfaceAlpha: Float = 1f,
    /** Opacidad del cristal de barras y cápsulas (0.3–1). */
    val glassAlpha: Float = 0.88f,
    /** Fuerza del borde luminoso del cristal (0–0.6). */
    val edgeAlpha: Float = 0.12f,
    /** Mini-reproductor en píldora (true) o tarjeta con esquinas del estilo. */
    val pillPlayer: Boolean = true,
    /** Alto de fila de lista, en dp. */
    val rowHeight: Float = 60f,
    /** Oculta DJ, podcasts y bloques extra de Home. */
    val hideExtras: Boolean = false,
)

/** Un estilo: nombre, autor, descripción corta y sus parámetros. */
data class StyleSpec(
    val id: String,
    val name: String,
    val author: String?,
    val detail: String?,
    val params: StyleParams,
    val builtin: Boolean = false,
)

object StylePref {
    private const val PREF = "settings_prefs"
    private const val KEY_ID = "style_id"
    private const val MAX_BYTES = 256 * 1024

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.filesDir, "looks").apply { mkdirs() }

    /** Estilos importados por el usuario (sin contar el pack de fábrica). */
    var installed by mutableStateOf<List<StyleSpec>>(emptyList())
        private set

    /** Id del estilo elegido, null = Sonet (por defecto). */
    var selectedId by mutableStateOf<String?>(null)
        private set

    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        installed = dir(c).listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { parse(f.readText(), builtin = false) }.getOrNull() }
            .sortedBy { it.name.lowercase() }
        selectedId = prefs(c).getString(KEY_ID, null)
        if (current == null) selectedId = null
    }

    /** Todos los estilos elegibles: pack de fábrica primero, luego importados. */
    val all: List<StyleSpec> get() = BUILTIN + installed

    /** El estilo elegido, o null si es Sonet por defecto. */
    val current: StyleSpec? get() = all.firstOrNull { it.id == selectedId }

    /** Los parámetros que se aplican ahora (por defecto = aspecto de siempre). */
    val params: StyleParams get() = current?.params ?: StyleParams()

    val hideExtras: Boolean get() = params.hideExtras

    /** Elige un estilo (null = volver a Sonet por defecto). */
    fun select(c: Context, id: String?) {
        selectedId = id
        prefs(c).edit().apply {
            if (id == null) remove(KEY_ID) else putString(KEY_ID, id)
        }.apply()
    }

    /**
     * Instala un estilo desde su JSON. Devuelve el estilo o lanza
     * [IllegalArgumentException] con el motivo en español.
     */
    fun install(c: Context, json: String): StyleSpec {
        val spec = parse(json, builtin = false)
        if (BUILTIN.any { it.id == spec.id }) throw IllegalArgumentException("Ese estilo ya viene incluido en Sonet.")
        File(dir(c), "${spec.id}.json").writeText(json)
        installed = (installed.filter { it.id != spec.id } + spec).sortedBy { it.name.lowercase() }
        return spec
    }

    fun installFile(c: Context, uri: Uri): StyleSpec {
        val text = c.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            if (bytes.size > MAX_BYTES) throw IllegalArgumentException("El archivo es demasiado grande para ser un estilo.")
            bytes.toString(Charsets.UTF_8)
        } ?: throw IllegalArgumentException("No se pudo leer el archivo.")
        return install(c, text)
    }

    /** Instala desde un link https (se llama fuera del hilo principal). */
    fun installLink(c: Context, link: String): StyleSpec {
        val url = runCatching { URL(link.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("Ese link no es válido.")
        if (url.protocol != "https") throw IllegalArgumentException("Solo se aceptan links https.")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode !in 200..299)
                throw IllegalArgumentException("El link respondió ${conn.responseCode}, no se pudo bajar el estilo.")
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_BYTES) throw IllegalArgumentException("El archivo es demasiado grande para ser un estilo.")
            return install(c, bytes.toString(Charsets.UTF_8))
        } finally {
            conn.disconnect()
        }
    }

    /** Borra un estilo importado; si era el elegido, vuelve a Sonet. */
    fun delete(c: Context, id: String) {
        File(dir(c), "$id.json").delete()
        installed = installed.filter { it.id != id }
        if (selectedId == id) select(c, null)
    }

    // ---------------------------------------------------------------- formato

    private fun slug(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "estilo" }

    private fun num(obj: JSONObject, key: String, range: ClosedFloatingPointRange<Float>): Float? {
        if (!obj.has(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        if (v.isNaN()) throw IllegalArgumentException("\"$key\" debe ser un número.")
        if (v.toFloat() !in range)
            throw IllegalArgumentException("\"$key\" debe estar entre ${range.start} y ${range.endInclusive}.")
        return v.toFloat()
    }

    private fun bool(obj: JSONObject, key: String): Boolean? {
        if (!obj.has(key)) return null
        return when (val v = obj.opt(key)) {
            is Boolean -> v
            else -> throw IllegalArgumentException("\"$key\" debe ser true o false.")
        }
    }

    /**
     * Lee un look.json: `{ "name": ..., "author": ..., "detail": ...,
     * "style": { "corner": 28, "spacing": 1.25, ... } }`. Los parámetros
     * también pueden ir sueltos arriba, sin "style".
     */
    fun parse(json: String, builtin: Boolean): StyleSpec {
        val root = runCatching { JSONObject(json) }.getOrNull()
            ?: throw IllegalArgumentException("Eso no es un look.json válido.")
        val name = root.optString("name").trim()
        if (name.isEmpty()) throw IllegalArgumentException("Al estilo le falta el nombre (\"name\").")
        val obj = root.optJSONObject("style") ?: root
        val d = StyleParams()
        val params = StyleParams(
            corner = num(obj, "corner", 0f..40f) ?: d.corner,
            coverCorner = num(obj, "coverCorner", 0f..32f) ?: d.coverCorner,
            spacing = num(obj, "spacing", 0.7f..1.5f) ?: d.spacing,
            textScale = num(obj, "textScale", 0.8f..1.3f) ?: d.textScale,
            surfaceAlpha = num(obj, "surfaceAlpha", 0.3f..1f) ?: d.surfaceAlpha,
            glassAlpha = num(obj, "glassAlpha", 0.3f..1f) ?: d.glassAlpha,
            edgeAlpha = num(obj, "edgeAlpha", 0f..0.6f) ?: d.edgeAlpha,
            pillPlayer = bool(obj, "pillPlayer") ?: d.pillPlayer,
            rowHeight = num(obj, "rowHeight", 40f..84f) ?: d.rowHeight,
            hideExtras = bool(obj, "hideExtras") ?: d.hideExtras,
        )
        if (params == d && !builtin)
            throw IllegalArgumentException("Ese estilo no cambia nada: declara al menos un parámetro distinto.")
        return StyleSpec(
            id = slug(name),
            name = name,
            author = root.optString("author").trim().ifEmpty { null },
            detail = root.optString("detail").trim().ifEmpty { null },
            params = params,
            builtin = builtin,
        )
    }

    // ---------------------------------------------------------------- pack

    private fun spec(name: String, detail: String, params: StyleParams) =
        StyleSpec(slug(name), name, "Vryex", detail, params, builtin = true)

    /** Pack de fábrica. Inspiración general de temas conocidos, parámetros propios. */
    val BUILTIN: List<StyleSpec> = listOf(
        spec(
            "Comfy", "Esquinas muy redondeadas, tarjetas suaves y más aire",
            StyleParams(corner = 28f, coverCorner = 18f, spacing = 1.25f, textScale = 1.03f,
                surfaceAlpha = 0.92f, glassAlpha = 0.82f, edgeAlpha = 0.18f, pillPlayer = true, rowHeight = 68f),
        ),
        spec(
            "Hazy", "Cristal translúcido reforzado con bordes luminosos",
            StyleParams(corner = 20f, coverCorner = 14f, spacing = 1.05f,
                surfaceAlpha = 0.55f, glassAlpha = 0.45f, edgeAlpha = 0.35f, pillPlayer = true, rowHeight = 60f),
        ),
        spec(
            "Fluent", "Superficies planas y esquinas medias, tipo Microsoft",
            StyleParams(corner = 8f, coverCorner = 6f, spacing = 1f,
                surfaceAlpha = 1f, glassAlpha = 0.96f, edgeAlpha = 0.08f, pillPlayer = false, rowHeight = 58f),
        ),
        spec(
            "Throwback", "Retro: esquinas casi rectas y texto denso",
            StyleParams(corner = 2f, coverCorner = 2f, spacing = 0.9f, textScale = 0.94f,
                surfaceAlpha = 1f, glassAlpha = 1f, edgeAlpha = 0.05f, pillPlayer = false, rowHeight = 52f),
        ),
        spec(
            "Minimal", "Compacto y sin adornos: fuera DJ y podcasts de Home",
            StyleParams(corner = 12f, coverCorner = 8f, spacing = 0.85f, textScale = 0.92f,
                surfaceAlpha = 0.85f, glassAlpha = 0.9f, edgeAlpha = 0.06f, pillPlayer = true,
                rowHeight = 48f, hideExtras = true),
        ),
    )
}
