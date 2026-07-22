package com.fivesky.fbpublisher.analyze

import com.fivesky.fbpublisher.model.Project
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Turns a dropped folder into one or more [Project] configurations by reading its
 * `google-services.json` — which holds the Firebase App ID (`mobilesdk_app_id`) and
 * package name for each Android app registered in the Firebase project.
 */
object ProjectAnalyzer {
    private val json = Json { ignoreUnknownKeys = true }

    private val skipDirs = setOf("build", ".git", ".gradle", ".idea", "node_modules", ".kotlin")

    data class Result(val projects: List<Project>, val messages: List<String>)

    fun analyze(folder: File): Result {
        if (!folder.isDirectory) {
            return Result(emptyList(), listOf("• ${folder.name}: not a folder, skipped"))
        }
        val messages = mutableListOf<String>()
        val name = folder.name

        val gs = findGoogleServices(folder)
        if (gs == null) {
            messages += "• $name: no google-services.json found — added with empty Firebase App ID"
            return Result(listOf(Project(name = name, path = folder.absolutePath)), messages)
        }
        messages += "• $name: using ${gs.relativeTo(folder).path}"

        val clients = parseClients(gs)
        if (clients.isEmpty()) {
            messages += "  no Android apps in google-services.json — added with empty App ID"
            return Result(listOf(Project(name = name, path = folder.absolutePath)), messages)
        }

        val flavors = detectFlavors(gs.parentFile)
        if (flavors.isNotEmpty()) messages += "  flavors: " + flavors.joinToString {
            it.name + (if (it.appId != null) " (${it.appId})" else "")
        }

        val projects = clients.mapIndexed { i, c ->
            val label = if (clients.size == 1) name else "$name (${c.packageName ?: "app${i + 1}"})"
            Project(
                name = label,
                path = folder.absolutePath,
                firebaseAppId = c.appId,
                flavors = flavors.map { it.name },
                flavorAppIds = flavors.mapNotNull { f -> f.appId?.let { f.name to it } }.toMap(),
                flavorGroups = flavors.mapNotNull { f -> f.groups?.let { f.name to it } }.toMap(),
            )
        }
        messages += "  detected ${clients.size} Firebase app(s): " + clients.joinToString { it.appId }
        return Result(projects, messages)
    }

    /** One product flavor plus any per-flavor Firebase App Distribution config. */
    data class FlavorInfo(val name: String, val appId: String?, val groups: String?) {
        override fun toString() = name
    }

    /** Public entry to (re)detect flavors for an existing project path. */
    fun flavorsForProject(projectRoot: File): List<FlavorInfo> {
        val moduleDir = findGoogleServices(projectRoot)?.parentFile
            ?: File(projectRoot, "app").takeIf { it.isDirectory }
            ?: projectRoot
        return detectFlavors(moduleDir)
    }

    /** Parse `android { productFlavors { ... } }` from the module's build.gradle[.kts]. */
    private fun detectFlavors(moduleDir: File): List<FlavorInfo> {
        val gradleFile = listOf("build.gradle.kts", "build.gradle")
            .map { File(moduleDir, it) }
            .firstOrNull { it.isFile } ?: return emptyList()
        val text = stripComments(gradleFile.readText())
        val block = extractBlock(text, "productFlavors") ?: return emptyList()

        return parseFlavorBlocks(block).map { (name, body) ->
            val fb = extractBlock(body, "firebaseAppDistribution")
            val appId = fb?.let { Regex("""appId\s*=?\s*["']([^"']+)["']""").find(it)?.groupValues?.get(1) }
            val groups = fb?.let { Regex("""groups\s*=?\s*["']([^"']+)["']""").find(it)?.groupValues?.get(1) }
            FlavorInfo(name, appId, groups)
        }
    }

    private val creators = setOf("create", "register", "maybeCreate", "getByName")
    private val nonFlavorIdents = creators + setOf("all", "configureEach")

    /**
     * Yield (flavorName, flavorBody) for each top-level flavor in a `productFlavors` block,
     * covering Groovy (`dev { … }`) and Kotlin DSL (`create("dev") { … }`).
     */
    private fun parseFlavorBlocks(block: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        val n = block.length
        var depth = 0
        while (i < n) {
            val c = block[i]
            when {
                c == '{' -> { depth++; i++ }
                c == '}' -> { depth--; i++ }
                depth == 0 && (c.isLetter() || c == '_') -> {
                    val start = i
                    while (i < n && (block[i].isLetterOrDigit() || block[i] == '_')) i++
                    val ident = block.substring(start, i)
                    var j = i
                    while (j < n && block[j].isWhitespace()) j++
                    when {
                        ident in creators && j < n && block[j] == '(' -> {
                            // Kotlin DSL: create("name") { ... }
                            val close = block.indexOf(')', j)
                            val nameMatch = if (close > 0) {
                                Regex("""["']([^"']+)["']""").find(block.substring(j, close + 1))
                            } else null
                            var k = if (close > 0) close + 1 else j
                            while (k < n && block[k].isWhitespace()) k++
                            if (nameMatch != null && k < n && block[k] == '{') {
                                val (body, end) = readBalanced(block, k)
                                out += nameMatch.groupValues[1] to body
                                i = end
                            }
                        }
                        ident !in nonFlavorIdents && j < n && block[j] == '{' -> {
                            // Groovy: name { ... }
                            val (body, end) = readBalanced(block, j)
                            out += ident to body
                            i = end
                        }
                    }
                }
                else -> i++
            }
        }
        return out
    }

    /** Content between the braces starting at [open], plus the index just past the close. */
    private fun readBalanced(s: String, open: Int): Pair<String, Int> {
        var depth = 0
        var i = open
        while (i < s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return s.substring(open + 1, i) to (i + 1) }
            }
            i++
        }
        return s.substring(open + 1) to s.length
    }

    /** Return the substring inside the first `{ }` following [keyword] (brace-balanced). */
    private fun extractBlock(text: String, keyword: String): String? {
        val kw = Regex("""\b$keyword\b""").find(text)?.range?.last ?: return null
        val open = text.indexOf('{', kw + 1)
        if (open < 0) return null
        var depth = 0
        var i = open
        while (i < text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return text.substring(open + 1, i) }
            }
            i++
        }
        return null
    }

    private fun stripComments(s: String): String {
        val noBlock = s.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        // strip line comments but keep `://` inside URLs
        return noBlock.lines().joinToString("\n") { it.replace(Regex("""(?<!:)//.*$"""), "") }
    }

    private data class Client(val appId: String, val packageName: String?)

    /** Prefer app/google-services.json, else the first one found within a shallow walk. */
    private fun findGoogleServices(root: File): File? {
        File(root, "app/google-services.json").takeIf { it.isFile }?.let { return it }
        return root.walkTopDown()
            .maxDepth(5)
            .onEnter { it == root || it.name !in skipDirs }
            .firstOrNull { it.isFile && it.name == "google-services.json" }
    }

    private fun parseClients(file: File): List<Client> = runCatching {
        val root = json.parseToJsonElement(file.readText()).jsonObject
        val clients = root["client"]?.jsonArray ?: return emptyList()
        clients.mapNotNull { el ->
            val ci = el.jsonObject["client_info"]?.jsonObject ?: return@mapNotNull null
            val appId = ci["mobilesdk_app_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val pkg = ci["android_client_info"]?.jsonObject
                ?.get("package_name")?.jsonPrimitive?.contentOrNull
            Client(appId, pkg)
        }
    }.getOrDefault(emptyList())
}
