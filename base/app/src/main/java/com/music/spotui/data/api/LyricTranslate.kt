package com.music.spotui.data.api

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.net.URL
import java.net.URLEncoder

/**
 * Translates lyric lines through Google's public endpoint (no key, no account), in batches:
 * the whole song goes in as few requests as its length allows, never line by line. Results
 * are cached by song and target language, in memory and on disk, so reopening a song (or the
 * app) does not ask again. A failure returns null and the lyrics simply stay untranslated.
 */
object LyricTranslate {
    private const val TAG = "LyricTranslate"

    data class Result(val lines: List<String>, val sourceLanguage: String?)

    fun detectLanguage(lines: List<String>, targetLang: String): String? {
        val sample = lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "♪" }
            .take(3)
            .joinToString("\n")
        if (sample.isBlank()) return null
        return translateText(sample, targetLang)?.sourceLanguage
    }

    fun translateLines(lines: List<String>, targetLang: String): Result? {
        if (lines.isEmpty()) return Result(emptyList(), null)
        cacheKey(lines, targetLang)?.let { key ->
            synchronized(memoryCache) { memoryCache[key] }?.let { return it }
            readDiskCache(key)?.let { cached ->
                synchronized(memoryCache) { memoryCache[key] = cached }
                return cached
            }
        }

        val idx = ArrayList<Int>()
        val payload = ArrayList<String>()
        lines.forEachIndexed { i, line ->
            val t = line.trim()
            if (t.isNotEmpty() && t != "♪") {
                idx.add(i)
                payload.add(t)
            }
        }
        if (payload.isEmpty()) return Result(lines.map { "" }, null)

        // Batches bounded by lines and by characters: one request for an ordinary song,
        // a few for a very long one (the endpoint takes the text in the URL).
        val parts = ArrayList<String>(payload.size)
        var sourceLanguage: String? = null
        var from = 0
        while (from < payload.size) {
            var until = from
            var chars = 0
            while (until < payload.size && until - from < MAX_BATCH_LINES &&
                chars + payload[until].length + 1 <= MAX_BATCH_CHARS
            ) {
                chars += payload[until].length + 1
                until++
            }
            if (until == from) until = from + 1
            val batch = payload.subList(from, until)
            val translated = translateText(batch.joinToString("\n"), targetLang) ?: return null
            if (sourceLanguage == null) sourceLanguage = translated.sourceLanguage
            val split = translated.text.split("\n")
            batch.forEachIndexed { j, original -> parts.add(split.getOrElse(j) { original }.trim()) }
            from = until
        }
        val out = MutableList(lines.size) { "" }
        idx.forEachIndexed { j, lineIdx -> out[lineIdx] = parts[j] }
        val result = Result(out, sourceLanguage)
        cacheKey(lines, targetLang)?.let { key ->
            synchronized(memoryCache) { memoryCache[key] = result }
            writeDiskCache(key, result)
        }
        return result
    }

    private const val MAX_BATCH_LINES = 40
    private const val MAX_BATCH_CHARS = 3_500
    private const val MEMORY_CACHE_SIZE = 32
    private const val DISK_CACHE_FILES = 64

    /** The last songs translated this session, by [cacheKey]; eldest out first. */
    private val memoryCache = object : LinkedHashMap<String, Result>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Result>): Boolean =
            size > MEMORY_CACHE_SIZE
    }

    /** One song in one language: the target tag and every line, hashed. */
    private fun cacheKey(lines: List<String>, targetLang: String): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((translatorTag(targetLang) + "\n" + lines.joinToString("\n")).toByteArray(Charsets.UTF_8))
        digest.joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun cacheFile(key: String): File =
        File(File(com.music.spotui.di.Graph.app.cacheDir, "lyric-translations"), "$key.json")

    private fun readDiskCache(key: String): Result? = runCatching {
        val file = cacheFile(key)
        if (!file.isFile) return null
        val root = JSONObject(file.readText())
        val arr = root.getJSONArray("lines")
        Result(List(arr.length()) { arr.optString(it) }, root.optString("source").ifBlank { null })
    }.getOrNull()

    private fun writeDiskCache(key: String, result: Result) {
        runCatching {
            val file = cacheFile(key)
            file.parentFile?.mkdirs()
            val root = JSONObject()
                .put("source", result.sourceLanguage ?: "")
                .put("lines", JSONArray(result.lines))
            file.writeText(root.toString())
            // Keep only the newest songs; the rest can be asked for again.
            file.parentFile?.listFiles()?.sortedByDescending { it.lastModified() }
                ?.drop(DISK_CACHE_FILES)?.forEach { it.delete() }
        }
    }

    private data class Response(val text: String, val sourceLanguage: String?)

    /**
     * The target as the translator names it: the app's languages carry regions ("pt-BR", "fr-CA",
     * "zh-TW") it mostly does not take; only Chinese and Portuguese keep theirs.
     */
    internal fun translatorTag(tag: String): String {
        val t = tag.replace('_', '-')
        val lang = t.substringBefore('-').lowercase()
        val region = t.substringAfter('-', "").uppercase()
        return when (lang) {
            "zh" -> if (region == "TW" || region == "HK" || region == "HANT") "zh-TW" else "zh-CN"
            "pt" -> if (region == "PT") "pt-PT" else "pt"
            "in" -> "id"
            else -> lang
        }
    }

    private fun translateText(text: String, targetLang: String): Response? = runCatching {
        com.music.spotui.data.DataSaver.check()
        val q = URLEncoder.encode(text, "UTF-8")
        val tl = URLEncoder.encode(translatorTag(targetLang), "UTF-8")
        val conn = (URL(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$q"
        ).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val responseBody = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONArray(responseBody)
            val chunks = root.optJSONArray(0)
                ?: return null
            val translated = buildString {
                for (i in 0 until chunks.length()) {
                    val piece = chunks.optJSONArray(i)?.optString(0) ?: continue
                    append(piece)
                }
            }.ifBlank { return null }
            Response(translated, root.optString(2).ifBlank { null })
        } finally {
            conn.disconnect()
        }
    }.getOrElse {
        Log.e(TAG, "translate failed", it)
        null
    }
}
