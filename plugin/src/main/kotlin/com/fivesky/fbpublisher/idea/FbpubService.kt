package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.model.Store
import com.fivesky.fbpublisher.model.currentBuildType
import com.fivesky.fbpublisher.model.withVariant
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.ui.ConsoleView
import com.intellij.execution.ui.ConsoleViewContentType
import com.intellij.openapi.components.Service
import com.intellij.openapi.wm.ToolWindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import com.fivesky.fbpublisher.model.Project as FbProject
import com.intellij.openapi.project.Project as IdeProject

/**
 * Per-IDE-project state for the tool window: the console, the selected variant, and the running job.
 *
 * The configuration itself lives in ~/.firebase-publisher/projects.json — the same file the `fbpub`
 * CLI and the desktop app use — so a project set up in either is picked up here by its path.
 */
@Service(Service.Level.PROJECT)
class FbpubService(private val ide: IdeProject, private val scope: CoroutineScope) {

    val console: ConsoleView by lazy {
        TextConsoleBuilderFactory.getInstance().createBuilder(ide).console
    }

    /** Empty = whatever the stored gradle task already encodes. */
    var flavor: String = ""
    var buildType: String = ""

    private var job: Job? = null
    private var selectedId: String? = null

    val isRunning: Boolean get() = job?.isActive == true

    /** Every configured project — the same list the CLI and the desktop app show. */
    fun projects(): List<FbProject> = Store.load()

    /**
     * The project the buttons act on: the one explicitly picked in the toolbar, otherwise the one
     * whose path matches the folder open in this IDE window. No scanning — safe on the EDT.
     */
    fun current(): FbProject? {
        val all = projects()
        selectedId?.let { id -> all.firstOrNull { it.id == id }?.let { return it } }
        val base = ide.basePath?.let { File(it).absoluteFile } ?: return null
        return all.firstOrNull { File(it.path).absoluteFile == base }
    }

    /** Switch to another configured project; its variant differs, so drop the current overrides. */
    fun select(id: String) {
        selectedId = id
        flavor = ""
        buildType = ""
        log(LogLine.Info("Project: ${current()?.name ?: id}"))
    }

    /** Like [current], but analyzes the open folder and saves it on first use. May touch the disk. */
    private fun configure(): FbProject? {
        current()?.let { return it }
        val base = ide.basePath ?: return null
        val result = ProjectAnalyzer.analyze(File(base))
        result.messages.forEach { log(LogLine.Info(it)) }
        val added = result.projects.firstOrNull() ?: return null
        Store.save(Store.load() + added)
        log(LogLine.Info("Saved '${added.name}' to ${Store.dir}/projects.json"))
        return added
    }

    /** Build type shown in the toolbar when the user has not overridden it. */
    fun effectiveBuildType(): String = buildType.ifBlank { current()?.currentBuildType ?: "Release" }

    /**
     * Run one Runner pipeline in the background, streaming its output into the console.
     * Refuses to start a second one — Gradle would just block on the same project lock anyway.
     */
    fun run(label: String, action: suspend (FbProject, (LogLine) -> Unit) -> Boolean) {
        ToolWindowManager.getInstance(ide).getToolWindow("Firebase Publisher")?.activate(null)
        if (isRunning) {
            log(LogLine.Failure("A task is already running — stop it first"))
            return
        }
        val config = configure()
        if (config == null) {
            log(LogLine.Failure("No Firebase config for ${ide.basePath} — add it with `fbpub add <path>`"))
            return
        }
        val target = config.withVariant(flavor.ifBlank { null }, buildType.ifBlank { null })

        console.print("\n", ConsoleViewContentType.NORMAL_OUTPUT)
        log(LogLine.Info("$label — ${target.name}, task ${target.gradleTask}"))
        job = scope.launch {
            try {
                action(target, ::log)
            } catch (e: Throwable) {
                log(LogLine.Failure(e.message ?: e.toString()))
                if (e is kotlinx.coroutines.CancellationException) throw e
            }
        }
    }

    fun stop() {
        job?.cancel()
        log(LogLine.Info("Cancelled"))
    }

    /**
     * Analyze [dir] and store whatever Android/Firebase projects it holds, then select the first
     * one. Same dedupe rule as `fbpub add`: a path + App ID pair is only stored once. Touches the
     * disk — call off the EDT.
     */
    fun addProject(dir: File) {
        val result = ProjectAnalyzer.analyze(dir)
        result.messages.forEach { log(LogLine.Info(it)) }
        val stored = Store.load()
        val fresh = result.projects.filterNot { new ->
            stored.any { it.path == new.path && it.firebaseAppId == new.firebaseAppId }
        }
        if (fresh.isEmpty()) {
            log(LogLine.Failure("Nothing added — ${dir.name} is already configured or holds no Android app"))
            return
        }
        Store.save(stored + fresh)
        log(LogLine.Success("Added ${fresh.joinToString { it.name }} to ${Store.dir}/projects.json"))
        select(fresh.first().id)
    }

    /** Re-read product flavors from the build file and store them (they change over a project's life). */
    fun rescanFlavors() {
        val config = configure() ?: return
        val flavors = ProjectAnalyzer.flavorsForProject(File(config.path))
        val updated = config.copy(
            flavors = flavors.map { it.name },
            flavorAppIds = flavors.mapNotNull { f -> f.appId?.let { f.name to it } }.toMap(),
            flavorGroups = flavors.mapNotNull { f -> f.groups?.let { f.name to it } }.toMap(),
        )
        Store.save(Store.load().map { if (it.id == updated.id) updated else it })
        if (flavor !in updated.flavors) flavor = ""
        log(LogLine.Info("Flavors: " + updated.flavors.joinToString().ifBlank { "(none)" }))
    }

    fun log(line: LogLine) {
        val type = when (line) {
            is LogLine.Failure -> ConsoleViewContentType.ERROR_OUTPUT
            is LogLine.Out -> ConsoleViewContentType.NORMAL_OUTPUT
            else -> ConsoleViewContentType.SYSTEM_OUTPUT
        }
        console.print(line.text + "\n", type)
    }
}
