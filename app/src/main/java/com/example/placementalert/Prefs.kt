package com.example.placementalert

import android.content.Context
import java.io.File

/** Saves everything you set in the app (groups, keywords, sound) on the phone. */
object Prefs {

    private fun sp(c: Context) = c.getSharedPreferences("placement_prefs", Context.MODE_PRIVATE)

    private val DEFAULT_KEYWORDS = listOf(
        "forms.gle", "docs.google.com/forms", "form", "register", "registration",
        "deadline", "last date", "apply", "hiring", "drive", "shortlist"
    )

    private fun list(c: Context, key: String, default: List<String>): List<String> {
        val raw = sp(c).getString(key, null) ?: return default
        return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun save(c: Context, key: String, l: List<String>) {
        sp(c).edit().putString(key, l.joinToString("\n")).apply()
    }

    // ---- Watched WhatsApp groups ----
    fun groups(c: Context) = list(c, "groups", emptyList())

    fun addGroup(c: Context, name: String) {
        val l = groups(c)
        if (l.none { it.equals(name, true) }) save(c, "groups", l + name)
    }

    fun removeGroup(c: Context, name: String) = save(c, "groups", groups(c).filter { it != name })

    // ---- Keywords ----
    fun keywords(c: Context) = list(c, "keywords", DEFAULT_KEYWORDS)

    fun addKeyword(c: Context, word: String) {
        val l = keywords(c)
        if (l.none { it.equals(word, true) }) save(c, "keywords", l + word)
    }

    fun removeKeyword(c: Context, word: String) = save(c, "keywords", keywords(c).filter { it != word })

    // ---- Recently seen WhatsApp chats (so you can tap to add them) ----
    fun seen(c: Context) = list(c, "seen", emptyList())

    fun addSeen(c: Context, name: String) {
        val l = seen(c)
        if (l.firstOrNull() == name) return
        save(c, "seen", (listOf(name) + l.filter { it != name }).take(15))
    }

    // ---- Switches ----
    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun ringAll(c: Context) = sp(c).getBoolean("ring_all", false)
    fun setRingAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("ring_all", v).apply()

    // ---- Custom sound ----
    fun soundFile(c: Context) = File(c.filesDir, "alert_sound")
    fun soundName(c: Context): String? = sp(c).getString("sound_name", null)

    fun setSoundName(c: Context, name: String?) {
        sp(c).edit().putString("sound_name", name).apply()
    }
}