package com.music.spotui.data.preferences

/*
 * Temas de Sonet, estilo Spicetify: un theme.json con esquemas de colores
 * (acento, fondo, tarjetas, texto y texto atenuado) que se instala desde un
 * archivo o un link https y se aplica en los dos looks. El tema por defecto
 * es el aspecto de siempre de Sonet. Formato documentado en docs/THEMES.md.
 */

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Los colores de un esquema, como ARGB. Todos opcionales salvo el acento. */
data class ThemeColors(
    val accent: Int,
    val background: Int? = null,
    val surface: Int? = null,
    val text: Int? = null,
    val muted: Int? = null,
)

/** Un tema: nombre, autor y sus esquemas de colores por nombre. */
data class ThemeSpec(
    val id: String,
    val name: String,
    val author: String?,
    val schemes: Map<String, ThemeColors>,
    val builtin: Boolean = false,
)

object ThemePref {
    private const val PREF = "settings_prefs"
    private const val KEY_ID = "theme_id"
    private const val KEY_SCHEME = "theme_scheme"
    private const val MAX_BYTES = 256 * 1024

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.filesDir, "themes").apply { mkdirs() }

    /** Temas instalados por el usuario (sin contar el pack de fábrica). */
    var installed by mutableStateOf<List<ThemeSpec>>(emptyList())
        private set

    /** Id del tema elegido, null = tema por defecto de Sonet. */
    var selectedId by mutableStateOf<String?>(null)
        private set

    /** Esquema elegido dentro del tema. */
    var selectedScheme by mutableStateOf<String?>(null)
        private set

    private var loaded = false

    /** Carga temas instalados y selección (una vez, al primer uso). */
    fun load(c: Context) {
        if (loaded) return
        loaded = true
        installed = dir(c).listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { parse(f.readText(), builtin = false) }.getOrNull() }
            .sortedBy { it.name.lowercase() }
        selectedId = prefs(c).getString(KEY_ID, null)
        selectedScheme = prefs(c).getString(KEY_SCHEME, null)
        if (current == null) { selectedId = null; selectedScheme = null }
    }

    /** Todos los temas elegibles: pack de fábrica primero, luego instalados. */
    val all: List<ThemeSpec> get() = BUILTIN + installed

    /** El tema elegido, o null si es el por defecto. */
    val current: ThemeSpec? get() = all.firstOrNull { it.id == selectedId }

    /** Los colores que se aplican ahora, o null con el tema por defecto. */
    val colors: ThemeColors? get() = current?.let { it.schemes[selectedScheme] ?: it.schemes.values.firstOrNull() }

    fun color(key: String): Color? =
        // «Colores según mi fondo» manda sobre el tema mientras esté encendido;
        // al apagarlo vuelve el tema elegido (ver DynamicColorPref).
        DynamicColorPref.palette()?.let {
            when (key) {
                "accent" -> it.accent
                "background" -> it.background
                "surface" -> it.surface
                "text" -> it.text
                "muted" -> it.muted
                else -> null
            }
        }?.let { Color(it) } ?: colors?.let {
        when (key) {
            "accent" -> it.accent
            "background" -> it.background
            "surface" -> it.surface
            "text" -> it.text
            "muted" -> it.muted
            else -> null
        }
    }?.let { Color(it) }

    /** Elige tema y esquema (null = volver al por defecto). */
    fun select(c: Context, id: String?, scheme: String?) {
        selectedId = id
        selectedScheme = scheme
        prefs(c).edit().apply {
            if (id == null) { remove(KEY_ID); remove(KEY_SCHEME) }
            else { putString(KEY_ID, id); putString(KEY_SCHEME, scheme) }
        }.apply()
        runCatching { com.music.spotui.widget.NowPlayingWidget.refresh(c) }
    }

    /**
     * Instala un tema desde su JSON. Devuelve el tema o lanza
     * [IllegalArgumentException] con el motivo en español.
     */
    fun install(c: Context, json: String): ThemeSpec {
        val spec = parse(json, builtin = false)
        if (BUILTIN.any { it.id == spec.id }) throw IllegalArgumentException("Ese tema ya viene incluido en Sonet.")
        File(dir(c), "${spec.id}.json").writeText(json)
        installed = (installed.filter { it.id != spec.id } + spec).sortedBy { it.name.lowercase() }
        return spec
    }

    /** Instala desde un archivo elegido en el teléfono. */
    fun installFile(c: Context, uri: Uri): ThemeSpec {
        val text = c.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            if (bytes.size > MAX_BYTES) throw IllegalArgumentException("El archivo es demasiado grande para ser un tema.")
            bytes.toString(Charsets.UTF_8)
        } ?: throw IllegalArgumentException("No se pudo leer el archivo.")
        return install(c, text)
    }

    /** Instala desde un link https (se llama fuera del hilo principal). */
    fun installLink(c: Context, link: String): ThemeSpec {
        val url = runCatching { URL(link.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("Ese link no es válido.")
        if (url.protocol != "https") throw IllegalArgumentException("Solo se aceptan links https.")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode !in 200..299)
                throw IllegalArgumentException("El link respondió ${conn.responseCode}, no se pudo bajar el tema.")
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_BYTES) throw IllegalArgumentException("El archivo es demasiado grande para ser un tema.")
            return install(c, bytes.toString(Charsets.UTF_8))
        } finally {
            conn.disconnect()
        }
    }

    /** Borra un tema instalado; si era el elegido, vuelve al por defecto. */
    fun delete(c: Context, id: String) {
        File(dir(c), "$id.json").delete()
        installed = installed.filter { it.id != id }
        if (selectedId == id) select(c, null, null)
    }

    // ---------------------------------------------------------------- formato

    private val ALIASES = mapOf(
        "accent" to "accent", "button" to "accent",
        "background" to "background", "page" to "background", "base" to "background",
        "surface" to "surface", "card" to "surface", "cards" to "surface",
        "text" to "text",
        "muted" to "muted", "subtext" to "muted", "subdued" to "muted",
    )

    private val HEX = Regex("^#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    /** `#RRGGBB` o `#AARRGGBB` como ARGB, o null. */
    fun argb(text: String): Int? {
        val m = HEX.matchEntire(text.trim()) ?: return null
        val v = m.groupValues[1].toLong(16)
        return (if (m.groupValues[1].length == 6) v or 0xFF000000 else v).toInt()
    }

    private fun luminance(argb: Int): Double {
        fun ch(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    private fun slug(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "tema" }

    private fun parseScheme(obj: JSONObject, schemeName: String): ThemeColors {
        val found = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val key = ALIASES[k.lowercase()] ?: continue
            val raw = obj.optString(k)
            val c = argb(raw)
                ?: throw IllegalArgumentException("Color \"$k\" no válido en el esquema \"$schemeName\": usa un color como #F8027D.")
            found[key] = c
        }
        val accent = found["accent"]
            ?: throw IllegalArgumentException("Al esquema \"$schemeName\" le falta el color \"accent\".")
        found["background"]?.let {
            if ((it ushr 24) != 0xFF) throw IllegalArgumentException("El fondo del esquema \"$schemeName\" debe ser opaco.")
            if (luminance(it) > 0.25)
                throw IllegalArgumentException("El fondo del esquema \"$schemeName\" es demasiado claro: Sonet usa temas oscuros.")
        }
        return ThemeColors(accent, found["background"], found["surface"], found["text"], found["muted"])
    }

    /**
     * Lee un theme.json: `{ "name": ..., "author": ..., "schemes": { "Mocha": {...} } }`,
     * o con un solo esquema en `"colors": {...}` o los colores sueltos arriba.
     */
    fun parse(json: String, builtin: Boolean): ThemeSpec {
        val root = runCatching { JSONObject(json) }.getOrNull()
            ?: throw IllegalArgumentException("Eso no es un theme.json válido.")
        val name = root.optString("name").trim()
        if (name.isEmpty()) throw IllegalArgumentException("Al tema le falta el nombre (\"name\").")
        val schemes = LinkedHashMap<String, ThemeColors>()
        val schemesObj = root.optJSONObject("schemes")
        when {
            schemesObj != null -> {
                val keys = schemesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val obj = schemesObj.optJSONObject(k)
                        ?: throw IllegalArgumentException("El esquema \"$k\" no es un objeto de colores.")
                    schemes[k] = parseScheme(obj, k)
                }
            }
            root.optJSONObject("colors") != null ->
                schemes[name] = parseScheme(root.getJSONObject("colors"), name)
            else -> schemes[name] = parseScheme(root, name)
        }
        if (schemes.isEmpty()) throw IllegalArgumentException("El tema no trae ningún esquema de colores.")
        return ThemeSpec(
            id = slug(name),
            name = name,
            author = root.optString("author").trim().ifEmpty { null },
            schemes = schemes,
            builtin = builtin,
        )
    }

    // ---------------------------------------------------------------- pack

    private fun spec(name: String, author: String, vararg schemes: Pair<String, ThemeColors>) =
        ThemeSpec(slug(name), name, author, linkedMapOf(*schemes), builtin = true)

    private fun colors(accent: String, background: String, surface: String, text: String, muted: String) =
        ThemeColors(argb(accent)!!, argb(background), argb(surface), argb(text), argb(muted))

    /** Pack de fábrica. Paletas de sus proyectos, créditos en THIRD_PARTY_NOTICES.md. */
    val BUILTIN: List<ThemeSpec> = listOf(
        spec("Sonet Rosa", "Vryex",
            "Rosa" to colors("#F8027D", "#000000", "#1C1016", "#FFFFFF", "#C9A7B8")),
        spec("Catppuccin", "Catppuccin",
            "Mocha" to colors("#CBA6F7", "#1E1E2E", "#313244", "#CDD6F4", "#A6ADC8"),
            "Macchiato" to colors("#C6A0F6", "#24273A", "#363A4F", "#CAD3F5", "#A5ADCB"),
            "Frappé" to colors("#CA9EE6", "#303446", "#414559", "#C6D0F5", "#A5ADCE")),
        spec("Rosé Pine", "Rosé Pine",
            "Main" to colors("#EBBCBA", "#191724", "#1F1D2E", "#E0DEF4", "#908CAA"),
            "Moon" to colors("#C4A7E7", "#232136", "#2A273F", "#E0DEF4", "#908CAA")),
        spec("Dracula", "Dracula Theme",
            "Dracula" to colors("#BD93F9", "#282A36", "#44475A", "#F8F8F2", "#9AA3C7")),
        spec("Nord", "Arctic Ice Studio",
            "Polar Night" to colors("#88C0D0", "#2E3440", "#3B4252", "#ECEFF4", "#AEB8C6")),
        spec("Gruvbox", "Pavel Pertsev",
            "Dark" to colors("#FABD2F", "#282828", "#3C3836", "#EBDBB2", "#A89984")),
        spec("Tokyo Night", "enkia",
            "Night" to colors("#7AA2F7", "#1A1B26", "#24283B", "#C0CAF5", "#8B93B8"),
            "Storm" to colors("#7AA2F7", "#24283B", "#292E42", "#C0CAF5", "#8B93B8")),
    )
}
