package com.music.spotui.ui.components

/** Pure decisions shared by the UI, transport and JVM tests. */
internal object StorySession {
    fun hash(id: String) = java.security.MessageDigest.getInstance("SHA-256")
        .digest(("sonet-stories:$id").toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    fun needsProof(force: Boolean, mine: Boolean, token: Boolean, linked: Boolean?) =
        force || !mine || !token || linked == false

    fun usable(owner: String?, active: String?, generation: Long, current: Long) =
        !owner.isNullOrBlank() && owner == active && generation == current

    fun fallback(verified: Boolean, proof: Boolean, status: Int) =
        verified && !proof && (status == 0 || status == 429 || status in 500..599)

    fun avatar(active: String?, photo: String?, owner: String?, stored: String?): String? {
        if (active.isNullOrBlank()) return null
        return photo?.takeIf { it.isNotBlank() } ?: stored?.takeIf { owner == active && it.isNotBlank() }
    }

    private val codes = setOf("spotify_forbidden", "invalid_spotify_token", "identity_mismatch", "proof_required",
        "rate_limited", "banned", "bad_request", "username_taken", "unauthorized", "stories_internal",
        "too_many_recipients", "bad_audience", "bad_song", "bad_cover", "bad_photo", "photo_too_big",
        "blocked", "bad_username", "not_found", "bad_emoji", "spotify_unavailable")
    private val unavailable = Regex("spotify_unavailable_([1-5][0-9]{2}|red|timeout|network|json|no_id|graphql|internal)")
    private val category = Regex("[1-5][0-9]{2}|timeout|network|json|no_id|no_grant|graphql|operation|skip|ok|missing|invalid")

    fun code(value: String) = value.takeIf { it in codes || unavailable.matches(it) } ?: "http_error"
    fun stage(value: String) = value.takeIf { category.matches(it) } ?: "-"
    fun diagnostic(status: Int, rawCode: String, revision: String?, read: (String) -> String): String {
        val rev = if (revision == "stories-35") "35" else "?"
        val retry = read("retry").toIntOrNull()?.takeIf { it in 0..999999999 }
        val stages = listOf("mint", "profile", "me", "cid", "ver").mapNotNull { field ->
            stage(read(field)).takeUnless { it == "-" }?.let { "$field=$it" }
        }
        return listOfNotNull("HTTP $status", code(rawCode), "srv=$rev", stages.joinToString(" ").ifBlank { null },
            retry?.let { "retry=${it}s" }).joinToString(" ")
    }
}
