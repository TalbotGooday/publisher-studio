package com.fivesky.fbpublisher.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Settings shared by the desktop app and the IDE plugin; [language] "" follows the system. */
@Serializable
data class AppSettings(
    val language: String = "",
    /** Logcat columns the user switched off (names of the app's LogcatColumn). */
    val logcatHidden: Set<String> = emptySet(),
    /** Logcat filters used lately, newest first. */
    val logcatFilters: List<String> = emptyList(),
)

/** Persists projects.json and settings.json under ~/.firebase-publisher. */
object Store {
    val dir: File = File(System.getProperty("user.home"), ".firebase-publisher")
    private val file = File(dir, "projects.json")
    private val settingsFile = File(dir, "settings.json")
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Project id → signing secret last read from or written to the keyring, to skip redundant writes and clear stale ones. */
    private val keyring = mutableMapOf<String, String>()

    fun load(): List<Project> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<Project>>(file.readText()) }
            .getOrDefault(emptyList())
            .map { p ->
                if (!p.signing.inKeyring) return@map p
                // Not found (locked, no keyring): keep whatever the JSON holds — the plain-text fallback of save().
                val secret = Keyring.get(p.id) ?: return@map p
                val (store, key) = runCatching { json.decodeFromString<List<String>>(secret) }.getOrNull() ?: return@map p
                keyring[p.id] = secret
                p.copy(signing = p.signing.copy(storePassword = store, keyPassword = key))
            }
    }

    fun save(projects: List<Project>) {
        val stored = projects.map { p ->
            val s = p.signing
            if (!s.inKeyring) return@map p
            val secret = json.encodeToString(listOf(s.storePassword, s.keyPassword))
            // Blank passwords never overwrite a keyring entry: they are what a failed lookup leaves behind.
            val blank = s.storePassword.isEmpty() && s.keyPassword.isEmpty()
            val ok = keyring[p.id] == secret || blank || Keyring.set(p.id, secret).also { if (it) keyring[p.id] = secret }
            // Keyring write failed: keep the passwords in the file rather than lose them.
            if (ok) p.copy(signing = s.copy(storePassword = "", keyPassword = "")) else p
        }
        val keep = stored.filter { it.signing.inKeyring }.map { it.id }.toSet()
        (keyring.keys - keep).forEach { Keyring.delete(it); keyring.remove(it) }
        dir.mkdirs()
        file.writeText(json.encodeToString(stored))
    }

    fun loadSettings(): AppSettings =
        runCatching { json.decodeFromString<AppSettings>(settingsFile.readText()) }.getOrDefault(AppSettings())

    fun saveSettings(settings: AppSettings) {
        dir.mkdirs()
        settingsFile.writeText(json.encodeToString(settings))
    }
}
