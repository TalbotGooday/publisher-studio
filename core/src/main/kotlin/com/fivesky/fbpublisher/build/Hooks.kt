package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

object Hooks {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    fun parseHeaders(raw: String): List<Pair<String, String>> = raw.lines()
        .mapNotNull { line ->
            val i = line.indexOf(':')
            if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
        }
        .filter { it.first.isNotEmpty() }

    /** Values a body template can reference as `{name}`; also the default payload's fields. */
    fun values(project: Project, event: HookEvent, message: String, apk: File?): Map<String, String?> = mapOf(
        "event" to event.name.lowercase(),
        "project" to project.name,
        "task" to project.gradleTask,
        "appId" to project.firebaseAppId,
        "message" to message,
        "apk" to apk?.name,
        "timestamp" to Instant.now().toString(),
    )

    /** Default payload: every value as a JSON field (`apk` left out when there is none). */
    fun payload(values: Map<String, String?>): String = buildJsonObject {
        values.forEach { (k, v) -> if (v != null) put(k, v) }
    }.toString()

    /**
     * Fill `{name}` placeholders in [template] with JSON-escaped values (no surrounding quotes —
     * the template supplies them), then check the result parses, so a typo is reported, not sent.
     */
    fun render(template: String, values: Map<String, String?>): String {
        val out = Regex("""\{(\w+)}""").replace(template) { m ->
            if (m.groupValues[1] !in values) m.value
            else JsonPrimitive(values[m.groupValues[1]].orEmpty()).toString().removeSurrounding("\"")
        }
        Json.parseToJsonElement(out) // throws on invalid JSON
        return out
    }

    /** Scheme + host only: a URL can carry a secret (Telegram puts the bot token in the path). */
    private fun safe(url: String) = runCatching { URI(url.trim()).let { "${it.scheme}://${it.host}" } }.getOrDefault(str("hooks.invalid_url"))

    /**
     * Send every enabled hook for [event]. Never throws: a dead webhook must not fail the build.
     * Awaited (≤10 s per hook) so the CLI doesn't exit before the request leaves.
     */
    suspend fun fire(project: Project, event: HookEvent, message: String, apk: File?, onLine: (LogLine) -> Unit) = withContext(Dispatchers.IO) {
        val targets = project.hooks.filter { it.enabled && it.event == event && it.url.isNotBlank() }
        if (targets.isEmpty()) return@withContext
        val values = values(project, event, message, apk)
        for (hook in targets) {
            val result = runCatching {
                val body = if (hook.body.isBlank()) payload(values) else render(hook.body, values)
                val req = HttpRequest.newBuilder(URI(hook.url.trim()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .apply { parseHeaders(hook.headers).forEach { (k, v) -> header(k, v) } }
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build()
                http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode()
            }
            onLine(LogLine.Info(str("hooks.result", event.name.lowercase(), safe(hook.url), result.fold({ "HTTP $it" }, { str("hooks.error", it.message ?: it) }))))
        }
    }
}
