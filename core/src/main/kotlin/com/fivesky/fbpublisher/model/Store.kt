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

    fun load(): List<Project> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<Project>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    fun save(projects: List<Project>) {
        dir.mkdirs()
        file.writeText(json.encodeToString(projects))
    }

    fun loadSettings(): AppSettings =
        runCatching { json.decodeFromString<AppSettings>(settingsFile.readText()) }.getOrDefault(AppSettings())

    fun saveSettings(settings: AppSettings) {
        dir.mkdirs()
        settingsFile.writeText(json.encodeToString(settings))
    }
}
