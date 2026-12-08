package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.i18n.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One App Distribution release, newest first in [Releases.list]. */
data class Release(
    val version: String,
    val build: String,
    /** RFC 3339, as Firebase returns it. */
    val createTime: String,
    val notes: String,
    val consoleUri: String,
) {
    /** [createTime] in the local time zone, for display. */
    val uploadedAt: String
        get() = runCatching { UPLOADED_AT.format(Instant.parse(createTime).atZone(ZoneId.systemDefault())) }.getOrDefault(createTime)
}

private val UPLOADED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** One page of [Releases.list]; [nextPageToken] is null on the last page. */
data class ReleasePage(val releases: List<Release>, val nextPageToken: String?)

/**
 * Releases already uploaded to an app. The firebase CLI has no command for this, so it calls the
 * REST API with the access token the CLI keeps after `firebase login`.
 */
object Releases {

    /** One page of releases, newest first; pass the previous page's [ReleasePage.nextPageToken] for the next one. */
    suspend fun list(appId: String, pageSize: Int = 5, pageToken: String? = null): Result<ReleasePage> = withContext(Dispatchers.IO) {
        val number = Groups.projectNumber(appId)
            ?: return@withContext Result.failure(IllegalArgumentException(str("releases.no_app_id")))
        runCatching {
            val token = accessToken() ?: run {
                // Any authenticated CLI call refreshes the stored token.
                // ponytail: relies on firebase-tools caching the token in its configstore; switch to
                // an own OAuth refresh if a future CLI stops doing that.
                Groups.list(appId)
                accessToken()
            } ?: error(str("releases.signed_out"))
            val req = HttpRequest.newBuilder(
                URI("https://firebaseappdistribution.googleapis.com/v1/projects/$number/apps/$appId/releases?pageSize=$pageSize" +
                    pageToken?.let { "&pageToken=" + URLEncoder.encode(it, Charsets.UTF_8) }.orEmpty()),
            ).header("Authorization", "Bearer $token").GET().build()
            val res = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString())
            if (res.statusCode() != 200) {
                val msg = runCatching {
                    Json.parseToJsonElement(res.body()).jsonObject["error"]!!.jsonObject["message"]!!.jsonPrimitive.content
                }.getOrNull()
                error(str("releases.http_error", res.statusCode()) + msg?.let { ": $it" }.orEmpty())
            }
            parse(res.body())
        }
    }

    fun parse(body: String): ReleasePage {
        val root = Json.parseToJsonElement(body).jsonObject
        val releases = root["releases"]?.jsonArray.orEmpty().map { el ->
            val o = el.jsonObject
            fun s(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()
            Release(
                version = s("displayVersion"),
                build = s("buildVersion"),
                createTime = s("createTime"),
                notes = (o["releaseNotes"] as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty(),
                consoleUri = s("firebaseConsoleUri"),
            )
        }
        val next = root["nextPageToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return ReleasePage(releases, next)
    }

    /** The firebase CLI's cached access token, or null when missing or about to expire. */
    private fun accessToken(): String? = runCatching {
        val base = System.getenv("XDG_CONFIG_HOME")?.let(::File) ?: File(System.getProperty("user.home"), ".config")
        val tokens = Json.parseToJsonElement(File(base, "configstore/firebase-tools.json").readText())
            .jsonObject["tokens"]!!.jsonObject
        val expiresAt = tokens["expires_at"]!!.jsonPrimitive.long
        tokens["access_token"]!!.jsonPrimitive.content.takeIf { expiresAt > System.currentTimeMillis() + 60_000 }
    }.getOrNull()
}
