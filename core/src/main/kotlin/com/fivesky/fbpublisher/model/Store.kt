package com.fivesky.fbpublisher.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Persists the project list as JSON under ~/.firebase-publisher/projects.json. */
object Store {
    val dir: File = File(System.getProperty("user.home"), ".firebase-publisher")
    private val file = File(dir, "projects.json")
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
}
