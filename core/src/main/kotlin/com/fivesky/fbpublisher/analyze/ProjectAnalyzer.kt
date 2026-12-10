package com.fivesky.fbpublisher.analyze

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.Signing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Properties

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
            return Result(emptyList(), listOf(str("analyze.not_folder", folder.name)))
        }
        val messages = mutableListOf<String>()
        val name = folder.name

        val gsFiles = findAllGoogleServices(folder)
        if (gsFiles.isEmpty()) {
            messages += str("analyze.no_json", name)
            return Result(listOf(Project(name = name, path = folder.absolutePath)), messages)
        }
        messages += str("analyze.using", name, gsFiles.joinToString { it.relativeTo(folder).path })

        val clients = gsFiles.flatMap(::parseClients).distinctBy { it.appId }
        if (clients.isEmpty()) {
            messages += "  " + str("analyze.no_apps")
            return Result(listOf(Project(name = name, path = folder.absolutePath)), messages)
        }

        val flavors = flavorsOf(gsFiles)
        if (flavors.isNotEmpty()) messages += "  " + str("analyze.flavors", flavors.joinToString { it.name + (if (it.appId != null) " (${it.appId})" else "") })

        // One project per folder; the Firebase apps become a picker inside it.
        val project = Project(
            name = name,
            path = folder.absolutePath,
            firebaseAppId = clients.first().appId,
            firebaseApps = clients.mapIndexed { i, c -> (c.packageName ?: "app${i + 1}") to c.appId }.toMap(),
            flavors = flavors.map { it.name },
            flavorAppIds = flavors.mapNotNull { f -> f.appId?.let { f.name to it } }.toMap(),
            flavorGroups = flavors.mapNotNull { f -> f.groups?.let { f.name to it } }.toMap(),
            flavorPackages = flavors.mapNotNull { f -> f.packageName?.let { f.name to it } }.toMap(),
        )
        messages += "  " + str("analyze.detected", clients.size, clients.joinToString { it.packageName ?: it.appId })
        return Result(listOf(project), messages)
    }

    /** One product flavor plus any per-flavor Firebase App Distribution config. */
    data class FlavorInfo(val name: String, val appId: String?, val groups: String?, val packageName: String? = null) {
        override fun toString() = name
    }

    /**
     * Re-read flavors and Firebase apps for a stored project, keeping its name and other settings.
     * The selected App ID survives when it is still one of the apps (or there are none to pick from).
     */
    fun refresh(p: Project): Project {
        val root = File(p.path)
        val fl = flavorsForProject(root)
        val apps = findAllGoogleServices(root).flatMap(::parseClients).distinctBy { it.appId }
            .mapIndexed { i, c -> (c.packageName ?: "app${i + 1}") to c.appId }.toMap()
        return p.copy(
            flavors = fl.map { it.name },
            flavorAppIds = fl.mapNotNull { f -> f.appId?.let { f.name to it } }.toMap(),
            flavorGroups = fl.mapNotNull { f -> f.groups?.let { f.name to it } }.toMap(),
            flavorPackages = fl.mapNotNull { f -> f.packageName?.let { f.name to it } }.toMap(),
            firebaseApps = apps,
            firebaseAppId = p.firebaseAppId.takeIf { it.isNotBlank() && (apps.isEmpty() || it in apps.values) }
                ?: apps.values.firstOrNull().orEmpty(),
        )
    }

    /** Public entry to (re)detect flavors for an existing project path. */
    fun flavorsForProject(projectRoot: File): List<FlavorInfo> {
        val gsFiles = findAllGoogleServices(projectRoot)
        if (gsFiles.isNotEmpty()) return flavorsOf(gsFiles)
        return detectFlavors(File(projectRoot, "app").takeIf { it.isDirectory } ?: projectRoot)
    }

    /**
     * Union of flavors across every module holding a google-services.json (e.g. us/app + eu/app).
     * A per-flavor file (app/src/free/google-services.json) counts for the module above it.
     */
    private fun flavorsOf(gsFiles: List<File>): List<FlavorInfo> =
        gsFiles.mapNotNull { moduleOf(it.parentFile) }.distinct().flatMap(::detectFlavors).distinctBy { it.name }

    private fun moduleOf(dir: File?): File? = generateSequence(dir) { it.parentFile }.take(4)
        .firstOrNull { d -> listOf("build.gradle.kts", "build.gradle").any { File(d, it).isFile } }

    /** Parse `android { productFlavors { ... } }` from the module's build.gradle[.kts]. */
    private fun detectFlavors(moduleDir: File): List<FlavorInfo> {
        val gradleFile = listOf("build.gradle.kts", "build.gradle")
            .map { File(moduleDir, it) }
            .firstOrNull { it.isFile } ?: return emptyList()
        val text = stripComments(gradleFile.readText())
        val block = extractBlock(text, "productFlavors") ?: return emptyList()
        // applicationId falls back to namespace when defaultConfig doesn't set one.
        val baseId = extractBlock(text, "defaultConfig")?.let { stringProp(it, "applicationId") } ?: stringProp(text, "namespace")

        return parseFlavorBlocks(block).map { (name, body) ->
            val fb = extractBlock(body, "firebaseAppDistribution")
            val appId = fb?.let { stringProp(it, "appId") }
            val groups = fb?.let { stringProp(it, "groups") }
            val own = fb?.let { body.replace(it, "") } ?: body
            // ponytail: one flavor dimension only; combined flavors (freeProd) stack suffixes we don't parse
            val pkg = (stringProp(own, "applicationId") ?: baseId)?.let { it + stringProp(own, "applicationIdSuffix").orEmpty() }
            FlavorInfo(name, appId, groups, pkg)
        }
    }

    /**
     * `android { signingConfigs { … } }` of the app module(s), by name. Values are string literals, or read from
     * a `.properties` file the script mentions, gradle.properties, local.properties or an env var. What can't be
     * resolved stays blank (see [Signing.complete]).
     */
    fun signingConfigs(projectRoot: File): Map<String, Signing> {
        val modules = findAllGoogleServices(projectRoot).mapNotNull { moduleOf(it.parentFile) }.distinct()
            .ifEmpty { listOf(File(projectRoot, "app").takeIf { it.isDirectory } ?: projectRoot) }
        return modules.flatMap { signingConfigsOf(it, projectRoot) }.distinctBy { it.first }.toMap()
    }

    private fun signingConfigsOf(module: File, root: File): List<Pair<String, Signing>> {
        val gradleFile = listOf("build.gradle.kts", "build.gradle").map { File(module, it) }.firstOrNull { it.isFile } ?: return emptyList()
        val text = stripComments(gradleFile.readText())
        // Not extractBlock: `signingConfigs.getByName(…)` in buildTypes may come first.
        val open = Regex("""\bsigningConfigs\s*\{""").find(text)?.range?.last ?: return emptyList()
        // ponytail: every properties file in one namespace, later ones win; per-object lookup if names clash.
        val props = Properties()
        val referenced = Regex("""["']([^"'$]+\.properties)["']""").findAll(text).map { it.groupValues[1] }
            .map { name -> File(module, name).takeIf { it.isFile } ?: File(root, name) }
        (listOf(File(System.getProperty("user.home"), ".gradle/gradle.properties"), File(root, "gradle.properties"), File(root, "local.properties")) + referenced)
            .filter { it.isFile }.forEach { f -> runCatching { f.inputStream().use(props::load) } }

        // Gradle's own directories in string templates ("${'$'}rootDir/release.jks"); other templates stay unresolved.
        val dirs = Regex("""\$\{?(?:rootProject\.(?:rootDir|projectDir)|project\.rootDir|rootDir)}?""") to Regex("""\$\{?(?:project\.)?projectDir}?""")
        fun value(body: String, name: String): String {
            val line = body.lines().firstOrNull { Regex("""\b$name\b""").containsMatchIn(it) }
                ?.replace(dirs.first, Regex.escapeReplacement(root.path))?.replace(dirs.second, Regex.escapeReplacement(module.path))
                ?: return ""
            Regex("""getenv\(\s*["']([^"']+)["']""").find(line)?.let { return System.getenv(it.groupValues[1]).orEmpty() }
            Regex("""(?:getProperty|findProperty|gradleProperty|property)\(\s*["']([^"']+)["']|\[\s*["']([^"']+)["']\s*]""").find(line)
                ?.let { m -> return props.getProperty(m.groupValues[1].ifEmpty { m.groupValues[2] }).orEmpty().trim() }
            return Regex("""["']([^"'$]*)["']""").find(line.substringAfter(name))?.groupValues?.get(1).orEmpty()
        }

        return parseFlavorBlocks(readBalanced(text, open).first).map { (name, body) ->
            val store = value(body, "storeFile").let { path ->
                when {
                    path.isBlank() || File(path).isAbsolute -> path
                    "rootProject" in body.lines().first { "storeFile" in it } -> File(root, path).normalize().path
                    else -> File(module, path).normalize().path
                }
            }
            name to Signing(store, value(body, "storePassword"), value(body, "keyAlias"), value(body, "keyPassword"))
        }
    }

    /** `name = "value"` / `name "value"` / `name.set("value")`, first match. */
    private fun stringProp(text: String, name: String): String? =
        Regex("""\b$name\b(?:\.set\()?\s*=?\s*\(?\s*["']([^"'$]+)["']""").find(text)?.groupValues?.get(1)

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

    /** Every google-services.json within a shallow walk, app/ first. */
    private fun findAllGoogleServices(root: File): List<File> {
        val preferred = File(root, "app/google-services.json")
        return root.walkTopDown()
            .maxDepth(5)
            .onEnter { it == root || it.name !in skipDirs }
            .filter { it.isFile && it.name == "google-services.json" }
            .sortedWith(compareBy({ it != preferred }, { it.path }))
            .toList()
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
