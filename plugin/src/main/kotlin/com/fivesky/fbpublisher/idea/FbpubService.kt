package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.language
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.Check
import com.fivesky.fbpublisher.build.Doctor
import com.fivesky.fbpublisher.build.Groups
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Play
import com.fivesky.fbpublisher.build.ReleasePage
import com.fivesky.fbpublisher.build.Releases
import com.fivesky.fbpublisher.build.TesterGroup
import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.Store
import com.fivesky.fbpublisher.model.currentBuildType
import com.fivesky.fbpublisher.model.currentFlavor
import com.fivesky.fbpublisher.model.withVariant
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.execution.ui.RunContentManager
import com.intellij.ide.util.PropertiesComponent
import com.fivesky.fbpublisher.build.Runner
import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream
import com.fivesky.fbpublisher.model.Project as FbProject
import com.intellij.openapi.project.Project as IdeProject

/**
 * Per-IDE-project state for the tool window: the selected variant and the running job.
 *
 * The configuration itself lives in ~/.firebase-publisher/projects.json — the same file the `fbpub`
 * CLI and the desktop app use — so a project set up in either is picked up here by its path.
 * Run output goes to the IDE's standard Run tool window.
 */
@Service(Service.Level.PROJECT)
class FbpubService(private val ide: IdeProject, private val scope: CoroutineScope) {

    /** Null = whatever the stored project remembers from its last distribution. */
    var flavor: String? = null
    var buildType: String? = null
    var notes: String? = null

    /** Null = use the project's stored groups; otherwise the toolbar's comma-separated override. */
    var groups: String? = null
        private set

    init {
        // Chosen in the desktop app; read once, so a change shows up after the project is reopened.
        val saved = Store.loadSettings().language
        language = { saved }
    }

    /** Last list fetched from Firebase. The popup is built on the EDT, so it can only read this. */
    var availableGroups: List<TesterGroup> = emptyList()
        private set

    /** Called (on the EDT) when the selected project or its stored config changes. */
    val onChanged = mutableListOf<() -> Unit>()

    /** Shows a tutorial in the Guides tab; set by the tool window. Call on the EDT. */
    var openGuide: (Guide) -> Unit = {}

    /** App ID picked in this session — beats a flavor's own App ID, like `fbpub --app`. */
    private var pickedAppId: String? = null

    private var handler: JobHandler? = null
    private var lastRun: RunContentDescriptor? = null

    private val props get() = PropertiesComponent.getInstance(ide)
    private var selectedId: String?
        get() = props.getValue(SELECTED_KEY)
        set(v) = props.setValue(SELECTED_KEY, v)

    val isRunning: Boolean get() = handler?.let { !it.isProcessTerminated && !it.isProcessTerminating } == true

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
        pickedAppId = null
        flavor = null
        buildType = null
        notes = null
        groups = null
        availableGroups = emptyList()
        changed()
        reloadGroups(quiet = true)
    }

    fun effectiveFlavor(): String = flavor ?: current()?.currentFlavor.orEmpty()
    fun effectiveBuildType(): String = buildType ?: current()?.currentBuildType ?: "Release"
    fun effectiveNotes(): String = notes ?: current()?.releaseNotes.orEmpty()

    /** Groups the upload will target: the toolbar override, else what the project stores. */
    fun effectiveGroups(): String = groups ?: current()?.firebaseGroups.orEmpty()

    fun toggleGroup(alias: String) {
        groups = Groups.toggle(effectiveGroups(), alias)
    }

    /** [p] with every on-screen choice applied — what a run would build and upload. */
    fun target(p: FbProject? = current()): FbProject? =
        p?.withVariant(effectiveFlavor(), effectiveBuildType(), groups, effectiveNotes(), app = pickedAppId)

    /**
     * Re-read the tester groups from Firebase. They are edited in the console, so there is no local
     * source to watch — this runs on tool window open, on project switch, and on demand.
     */
    fun reloadGroups(quiet: Boolean = false) {
        val appId = current()?.firebaseAppId.orEmpty()
        if (appId.isBlank()) {
            if (!quiet) log(LogLine.Failure(str("ide.groups.no_app_id")))
            return
        }
        scope.launch {
            Groups.list(appId)
                .onSuccess {
                    availableGroups = it
                    if (!quiet) log(LogLine.Info(str("ide.groups.loaded", it.joinToString { g -> g.alias }.ifBlank { str("common.none") })))
                }
                .onFailure { if (!quiet) log(LogLine.Failure(str("ide.groups.failed", it.message))) }
        }
    }

    /** Warn once per window when the firebase CLI can't run — every upload depends on it. Blocks: call off the EDT. */
    fun checkFirebaseCli() {
        if (Runner.firebaseVersion() != null) return
        NotificationGroupManager.getInstance().getNotificationGroup("Firebase Publisher")
            .createNotification(
                str("ide.cli.title"),
                str("ide.cli.text"),
                NotificationType.WARNING,
            )
            .addAction(NotificationAction.createSimple(str("guide.open_setup")) { openGuide(Guide.FIREBASE) })
            .addAction(NotificationAction.createSimple(str("ide.cli.docs")) { BrowserUtil.browse(CLI_DOCS) })
            .notify(ide)
    }

    /** Releases already uploaded to [appId]; [done] runs on a background thread. */
    fun loadReleases(appId: String, pageToken: String?, done: (Result<ReleasePage>) -> Unit) {
        scope.launch { done(Releases.list(appId, pageToken = pageToken)) }
    }

    /** Google Play tracks of [p]; [done] runs on a background thread. */
    fun loadTracks(p: FbProject, done: (Result<List<String>>) -> Unit) {
        scope.launch { done(Play().tracks(p)) }
    }

    /** Check the tools the pipelines need; [done] runs on a background thread. */
    fun checkSetup(done: (List<Check>) -> Unit) {
        val p = target() ?: FbProject(path = ide.basePath.orEmpty())
        scope.launch { done(Doctor.check(p)) }
    }

    /** Change the stored project [id] (shared with the app and CLI); writes only on a real change. */
    fun edit(id: String, change: (FbProject) -> FbProject) {
        val p = Store.load().firstOrNull { it.id == id } ?: return
        change(p).let { if (it != p) update(it) }
    }

    /** Like [current], but analyzes the open folder and saves it on first use. May touch the disk. */
    private fun configure(): FbProject? {
        current()?.let { return it }
        val base = ide.basePath ?: return null
        val result = ProjectAnalyzer.analyze(File(base))
        result.messages.forEach { log(LogLine.Info(it)) }
        val added = result.projects.firstOrNull() ?: return null
        Store.save(Store.load() + added)
        log(LogLine.Info(str("ide.saved", added.name, Store.dir)))
        return added
    }

    /**
     * Run one Runner pipeline in the background, streaming its output into a Run tool window tab.
     * Refuses to start a second one — Gradle would just block on the same project lock anyway.
     * [remember] stores the variant, groups and notes as the project's defaults (shared with the
     * app and CLI), so the next session starts from the last publish. [prepare] adjusts this run's target only.
     */
    fun run(
        label: String,
        action: suspend (FbProject, (LogLine) -> Unit) -> Boolean,
        remember: Boolean = false,
        prepare: (FbProject) -> FbProject = { it },
    ) {
        if (isRunning) {
            log(LogLine.Failure(str("ide.busy")))
            return
        }
        val h = JobHandler()
        val console = TextConsoleBuilderFactory.getInstance().createBuilder(ide).console
        console.attachToProcess(h)
        val descriptor = RunContentDescriptor(console, h, console.component, "Firebase Publisher: $label")
        RunContentManager.getInstance(ide)
            .showRunContent(DefaultRunExecutor.getRunExecutorInstance(), descriptor, lastRun)
        lastRun = descriptor
        handler = h
        h.startNotify()

        val config = configure()
        if (config == null) {
            log(LogLine.Failure(str("ide.no_config", ide.basePath)))
            h.finish(false)
            return
        }
        val target = prepare(target(config)!!)
        if (remember) {
            update(
                config.copy(
                    gradleTask = target.gradleTask,
                    firebaseAppId = target.firebaseAppId,
                    firebaseGroups = target.firebaseGroups,
                    releaseNotes = target.releaseNotes,
                ),
            )
        }

        log(LogLine.Info(str("ide.run.started", label, target.name, target.gradleTask) +
            target.firebaseGroups.takeIf { it.isNotBlank() }?.let { str("ide.run.groups", it) }.orEmpty()))
        h.job = scope.launch {
            var ok = false
            try {
                ok = action(target, ::log)
            } catch (e: Throwable) {
                log(LogLine.Failure(e.message ?: e.toString()))
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                h.finish(ok)
                if (ok && remember) changed() // a new release is up — refresh the list
            }
        }
    }

    fun stop() {
        handler?.destroyProcess()
    }

    /**
     * Analyze [dir] and store whatever Android/Firebase projects it holds, then select the first
     * one. Same dedupe rule as `fbpub add`: a path is only stored once. Touches the
     * disk — call off the EDT.
     */
    fun addProject(dir: File) {
        val result = ProjectAnalyzer.analyze(dir)
        val stored = Store.load()
        val fresh = result.projects.filterNot { new ->
            stored.any { it.path == new.path }
        }
        if (fresh.isEmpty()) {
            log(LogLine.Failure(str("ide.nothing_added", dir.name)))
            return
        }
        Store.save(stored + fresh)
        log(LogLine.Success(str("ide.added", fresh.joinToString { it.name })))
        select(fresh.first().id)
    }

    /** Store [appId] as the project's upload target (shared with the app and CLI). */
    fun selectApp(appId: String) {
        val p = current() ?: return
        pickedAppId = appId
        update(p.copy(firebaseAppId = appId))
        availableGroups = emptyList()
        changed()
        reloadGroups(quiet = true)
    }

    /** Store the selected project's webhooks (shared with the app and CLI). */
    fun setHooks(hooks: List<Hook>) {
        val p = current() ?: return
        update(p.copy(hooks = hooks))
    }

    fun rename(newName: String) {
        val p = current() ?: return
        update(p.copy(name = newName))
    }

    private fun update(p: FbProject) = Store.save(Store.load().map { if (it.id == p.id) p else it })

    /** Drop [id] from the shared project list and clear the selection. */
    fun removeProject(id: String) {
        val stored = Store.load()
        val gone = stored.firstOrNull { it.id == id } ?: return
        Store.save(stored.filterNot { it.id == id })
        if (selectedId == id) selectedId = null
        log(LogLine.Success(str("ide.removed", gone.name)))
        changed()
    }

    /** Re-read flavors and Firebase apps from disk and store them (they change over a project's life). */
    fun rescanFlavors() {
        val updated = ProjectAnalyzer.refresh(configure() ?: return)
        update(updated)
        if (flavor != null && flavor !in updated.flavors) flavor = null
        log(LogLine.Info(str("scan.flavors", updated.flavors.joinToString().ifBlank { str("common.none") }) + "\n" +
            str("scan.firebase_apps", updated.firebaseApps.keys.joinToString().ifBlank { str("common.none") })))
        changed()
    }

    private fun changed() = ApplicationManager.getApplication().invokeLater({ onChanged.forEach { it() } }, ide.disposed)

    /** Into the running task's Run tab; outside a run, as an IDE notification. */
    fun log(line: LogLine) {
        val h = handler
        if (h != null && isRunning) {
            val type = when (line) {
                is LogLine.Failure -> ProcessOutputTypes.STDERR
                is LogLine.Out -> ProcessOutputTypes.STDOUT
                else -> ProcessOutputTypes.SYSTEM
            }
            h.notifyTextAvailable(line.text + "\n", type)
            return
        }
        if (line is LogLine.Out || line is LogLine.Cmd) return
        NotificationGroupManager.getInstance().getNotificationGroup("Firebase Publisher")
            .createNotification(line.text, if (line is LogLine.Failure) NotificationType.ERROR else NotificationType.INFORMATION)
            .notify(ide)
    }

    /** Lets the Run tab's own Stop button cancel the coroutine, and shows the run's exit status. */
    private class JobHandler : ProcessHandler() {
        var job: Job? = null
        override fun destroyProcessImpl() {
            job?.cancel() ?: finish(false) // job's finally reports termination
        }
        override fun detachProcessImpl() = notifyProcessDetached()
        override fun detachIsDefault() = false
        override fun getProcessInput(): OutputStream? = null
        fun finish(ok: Boolean) = notifyProcessTerminated(if (ok) 0 else 1)
    }

    private companion object {
        const val SELECTED_KEY = "fbpub.selectedProject"
        const val CLI_DOCS = "https://firebase.google.com/docs/cli#install_the_firebase_cli"
    }
}
