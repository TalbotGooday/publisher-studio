package com.fivesky.fbpublisher.cli

import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.Groups
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Play
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.Store
import com.fivesky.fbpublisher.model.bundleTask
import com.fivesky.fbpublisher.model.currentApp
import com.fivesky.fbpublisher.model.playPackageName
import com.fivesky.fbpublisher.model.withVariant
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import kotlin.system.exitProcess

/**
 * `fbpub` — command-line front-end over the same core (Store / ProjectAnalyzer / Runner) that the
 * desktop app uses. Reads the same `~/.firebase-publisher/projects.json`, so projects configured in
 * the GUI are addressable by name here.
 */
fun main(args: Array<String>) {
    Locale.setDefault(Locale.ENGLISH) // scripts and agents read this output, so it stays in one language
    if (args.isEmpty()) { usage(); exitProcess(2) }
    val rest = args.drop(1)
    when (args[0]) {
        "list", "ls" -> cmdList()
        "info" -> cmdInfo(rest)
        "add" -> cmdAdd(rest)
        "flavors" -> cmdFlavors(rest)
        "rename" -> cmdRename(rest)
        "app" -> cmdApp(rest)
        "groups" -> exitProcess(cmdGroups(rest))
        "build" -> exitProcess(cmdRun(rest, distribute = false))
        "distribute", "dist" -> exitProcess(cmdRun(rest, distribute = true))
        "tracks" -> exitProcess(cmdTracks(rest))
        "play" -> exitProcess(cmdPlay(rest))
        "launch", "run" -> exitProcess(cmdLaunch(rest))
        "-h", "--help", "help" -> usage()
        else -> { System.err.println("Unknown command: ${args[0]}\n"); usage(); exitProcess(2) }
    }
}

// ---- commands ----

private fun cmdList() {
    val projects = Store.load()
    if (projects.isEmpty()) { println("No projects. Add one:  fbpub add <path>"); return }
    projects.forEach { p ->
        println(p.name)
        println("  path:    ${p.path}")
        println("  task:    ${p.gradleTask}")
        println("  appId:   ${p.firebaseAppId.ifBlank { "(none)" }}" + p.currentApp.let { if (it.isBlank()) "" else " ($it)" })
        if (p.flavors.isNotEmpty()) println("  flavors: ${p.flavors.joinToString()}")
    }
}

private fun cmdInfo(args: List<String>) {
    val p = resolve(args.firstOrNull() ?: fail("Usage: fbpub info <name>"))
    println("name:     ${p.name}")
    println("path:     ${p.path}")
    println("task:     ${p.gradleTask}")
    println("appId:    ${p.firebaseAppId.ifBlank { "(none)" }}")
    p.firebaseApps.forEach { (pkg, id) -> println("    ${if (id == p.firebaseAppId) "*" else "-"} $pkg  $id") }
    println("groups:   ${p.firebaseGroups.ifBlank { "(none)" }}")
    println("testers:  ${p.firebaseTesters.ifBlank { "(none)" }}")
    println("flavors:  ${if (p.flavors.isEmpty()) "(none)" else p.flavors.joinToString()}")
    p.flavors.forEach { f ->
        val id = p.flavorAppIds[f]?.let { " appId=$it" } ?: ""
        val g = p.flavorGroups[f]?.let { " groups=$it" } ?: ""
        if (id.isNotEmpty() || g.isNotEmpty()) println("    - $f$id$g")
    }
}

private fun cmdAdd(args: List<String>) {
    val path = args.firstOrNull() ?: fail("Usage: fbpub add <path>")
    val result = ProjectAnalyzer.analyze(File(path))
    result.messages.forEach { println(it) }
    val projects = Store.load().toMutableList()
    var added = 0
    for (np in result.projects) {
        if (projects.any { it.path == np.path }) {
            println("  already exists: ${np.name}")
        } else {
            projects.add(np); added++
        }
    }
    if (added > 0) { Store.save(projects); println("Added $added project(s).") } else println("Nothing added.")
}

private fun cmdFlavors(args: List<String>) {
    val name = args.firstOrNull() ?: fail("Usage: fbpub flavors <name>")
    val projects = Store.load().toMutableList()
    val idx = projects.indexOfFirst { it.name.equals(name, ignoreCase = true) }
    if (idx < 0) fail("No project named '$name'")
    projects[idx] = ProjectAnalyzer.refresh(projects[idx])
    Store.save(projects)
    val fl = ProjectAnalyzer.flavorsForProject(File(projects[idx].path))
    if (projects[idx].firebaseApps.isNotEmpty()) println("Firebase apps: ${projects[idx].firebaseApps.keys.joinToString()}")
    if (fl.isEmpty()) {
        println("No product flavors found.")
    } else {
        fl.forEach { println("${it.name}   appId=${it.appId ?: "-"}   groups=${it.groups ?: "-"}") }
    }
}

private fun cmdRename(args: List<String>) {
    val (name, newName) = args.takeIf { it.size == 2 } ?: fail("Usage: fbpub rename <name> <new name>")
    if (newName.isBlank()) fail("Name can't be blank")
    val p = resolve(name)
    Store.save(Store.load().map { if (it.id == p.id) it.copy(name = newName) else it })
    println("Renamed '${p.name}' → '$newName'")
}

/** Show the project's Firebase apps (* = selected), or store a new selection. */
private fun cmdApp(args: List<String>) {
    val p = resolve(args.firstOrNull() ?: fail("Usage: fbpub app <name> [package]"))
    val pkg = args.getOrNull(1)
    if (pkg == null) {
        if (p.firebaseApps.isEmpty()) println("No Firebase apps stored — re-add the project.")
        p.firebaseApps.forEach { (k, id) -> println("${if (id == p.firebaseAppId) "*" else " "} $k   $id") }
        return
    }
    val id = p.firebaseApps[pkg] ?: fail("Unknown package '$pkg'. Options: ${p.firebaseApps.keys.joinToString()}")
    Store.save(Store.load().map { if (it.id == p.id) it.copy(firebaseAppId = id) else it })
    println("Selected $pkg ($id)")
}

/** List the Firebase tester groups, and optionally store a selection on the project. */
private fun cmdGroups(args: List<String>): Int {
    val o = Opts(args)
    val name = o.positional.firstOrNull() ?: return usageErr("fbpub groups <name> [--set a,b]")
    val project = resolve(name)
    val result = runBlocking { Groups.list(project) }
    val groups = result.getOrElse {
        System.err.println("Couldn't load tester groups: ${it.message}")
        return 1
    }
    o.flags["set"]?.let { set ->
        val chosen = Groups.parse(set)
        val unknown = chosen.filterNot { c -> groups.any { it.alias == c } }
        if (unknown.isNotEmpty()) println("Warning: not in this Firebase project: ${unknown.joinToString()}")
        Store.save(Store.load().map { if (it.id == project.id) it.copy(firebaseGroups = chosen.joinToString(",")) else it })
        println("Saved groups: ${chosen.joinToString(",").ifBlank { "(none)" }}")
        return 0
    }
    if (groups.isEmpty()) { println("No tester groups in this Firebase project."); return 0 }
    val selected = Groups.parse(project.firebaseGroups)
    groups.forEach { g ->
        val mark = if (g.alias in selected) "*" else " "
        println("$mark ${g.alias}   testers=${g.testerCount}")
    }
    return 0
}

private fun cmdRun(args: List<String>, distribute: Boolean): Int {
    val o = Opts(args)
    val name = o.positional.firstOrNull()
        ?: return usageErr("fbpub ${if (distribute) "distribute" else "build"} <name> [--flavor F] [--type debug|release]" +
            if (distribute) " [--app P] [--groups G] [--notes N] [--no-build]" else "")
    val type = o.flags["type"]?.lowercase()
    if (type != null && type !in setOf("debug", "release")) return usageErr("--type must be 'debug' or 'release'")

    val eff = resolve(name).withVariant(o.flags["flavor"], type, o.flags["groups"], o.flags["notes"], o.flags["app"])
    println("Project: ${eff.name}")
    println("Task:    ${eff.gradleTask}")
    if (distribute) {
        println("App ID:  ${eff.firebaseAppId.ifBlank { "(none — set it or pass a flavor with an appId)" }}")
        if (eff.firebaseGroups.isNotBlank()) println("Groups:  ${eff.firebaseGroups}")
    }
    println()
    val ok = runBlocking {
        when {
            !distribute -> Runner.build(eff, ::printLine)
            "no-build" in o.bools -> Runner.distributeExisting(eff, ::printLine)
            else -> Runner.buildAndDistribute(eff, ::printLine)
        }
    }
    return if (ok) 0 else 1
}

private fun cmdLaunch(args: List<String>): Int {
    val o = Opts(args)
    val name = o.positional.firstOrNull()
        ?: return usageErr("fbpub launch <name> [--flavor F] [--type debug|release] [--device SERIAL] [--no-build]")
    val type = o.flags["type"]?.lowercase()
    if (type != null && type !in setOf("debug", "release")) return usageErr("--type must be 'debug' or 'release'")

    val eff = resolve(name).withVariant(o.flags["flavor"], type)
    println("Project: ${eff.name}")
    println("Task:    ${eff.gradleTask}")
    println()
    // Only an interactive terminal can answer; scripts keep the plain failure.
    val confirmUninstall: suspend (String) -> Boolean = { pkg ->
        System.console() != null && run {
            print("${str("run.incompatible_text", pkg)} [y/N] ")
            readlnOrNull()?.trim()?.lowercase() in setOf("y", "yes", "т", "так")
        }
    }
    // --device picks by serial up front, so a missing one fails before the build.
    val wanted = o.flags["device"]
    if (wanted != null && Runner.devices().none { it.serial == wanted }) {
        printLine(LogLine.Failure(str("run.device_missing", wanted)))
        return 1
    }
    val chooseDevice: suspend (List<Runner.Device>) -> Runner.Device? = { devices ->
        if (wanted != null) devices.firstOrNull { it.serial == wanted }
        else if (System.console() == null) null
        else {
            println(str("run.choose_device") + ":")
            devices.forEachIndexed { i, d -> println("  ${i + 1}) ${d.name} (${d.serial})") }
            print("> ")
            readlnOrNull()?.trim()?.toIntOrNull()?.let { devices.getOrNull(it - 1) }
        }
    }
    val ok = runBlocking {
        if ("no-build" in o.bools) {
            val apk = Runner.findApk(eff, 0)
            if (apk == null) { printLine(LogLine.Failure("No existing APK found under build/outputs")); false }
            else { printLine(LogLine.Info("Using APK: ${apk.path}")); Runner.installAndLaunch(eff, apk, ::printLine, chooseDevice, confirmUninstall) }
        } else {
            Runner.buildAndLaunch(eff, ::printLine, chooseDevice, confirmUninstall)
        }
    }
    return if (ok) 0 else 1
}

/** The project with the Google Play options of [o] applied, one-off. */
private fun playTarget(name: String, o: Opts): Project {
    val p = resolve(name)
    return (o.flags["flavor"]?.let { p.withVariant(flavor = it) } ?: p).let {
        it.copy(
            playKeyPath = o.flags["key"]?.let { k -> File(k).absolutePath } ?: it.playKeyPath,
            playPackage = o.flags["package"] ?: it.playPackage,
            playTrack = o.flags["track"] ?: it.playTrack,
            playNotes = o.flags["notes"] ?: it.playNotes,
            playDraft = if ("rollout" in o.bools) false else it.playDraft || "draft" in o.bools,
        )
    }
}

/** List the app's Google Play tracks (* = selected); doubles as an access check. */
private fun cmdTracks(args: List<String>): Int {
    val o = Opts(args)
    val p = playTarget(o.positional.firstOrNull() ?: return usageErr("fbpub tracks <name> [--flavor F] [--key FILE] [--package P]"), o)
    val tracks = runBlocking { Play().tracks(p) }.getOrElse {
        System.err.println("Google Play: ${it.message ?: it}")
        return 1
    }
    tracks.forEach { println("${if (it == p.playTrack) "*" else " "} $it") }
    return 0
}

private fun cmdPlay(args: List<String>): Int {
    val o = Opts(args)
    val name = o.positional.firstOrNull()
        ?: return usageErr("fbpub play <name> [--flavor F] [--track T] [--notes N] [--draft | --rollout] [--key FILE] [--package P]")
    if ("draft" in o.bools && "rollout" in o.bools) return usageErr("--draft and --rollout exclude each other")
    val p = playTarget(name, o)
    println("Project: ${p.name}")
    println("Task:    ${p.bundleTask ?: p.gradleTask}")
    println("Package: ${p.playPackageName.ifBlank { "(none — pass --package)" }}")
    println("Track:   ${p.playTrack}")
    println()
    return if (runBlocking { Runner.buildAndPublish(p, rollout = "rollout" in o.bools, onLine = ::printLine) }) 0 else 1
}

// ---- helpers ----

private fun resolve(name: String): Project {
    val projects = Store.load()
    val exact = projects.filter { it.name.equals(name, ignoreCase = true) }
    val matches = exact.ifEmpty { projects.filter { it.id.startsWith(name) } }
    return when {
        matches.isEmpty() -> fail("No project matching '$name'. Try:  fbpub list")
        matches.size > 1 -> fail("Ambiguous '$name': ${matches.joinToString { it.name }}")
        else -> matches.first()
    }
}

private fun printLine(l: LogLine) {
    val prefix = when (l) {
        is LogLine.Cmd -> "" // Runner already prefixes the command with "$ "
        is LogLine.Info -> "· "
        is LogLine.Success -> "✓ "
        is LogLine.Failure -> "✗ "
        is LogLine.Out -> ""
    }
    println(prefix + l.text)
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(3)
}

private fun usageErr(usage: String): Int {
    System.err.println("Usage: $usage")
    return 2
}

private fun usage() {
    println(
        """
        fbpub — Publisher Studio CLI

        Commands:
          gui                                      launch the desktop app
          list                                     list configured projects
          info <name>                              show one project's config + flavors
          add <path>                               analyze a folder and add project(s)
          flavors <name>                           re-scan product flavors (+ per-flavor appId)
          app <name> [package]                     list Firebase apps (* = selected) or select one
          rename <name> <new name>                 set a custom project name
          groups <name> [--set a,b]                list Firebase tester groups (* = selected)
          build <name> [opts]                      run the Gradle build only
          distribute <name> [opts]                 build, find the APK, upload to Firebase
          launch <name> [opts]                     build, install the APK on a device, and run it
          tracks <name> [play opts]                list Google Play tracks (* = selected); checks access
          play <name> [play opts]                  build the release App Bundle, publish it to Google Play

        Options (build/distribute/launch):
          --flavor <name>     product flavor  → task assemble<Flavor><Type> (also sets its appId)
          --type <debug|release>   build type (default: from the project's stored task)
          --app <package>     Firebase app (applicationId) to upload to, one-off
          --groups <a,b>      tester groups override        (distribute)
          --notes <text>      release notes override        (distribute)
          --no-build          use the last built APK without rebuilding (distribute, launch)
          --device <serial>   device/emulator from `adb devices` to install on (launch)

        Options (play/tracks; one-off, defaults come from the project):
          --flavor <name>     product flavor  → task bundle<Flavor>Release
          --track <name>      internal, alpha (closed), beta (open), production or a custom track
          --notes <text>      "What's new", up to 500 characters
          --draft             only create a draft release in Play Console
          --rollout           release for real; production stays a draft without it
          --key <file>        service account JSON key
          --package <id>      applicationId in Google Play (default: the selected Firebase app)

        launch requires the Android SDK (adb + aapt) and a connected device/emulator.

        Projects live in ~/.firebase-publisher/projects.json (shared with the desktop app).
        distribute requires the firebase CLI (firebase login); play requires a service account key.
        """.trimIndent(),
    )
}

/** Minimal arg parser: positionals, `--key value` flags, and known boolean flags. */
private class Opts(args: List<String>) {
    val positional = mutableListOf<String>()
    val flags = mutableMapOf<String, String>()
    val bools = mutableSetOf<String>()

    private val booleanKeys = setOf("no-build", "draft", "rollout")

    init {
        var i = 0
        while (i < args.size) {
            val a = args[i]
            if (a.startsWith("--")) {
                val key = a.removePrefix("--")
                if (key in booleanKeys) {
                    bools += key; i++
                } else {
                    flags[key] = args.getOrNull(i + 1).orEmpty(); i += 2
                }
            } else {
                positional += a; i++
            }
        }
    }
}
