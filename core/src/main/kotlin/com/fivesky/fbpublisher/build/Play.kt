package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.playPackageName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublisher
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.util.Base64

/**
 * Google Play Developer API, authorized with the project's own service account key — so every
 * developer publishes to their own Play Console. Changes go through an "edit": nothing is visible
 * in Play until it is committed. The base URLs are parameters only for tests.
 */
class Play(
    private val api: String = "https://androidpublisher.googleapis.com",
    private val tokenUrl: String = "https://oauth2.googleapis.com/token",
) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()

    /** Tracks of the app, custom ones included. Succeeds only when the key really has access to the app. */
    suspend fun tracks(project: Project): Result<List<String>> = catching {
        withEdit(project) {
            call("GET", "$edit/tracks")["tracks"]?.jsonArray.orEmpty()
                .mapNotNull { it.jsonObject["track"]?.jsonPrimitive?.contentOrNull }
        }
    }

    /** Upload [aab] and release it to the project's track. Returns the bundle's versionCode. */
    suspend fun publish(project: Project, aab: File, draft: Boolean, onLine: (LogLine) -> Unit): Result<String> = catching {
        withEdit(project) {
            onLine(LogLine.Info("Uploading ${aab.name} (${aab.length() / 1_000_000} MB) to Google Play…"))
            val uploaded = call(
                "POST", "${edit.replaceFirst("$api/", "$api/upload/")}/bundles?uploadType=media",
                BodyPublishers.ofFile(aab.toPath()), "application/octet-stream", Duration.ofMinutes(30),
            )
            val versionCode = uploaded.text("versionCode") ?: error("no versionCode in the upload response")
            onLine(LogLine.Info("Uploaded version code $versionCode"))

            val track = project.playTrack.trim()
            val trackUrl = "$edit/tracks/${encode(track)}"
            // A draft must not disturb what users already get, so the live releases are sent back along with it.
            val live = if (!draft) emptyList() else call("GET", trackUrl)["releases"]?.jsonArray.orEmpty()
                .filter { it.jsonObject.text("status") != "draft" }
            val notes = project.playNotes.trim()
            val language = if (notes.isEmpty()) "" else call("GET", "$edit/details").text("defaultLanguage") ?: "en-US"
            call("PUT", trackUrl, json(releaseBody(track, versionCode, draft, notes, language, live)))

            currentCoroutineContext().ensureActive()
            // Past this point Cancel can't tell whether Play took the release, so let it finish.
            withContext(NonCancellable) { call("POST", "$edit:commit") }
            committed = true
            versionCode
        }
    }

    /** One open edit; [edit] is its URL. */
    private inner class Session(private val token: String, val edit: String) {
        var committed = false

        suspend fun call(
            method: String,
            url: String,
            body: BodyPublisher = BodyPublishers.noBody(),
            contentType: String = "application/json",
            timeout: Duration = Duration.ofMinutes(3),
        ): JsonObject = send(
            HttpRequest.newBuilder(URI(url)).timeout(timeout)
                .header("Authorization", "Bearer $token").header("Content-Type", contentType)
                .method(method, body).build(),
        )
    }

    private suspend fun <T> withEdit(project: Project, block: suspend Session.() -> T): T {
        val pkg = project.playPackageName
        require(Regex("""[A-Za-z]\w*(\.\w+)+""").matches(pkg)) { "set the app's package name (applicationId)" }
        val token = accessToken(project.playKeyPath)
        val edits = "$api/androidpublisher/v3/applications/$pkg/edits"
        val id = Session(token, edits).call("POST", edits, json(JsonObject(emptyMap()))).text("id") ?: error("no edit id in the response")
        val session = Session(token, "$edits/$id")
        try {
            return session.block()
        } finally {
            // An abandoned edit expires on its own; deleting it is just tidy.
            if (!session.committed) withContext(NonCancellable) { runCatching { session.call("DELETE", session.edit, timeout = Duration.ofSeconds(10)) } }
        }
    }

    private suspend fun accessToken(keyPath: String): String {
        require(keyPath.isNotBlank()) { "choose a service account JSON key" }
        val form = "grant_type=" + encode("urn:ietf:params:oauth:grant-type:jwt-bearer") + "&assertion=" + assertion(keyPath)
        val req = HttpRequest.newBuilder(URI(tokenUrl)).timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(BodyPublishers.ofString(form)).build()
        return send(req).text("access_token") ?: error("no access token in the response")
    }

    /** Signed JWT that Google exchanges for an access token. Errors never quote the key file's content. */
    private fun assertion(keyPath: String): String {
        val file = File(keyPath.trim().replaceFirst(Regex("^~(?=/)"), Regex.escapeReplacement(System.getProperty("user.home"))))
        require(file.isFile) { "key file not found: $file" }
        val (email, key) = runCatching {
            val root = Json.parseToJsonElement(file.readText()).jsonObject
            check(root.text("type") == "service_account")
            val der = root.text("private_key")!!.lines().filterNot { it.startsWith("-----") }.joinToString("") { it.trim() }
            root.text("client_email")!! to KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(der)))
        }.getOrElse { error("${file.name} is not a service account JSON key") }

        val now = System.currentTimeMillis() / 1000
        val claims = buildJsonObject {
            put("iss", email)
            put("scope", "https://www.googleapis.com/auth/androidpublisher")
            put("aud", tokenUrl)
            put("iat", now)
            put("exp", now + 3600)
        }
        val b64 = Base64.getUrlEncoder().withoutPadding()
        val unsigned = b64.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray()) + "." + b64.encodeToString(claims.toString().toByteArray())
        val signature = Signature.getInstance("SHA256withRSA").run { initSign(key); update(unsigned.toByteArray()); sign() }
        return unsigned + "." + b64.encodeToString(signature)
    }

    private suspend fun send(req: HttpRequest): JsonObject {
        val res = runInterruptible(Dispatchers.IO) { http.send(req, HttpResponse.BodyHandlers.ofString()) }
        val body = runCatching { Json.parseToJsonElement(res.body()).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        if (res.statusCode() in 200..299) return body
        // API errors are {"error":{"message":…}}, OAuth ones {"error":"…","error_description":"…"}.
        val message = (body["error"] as? JsonObject)?.text("message") ?: body.text("error_description")
        val hint = if (res.statusCode() == 404) " — the app must exist in Play Console, with its first bundle uploaded there by hand" else ""
        error("HTTP ${res.statusCode()}" + message?.let { ": $it" }.orEmpty() + hint)
    }

    companion object {
        /** Every app has these; `alpha` is closed testing, `beta` is open testing. */
        val DEFAULT_TRACKS = listOf("internal", "alpha", "beta", "production")
        const val MAX_NOTES = 500

        internal fun releaseBody(track: String, versionCode: String, draft: Boolean, notes: String, language: String, live: List<JsonElement>) = buildJsonObject {
            put("track", track)
            putJsonArray("releases") {
                addJsonObject {
                    putJsonArray("versionCodes") { add(versionCode) }
                    put("status", if (draft) "draft" else "completed")
                    if (notes.isNotEmpty()) putJsonArray("releaseNotes") {
                        addJsonObject { put("language", language); put("text", notes) }
                    }
                }
                live.forEach { add(it) }
            }
        }

        private fun json(body: JsonObject) = BodyPublishers.ofString(body.toString())
        private fun encode(s: String) = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")
        private fun JsonObject.text(key: String) = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

        private inline fun <T> catching(block: () -> T): Result<T> = try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
