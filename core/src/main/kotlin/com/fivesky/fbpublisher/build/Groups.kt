package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** One App Distribution tester group. [alias] is what `--groups` expects. */
data class TesterGroup(val alias: String, val displayName: String, val testerCount: Int)

/**
 * Tester groups live in the Firebase console, not in the build file, so the only fresh source is
 * the CLI. `--project` accepts the project number, which the App ID already carries
 * (`1:<projectNumber>:android:…`) — no extra configuration needed.
 */
object Groups {

    fun projectNumber(appId: String): String? =
        appId.split(':').getOrNull(1)?.takeIf { it.isNotBlank() }

    /** Split a stored `firebaseGroups` string into aliases. */
    fun parse(groups: String): List<String> =
        groups.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Toggle [alias] in a stored `firebaseGroups` string, keeping the existing order. */
    fun toggle(groups: String, alias: String): String {
        val current = parse(groups)
        val next = if (alias in current) current - alias else current + alias
        return next.joinToString(",")
    }

    /** Fetch the groups of the Firebase project [appId] belongs to. */
    suspend fun list(appId: String): Result<List<TesterGroup>> = withContext(Dispatchers.IO) {
        val number = projectNumber(appId)
            ?: return@withContext Result.failure(IllegalArgumentException(str("groups.no_app_id")))
        runCatching {
            val pb = ProcessBuilder(
                Runner.firebaseBinary(), "appdistribution:groups:list",
                "--project", number, "--json",
            ).redirectError(ProcessBuilder.Redirect.DISCARD) // progress spinner; errors come back in the JSON
            Runner.nodeBinDir()?.let { dir ->
                pb.environment().compute("PATH") { _, old -> dir + File.pathSeparator + (old ?: "") }
            }
            val process = pb.start()
            val out = process.inputStream.bufferedReader().readText()
            process.waitFor()
            val root = Json.parseToJsonElement(out).jsonObject
            if (root["status"]?.jsonPrimitive?.contentOrNull != "success") {
                error(root["error"]?.jsonPrimitive?.contentOrNull ?: str("groups.cli_error"))
            }
            root["result"]?.jsonObject?.get("groups")?.jsonArray.orEmpty().map { el ->
                val o = el.jsonObject
                val name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                TesterGroup(
                    alias = name.substringAfterLast('/'),
                    displayName = o["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    testerCount = o["testerCount"]?.jsonPrimitive?.int ?: 0,
                )
            }
        }
    }

    /** Convenience for callers holding a [Project]. */
    suspend fun list(project: Project): Result<List<TesterGroup>> = list(project.firebaseAppId)
}
