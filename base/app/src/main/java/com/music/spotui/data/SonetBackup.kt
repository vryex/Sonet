/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup of everything Sonet keeps on the phone that is the user's own doing: settings,
 * the equalizer, the listening history, playlists of phone files, imported themes and
 * looks, the wallpaper and the radio favourites. One file the user keeps wherever they
 * like (Downloads, Drive, an SD card), so it survives uninstalling; it can also refresh
 * itself once a day into a file chosen once.
 *
 * Never in it: the Spotify session or any token, the downloaded songs themselves, or
 * installed extensions (code the user installs again from their sources). Restoring
 * replaces the settings it carries and leaves the session on the phone untouched.
 */
object SonetBackup {
    private const val FORMAT = "sonet-backup"
    private const val VERSION = 1
    private const val MANIFEST = "backup.json"
    private const val MAX_FILE_BYTES = 64L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024
    private const val MAX_ENTRIES = 500
    private const val AUTO_PREFS = "backup_auto"
    private const val AUTO_EVERY_MS = 24L * 60 * 60 * 1000

    /** Preference files that go in, each filtered by [allowedKey]. */
    private val PREF_FILES = listOf(
        "settings_prefs", "myspoti_prefs", "equalizer_prefs", "LosslessPref",
        "HiddenSongs", "RecentItems", "sponsorblock", "live_radio_prefs",
        "energy_settings", "library_order", "track_sort", "playlist_pickers",
        "local_folders", "new_releases", "sonet_stories",
    )

    /** Plain files in filesDir that go in, by name. */
    private val FILES = listOf(
        "listen_history.jsonl", "local_playlists.json", "radio_favorites.json",
        "wallpaper.img", "wallpaper.mp4",
    )

    /** Folders in filesDir whose .json files go in (imported themes and looks). */
    private val JSON_DIRS = listOf("themes", "looks")

    data class Summary(val createdAt: Long, val prefFiles: Int, val files: Int)

    fun suggestedFileName(now: Long = System.currentTimeMillis()): String =
        "sonet-respaldo-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(now)) + ".sonetbackup"

    /**
     * Whether a preference may travel in a backup. Sessions and secrets never do, whatever
     * file they sit in; Stories keeps only the user's choices, not its account or feed.
     */
    internal fun allowedKey(prefFile: String, key: String): Boolean {
        val k = key.lowercase()
        if (listOf("token", "cookie", "password", "secret", "credential").any { it in k }) return false
        return when (prefFile) {
            "myspoti_prefs" -> key !in setOf("LoggedIn", "CurrentAccountName")
            "sonet_stories" -> key == "translate_lyric" || key == "share_card_style" ||
                key.startsWith("audience.") || (key.startsWith("acct.") && key.endsWith(".customName"))
            else -> prefFile in PREF_FILES
        }
    }

    // ------------------------------------------------------------ export

    /** Writes the whole backup to [out] (a document the user picked). Blocking; call off the main thread. */
    fun export(context: Context, out: OutputStream): Summary {
        val prefs = PREF_FILES.associateWith { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all
                .filterKeys { allowedKey(name, it) }
        }.filterValues { it.isNotEmpty() }
        val manifest = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("appVersion", runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull() ?: "")
            .put("prefs", prefsToJson(prefs))
        var files = 0
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (rel in filePaths(context)) {
                val file = File(context.filesDir, rel)
                if (!file.isFile || file.length() > MAX_FILE_BYTES) continue
                zip.putNextEntry(ZipEntry("files/$rel"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                files++
            }
        }
        return Summary(manifest.optLong("createdAt"), prefs.size, files)
    }

    private fun filePaths(context: Context): List<String> {
        val paths = FILES.toMutableList()
        for (dir in JSON_DIRS) {
            File(context.filesDir, dir).listFiles { f -> f.isFile && f.extension == "json" }
                .orEmpty().forEach { paths += "$dir/${it.name}" }
        }
        return paths
    }

    // ------------------------------------------------------------ import

    /**
     * Restores a backup written by [export]. Settings it carries replace the phone's;
     * keys a backup never carries (the session, Stories' token) stay as they are.
     * Blocking; call off the main thread. The app should restart afterwards, so every
     * screen reads the restored values from a clean start.
     */
    fun import(context: Context, input: InputStream): Summary {
        val staging = File(context.cacheDir, "backup-restore").apply {
            deleteRecursively(); mkdirs()
        }
        try {
            return importStaged(context, readZip(input, staging))
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun importStaged(context: Context, entries: Map<String, File>): Summary {
        val manifestFile = entries[MANIFEST]
            ?: throw IllegalArgumentException("Ese archivo no es un respaldo de Sonet.")
        val manifestBytes = manifestFile.readBytes()
        val manifest = runCatching { JSONObject(String(manifestBytes, Charsets.UTF_8)) }
            .getOrElse { throw IllegalArgumentException("Ese archivo no es un respaldo de Sonet.") }
        if (manifest.optString("format") != FORMAT) {
            throw IllegalArgumentException("Ese archivo no es un respaldo de Sonet.")
        }
        if (manifest.optInt("version", 0) > VERSION) {
            throw IllegalArgumentException("Ese respaldo es de una Sonet más nueva. Actualiza la app primero.")
        }
        val prefs = prefsFromJson(manifest.optJSONObject("prefs") ?: JSONObject())
        for ((name, values) in prefs) {
            if (name !in PREF_FILES) continue
            val shared = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            // What a backup never carries survives the restore: the session above all.
            val kept = shared.all.filterKeys { !allowedKey(name, it) }
            val editor = shared.edit().clear()
            kept.forEach { (k, v) -> putValue(editor, k, v) }
            values.filterKeys { allowedKey(name, it) }
                .forEach { (k, v) -> putValue(editor, k, v) }
            editor.commit()
        }
        var files = 0
        // Imported themes and looks are replaced as a set, so one deleted since the
        // backup does not come back by being left behind.
        for (dir in JSON_DIRS) {
            if (entries.keys.none { it.startsWith("files/$dir/") }) continue
            File(context.filesDir, dir).listFiles { f -> f.isFile && f.extension == "json" }
                .orEmpty().forEach { it.delete() }
        }
        for ((entry, staged) in entries) {
            if (!entry.startsWith("files/")) continue
            val rel = entry.removePrefix("files/")
            if (!allowedPath(rel)) continue
            val dest = File(context.filesDir, rel)
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, dest.name + ".restore-tmp")
            staged.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(dest)) {
                tmp.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
                tmp.delete()
            }
            files++
        }
        // One wallpaper at a time: restoring the image drops a video kept since, and back.
        if ("files/wallpaper.img" in entries) File(context.filesDir, "wallpaper.mp4").delete()
        if ("files/wallpaper.mp4" in entries) File(context.filesDir, "wallpaper.img").delete()
        return Summary(manifest.optLong("createdAt"), prefs.size, files)
    }

    /** Only the paths [export] writes may be restored; nothing else in the zip is touched. */
    internal fun allowedPath(rel: String): Boolean =
        rel in FILES || JSON_DIRS.any { dir ->
            rel.startsWith("$dir/") && rel.removePrefix("$dir/").let {
                it.endsWith(".json") && '/' !in it && '\\' !in it && it != ".json"
            }
        }

    /** Unzips into [staging] (never memory: a wallpaper video can be tens of MB), caps enforced. */
    private fun readZip(input: InputStream, staging: File): Map<String, File> {
        val entries = LinkedHashMap<String, File>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                if (entries.size >= MAX_ENTRIES) {
                    throw IllegalArgumentException("Ese respaldo trae demasiados archivos.")
                }
                val staged = File(staging, entries.size.toString())
                var size = 0L
                staged.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        size += read
                        if (size > MAX_FILE_BYTES) {
                            throw IllegalArgumentException("Ese respaldo trae un archivo demasiado grande.")
                        }
                        out.write(buffer, 0, read)
                    }
                }
                total += size
                if (total > MAX_TOTAL_BYTES) {
                    throw IllegalArgumentException("Ese respaldo es demasiado grande.")
                }
                entries[entry.name] = staged
                zip.closeEntry()
            }
        }
        return entries
    }

    // ------------------------------------------------------------ preference values

    internal fun prefsToJson(prefs: Map<String, Map<String, Any?>>): JSONObject {
        val root = JSONObject()
        for ((file, values) in prefs) {
            val obj = JSONObject()
            for ((key, value) in values) {
                val typed = when (value) {
                    is Boolean -> JSONObject().put("t", "b").put("v", value)
                    is Int -> JSONObject().put("t", "i").put("v", value)
                    is Long -> JSONObject().put("t", "l").put("v", value)
                    is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
                    is String -> JSONObject().put("t", "s").put("v", value)
                    is Set<*> -> JSONObject().put("t", "ss")
                        .put("v", JSONArray(value.filterIsInstance<String>()))
                    else -> null
                }
                if (typed != null) obj.put(key, typed)
            }
            root.put(file, obj)
        }
        return root
    }

    internal fun prefsFromJson(root: JSONObject): Map<String, Map<String, Any>> {
        val prefs = LinkedHashMap<String, Map<String, Any>>()
        for (file in root.keys()) {
            val obj = root.optJSONObject(file) ?: continue
            val values = LinkedHashMap<String, Any>()
            for (key in obj.keys()) {
                val typed = obj.optJSONObject(key) ?: continue
                val value: Any? = when (typed.optString("t")) {
                    "b" -> typed.optBoolean("v")
                    "i" -> typed.optInt("v")
                    "l" -> typed.optLong("v")
                    "f" -> typed.optDouble("v").toFloat()
                    "s" -> typed.optString("v")
                    "ss" -> typed.optJSONArray("v")?.let { arr ->
                        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet()
                    }
                    else -> null
                }
                if (value != null) values[key] = value
            }
            prefs[file] = values
        }
        return prefs
    }

    private fun putValue(editor: SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }

    // ------------------------------------------------------------ automatic backup

    private fun autoPrefs(context: Context) =
        context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE)

    /** The document the automatic backup refreshes, or null while it is off. */
    fun autoUri(context: Context): Uri? =
        autoPrefs(context).getString("uri", null)?.let { Uri.parse(it) }

    fun autoLastAt(context: Context): Long = autoPrefs(context).getLong("last", 0L)

    fun setAuto(context: Context, uri: Uri) {
        autoPrefs(context).edit().putString("uri", uri.toString()).apply()
    }

    fun clearAuto(context: Context) {
        autoUri(context)?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        autoPrefs(context).edit().clear().apply()
    }

    /** Writes the automatic backup now and remembers when. Blocking; call off the main thread. */
    fun writeAuto(context: Context): Boolean {
        val uri = autoUri(context) ?: return false
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { export(context, it) }
                ?: error("no stream")
        }.isSuccess
        if (ok) autoPrefs(context).edit().putLong("last", System.currentTimeMillis()).apply()
        return ok
    }

    /** At launch: refresh the automatic backup when a day has passed since the last one. */
    fun maybeAutoBackup(context: Context) {
        if (autoUri(context) == null) return
        if (System.currentTimeMillis() - autoLastAt(context) < AUTO_EVERY_MS) return
        writeAuto(context)
    }
}
