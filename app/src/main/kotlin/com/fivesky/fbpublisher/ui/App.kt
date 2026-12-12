package com.fivesky.fbpublisher.ui

import com.fivesky.fbpublisher.i18n.str
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.fivesky.fbpublisher.model.iconFile
import com.fivesky.fbpublisher.model.iconPath
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import androidx.compose.material3.TextButton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import java.time.Instant
import java.time.Year
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.fivesky.fbpublisher.i18n.stringsLocale
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.fivesky.fbpublisher.model.currentBuildType
import com.fivesky.fbpublisher.model.currentFlavor
import com.fivesky.fbpublisher.model.playKeysBesides
import com.fivesky.fbpublisher.model.withVariant
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Adb
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Stop
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.key
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.Groups
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Release
import com.fivesky.fbpublisher.build.Releases
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.Signing
import com.fivesky.fbpublisher.model.Keyring
import com.fivesky.fbpublisher.model.bundleTask
import com.fivesky.fbpublisher.model.currentApp
import com.fivesky.fbpublisher.model.isProductionTrack
import com.fivesky.fbpublisher.model.Store
import com.fivesky.fbpublisher.build.TesterGroup
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Webhook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import com.fivesky.docking.CornerOwner
import com.fivesky.docking.DockBarAction
import com.fivesky.docking.DockTooltip
import com.fivesky.docking.DockMenuItem
import com.fivesky.docking.DockCornerOwnership
import com.fivesky.docking.DockHost
import com.fivesky.docking.DockPanelId
import com.fivesky.docking.DockPanelSpec
import com.fivesky.docking.DockSide
import com.fivesky.docking.DockWorkspaceLayout
import com.fivesky.docking.rememberDockHostState
import com.fivesky.docking.DockStrings
import com.fivesky.docking.FileDockLayoutStore
import com.fivesky.docking.LocalDockStrings
import com.fivesky.fbpublisher.guide.Guide
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Shop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.io.File

/** The long-running pipelines a toolbar button can start; also the id of the active one. */
enum class RunAction { BUILD, CLEAN, DISTRIBUTE, LAUNCH, DISTRIBUTE_EXISTING, PLAY, RESTART_ADB }

/** One project's pipeline and log; projects run independently of each other. */
@Stable
private class ProjectRun {
    /** Non-null while a pipeline runs; names which toolbar button is active (so it shows Cancel). */
    var action by mutableStateOf<RunAction?>(null)

    /** How the last pipeline ended; null before the first one and after a cancelled one. */
    var succeeded by mutableStateOf<Boolean?>(null)
    val log = mutableStateListOf<LogLine>()
    var job: Job? = null

    /** Folder the pipeline works in: the project's path can be edited meanwhile. */
    var folder: File? = null
}

/** Dockable blocks of the main window; [value] is the persisted id — don't rename. */
private enum class Block(override val value: String) : DockPanelId {
    PROJECTS("projects"), SETTINGS("settings"), BUILD("build"), RELEASES("releases"), WEBHOOKS("webhooks"), OUTPUT("output"),
    PLAY("play"), GUIDES("guides"), TROUBLESHOOTING("troubleshooting"), APP_SETTINGS("app-settings"), LOGCAT("logcat"),
}

/** First-run layout: projects full-height on the left, build + Google Play in the center, settings + published builds + webhooks on the right, log + troubleshooting below. */
/** Layout lives next to projects.json: ~/.firebase-publisher/dock-<hostId>.json. */
private val dockStore = FileDockLayoutStore(Store.dir)

private val defaultDockLayout = DockWorkspaceLayout(
    sizes = mapOf(DockSide.LEFT to .17f, DockSide.RIGHT to .24f, DockSide.BOTTOM to .32f),
    cornerOwnership = DockCornerOwnership(topLeft = CornerOwner.VERTICAL, bottomLeft = CornerOwner.VERTICAL),
)

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun App() = MaterialTheme(colorScheme = darkColorScheme()) {
    val scope = rememberCoroutineScope()
    val projects = remember { mutableStateListOf<Project>().apply { addAll(Store.load()) } }
    var selectedId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var draft by remember { mutableStateOf(projects.firstOrNull()) }
    val runs = remember { mutableMapOf<String?, ProjectRun>() }
    fun runOf(id: String?) = runs.getOrPut(id) { ProjectRun() }
    // The selected project's run: all the blocks show only this one.
    val shownRun = runOf(selectedId)
    val activeAction = shownRun.action
    val running = activeAction != null
    val log = shownRun.log
    val logChannel = remember { Channel<Pair<ProjectRun, LogLine>>(Channel.UNLIMITED) }
    // Bumped to re-read the published builds: the Refresh button, or a finished upload.
    var releasesTick by remember { mutableStateOf(0) }
    val dock = rememberDockHostState("main", defaultDockLayout, dockStore)
    val logcat = remember { LogcatState(scope) }
    // Logcat follows the selected project's app: the flavor's applicationId, else the Firebase app's.
    LaunchedEffect(selectedId) {
        projects.firstOrNull { it.id == selectedId }?.let { p -> logcat.pkg = p.flavorPackages[p.currentFlavor] ?: p.currentApp }
    }
    var guide by remember { mutableStateOf(Guide.FIREBASE) }
    var confirmProduction by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Project?>(null) }
    var pendingUninstall by remember { mutableStateOf<Pair<String, CompletableDeferred<Boolean>>?>(null) }
    var pendingDevice by remember { mutableStateOf<Pair<List<Runner.Device>, CompletableDeferred<Runner.Device?>>?>(null) }

    /** Add [line] to the selected project's log. */
    fun note(line: LogLine) { logChannel.trySend(runOf(selectedId) to line) }

    // Drain the log channel onto Compose state, preserving order.
    LaunchedEffect(Unit) {
        for ((run, line) in logChannel) run.log.add(line)
    }

    fun select(p: Project) {
        selectedId = p.id
        draft = p
    }

    fun persist() {
        Store.save(projects.toList())
    }

    fun saveDraft() {
        val d = draft ?: return
        val idx = projects.indexOfFirst { it.id == d.id }
        if (idx >= 0) projects[idx] = d else projects.add(d)
        persist()
    }

    fun openFolder(p: Project) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                // java.awt.Desktop is unreliable on Linux outside GNOME.
                if (System.getProperty("os.name") == "Linux") ProcessBuilder("xdg-open", p.path)
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                else Desktop.getDesktop().open(File(p.path))
            }.onFailure { note(LogLine.Failure(str("open_failed", p.path, it.message))) }
        }
    }

    fun delete(p: Project) {
        val idx = projects.indexOfFirst { it.id == p.id }
        if (idx < 0) return
        projects.removeAt(idx)
        runs.remove(p.id)
        persist()
        if (selectedId == p.id) {
            draft = projects.getOrNull(idx.coerceAtMost(projects.lastIndex))
            selectedId = draft?.id
        }
        note(LogLine.Info(str("project.removed", p.name.ifBlank { str("project.unnamed") })))
    }

    fun run(which: RunAction, action: suspend (Project, (LogLine) -> Unit) -> Boolean) {
        val d = draft ?: return
        val run = runOf(d.id)
        if (run.action != null) return
        val folder = File(d.path).normalize()
        val others = projects.filter { it.id != d.id && runOf(it.id).action != null }
        // Two builds in one folder would pick up each other's APK.
        others.firstOrNull { runOf(it.id).folder == folder }?.let { return note(LogLine.Failure(str("run.folder_busy", it.name))) }
        if (which == RunAction.RESTART_ADB) others.firstOrNull { runOf(it.id).action == RunAction.LAUNCH }
            ?.let { return note(LogLine.Failure(str("run.adb_busy", it.name))) }
        saveDraft()
        run.log.clear()
        run.folder = folder
        run.succeeded = null
        run.action = which
        fun send(line: LogLine) { logChannel.trySend(run to line) }
        run.job = scope.launch {
            try {
                val ok = action(d, ::send)
                run.succeeded = ok
                val uploaded = ok && (which == RunAction.DISTRIBUTE || which == RunAction.DISTRIBUTE_EXISTING)
                if (uploaded && draft?.firebaseAppId == d.firebaseAppId) releasesTick++
            } catch (c: CancellationException) {
                send(LogLine.Failure(str("cancelled")))
                throw c
            } catch (e: Exception) {
                // Uncaught, it would cancel the shared scope and with it every other project's run.
                send(LogLine.Failure(e.message ?: e.toString()))
                run.succeeded = false
            } finally {
                run.action = null
                run.job = null
            }
        }
    }

    // Asked by adb install on INSTALL_FAILED_UPDATE_INCOMPATIBLE; cancelling the run closes the dialog.
    suspend fun confirmUninstall(pkg: String): Boolean {
        val answer = CompletableDeferred<Boolean>()
        pendingUninstall = pkg to answer
        return try { answer.await() } finally { pendingUninstall = null }
    }

    // Asked at launch when several devices are connected; cancelling the run closes the dialog.
    suspend fun chooseDevice(devices: List<Runner.Device>): Runner.Device? {
        val answer = CompletableDeferred<Runner.Device?>()
        pendingDevice = devices to answer
        return try { answer.await() } finally { pendingDevice = null }
    }

    fun publish(rollout: Boolean) = run(RunAction.PLAY) { p, onLine -> Runner.buildAndPublish(p, rollout, onLine = onLine) }

    // Analyze dropped folders and add project configs (Firebase App ID from google-services.json).
    fun addFromFolders(files: List<File>) {
        val lines = mutableListOf<LogLine>(LogLine.Info(str("drop.analyzing", files.size)))
        val added = mutableListOf<Project>()
        for (f in files) {
            val result = ProjectAnalyzer.analyze(f)
            result.messages.mapTo(lines) { LogLine.Out(it) }
            for (p in result.projects) {
                if (projects.any { it.path == p.path }) {
                    lines += LogLine.Info("  " + str("drop.already", p.name))
                } else {
                    projects.add(p)
                    added += p
                }
            }
        }
        if (added.isNotEmpty()) {
            persist()
            select(added.last())
            lines += LogLine.Success(str("drop.added", added.size))
        } else {
            lines += LogLine.Info(str("drop.nothing"))
        }
        // Into the log now on screen, but never over the output of a running pipeline.
        runOf(selectedId).let { if (it.action == null) it.log.clear() }
        lines.forEach(::note)
    }

    fun detectFlavors(d: Project) {
        val fresh = ProjectAnalyzer.refresh(d)
        draft = fresh
        saveDraft()
        val fl = ProjectAnalyzer.flavorsForProject(File(d.path))
        if (fresh.firebaseApps.isNotEmpty()) {
            note(LogLine.Info(str("scan.firebase_apps", fresh.firebaseApps.keys.joinToString())))
        }
        note(
            if (fl.isEmpty()) LogLine.Info(str("scan.no_flavors", d.path))
            else LogLine.Success(str("scan.flavors", fl.joinToString { f -> f.name + (f.appId?.let { " ($it)" } ?: "") })),
        )
    }

    val dragOver = remember { mutableStateOf(false) }
    val onFolders = rememberUpdatedState<(List<File>) -> Unit> { files -> addFromFolders(files) }
    val dndTarget = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { dragOver.value = true }
            override fun onExited(event: DragAndDropEvent) { dragOver.value = false }
            override fun onEnded(event: DragAndDropEvent) { dragOver.value = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dragOver.value = false
                val transferable = event.awtTransferable
                if (!transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return false
                @Suppress("UNCHECKED_CAST")
                val files = transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<File>
                onFolders.value(files)
                return true
            }
        }
    }

    /** Body of a project-bound block; a hint when nothing is selected. */
    val withDraft: @Composable (@Composable (Project) -> Unit) -> Unit = { body ->
        val d = draft
        if (d == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(str("project.select"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else body(d)
    }
    val clipboard = LocalClipboardManager.current
    val onChange: (Project) -> Unit = { draft = it }

    fun openGuide(g: Guide) {
        guide = g
        dock.show(Block.GUIDES)
    }

    val blocks = listOf(
        DockPanelSpec(
            Block.PROJECTS, str("block.projects"), DockSide.LEFT, Icons.Default.FolderOpen,
            toolbar = {
                CompactButton(str("project.add"), Icons.Default.Add) {
                    Project(name = str("project.new")).also { projects.add(it); persist(); select(it) }
                }
            },
        ) {
            ProjectList(projects, selectedId, runOf = { runOf(it.id) }, onSelect = ::select, onOpen = ::openFolder, onDelete = { pendingDelete = it }, onSetup = { openGuide(Guide.FIREBASE) })
        },
        DockPanelSpec(
            Block.BUILD, str("block.build"), DockSide.CENTER, Icons.Default.Build,
            toolbar = {
                val hasDraft = draft != null
                DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("guide.open_firebase")) { openGuide(Guide.FIREBASE) }
                RunPlayAction(
                    listOf(
                        Triple(RunAction.LAUNCH, str("action.launch"), Icons.Default.PhoneAndroid),
                        Triple(RunAction.BUILD, str("action.build"), Icons.Default.Build),
                        Triple(RunAction.DISTRIBUTE, str("action.distribute"), Icons.Default.Send),
                        Triple(RunAction.DISTRIBUTE_EXISTING, str("action.distribute_last"), Icons.Default.CloudUpload),
                    ),
                    activeAction, hasDraft,
                    onRun = {
                        when (it) {
                            RunAction.BUILD -> run(it, Runner::build)
                            RunAction.DISTRIBUTE -> run(it, Runner::buildAndDistribute)
                            RunAction.DISTRIBUTE_EXISTING -> run(it, Runner::distributeExisting)
                            else -> run(RunAction.LAUNCH) { p, onLine -> Runner.buildAndLaunch(p, onLine, ::chooseDevice, ::confirmUninstall) }
                        }
                    },
                ) { shownRun.job?.cancel() }
                DockBarAction(Icons.Default.Save, str("project.save"), enabled = hasDraft && !running) { saveDraft() }
            },
        ) {
            // First run: nothing to configure yet, so explain how to start.
            if (projects.isEmpty()) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { GuideView(Guide.FIREBASE) }
            else withDraft { d ->
                BuildBlock(d, enabled = !running, onChange = onChange, onDetectFlavors = { detectFlavors(d) }, onHelp = { openGuide(Guide.VARIANTS) })
            }
        },
        DockPanelSpec(
            Block.SETTINGS, str("block.settings"), DockSide.RIGHT, Icons.Default.Settings,
            toolbar = { DockBarAction(Icons.Default.Save, str("project.save"), enabled = draft != null && !running) { saveDraft() } },
        ) {
            withDraft { d -> SettingsBlock(d, onChange) }
        },
        DockPanelSpec(
            Block.RELEASES, str("block.releases"), DockSide.RIGHT, Icons.Default.History, weight = 1.4f,
            toolbar = { TextAction(str("common.refresh"), Icons.Default.Refresh, enabled = draft != null) { releasesTick++ } },
        ) {
            withDraft { d -> ReleasesBlock(d.firebaseAppId, releasesTick) }
        },
        DockPanelSpec(
            Block.PLAY, "Google Play", DockSide.CENTER, Icons.Default.Shop,
            toolbar = {
                DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("guide.open_setup")) { openGuide(Guide.GOOGLE_PLAY) }
                RunPlayAction(
                    listOf(Triple(RunAction.PLAY, str("action.publish"), Icons.Default.Publish)), activeAction,
                    enabled = draft?.let { it.playKeyPath.isNotBlank() && it.bundleTask != null } == true,
                    onRun = { draft?.let { if (isProductionTrack(it.playTrack) && !it.playDraft) confirmProduction = true else publish(false) } },
                ) { shownRun.job?.cancel() }
                DockBarAction(Icons.Default.Save, str("project.save"), enabled = draft != null && !running) { saveDraft() }
            },
        ) {
            withDraft { d -> PlayBlock(d, running, projects.playKeysBesides(d), onChange) }
        },
        // Slides out at full height; can be docked from its menu.
        DockPanelSpec(Block.GUIDES, str("block.guides"), DockSide.RIGHT, Icons.AutoMirrored.Filled.HelpOutline, sheet = true) {
            GuidesBlock(guide) { guide = it }
        },
        DockPanelSpec(Block.APP_SETTINGS, str("block.app_settings"), DockSide.RIGHT, Icons.Default.Tune, sheet = true) { AppSettingsBlock() },
        DockPanelSpec(
            Block.WEBHOOKS, str("block.webhooks"), DockSide.RIGHT, Icons.Default.Webhook,
            toolbar = {
                DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("guide.open_webhooks")) { openGuide(Guide.WEBHOOKS) }
                DockBarAction(Icons.Default.Save, str("project.save"), enabled = draft != null && !running) { saveDraft() }
            },
        ) {
            withDraft { d ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    HooksEditor(d, projects.filter { it.id != d.id && it.hooks.isNotEmpty() }, enabled = !running, onChange = onChange)
                    if (d.hooks.isEmpty()) GuideView(Guide.WEBHOOKS)
                }
            }
        },
        DockPanelSpec(
            Block.OUTPUT, str("block.output"), DockSide.BOTTOM, Icons.Default.Terminal,
            toolbar = {
                DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("block.troubleshooting")) { dock.show(Block.TROUBLESHOOTING) }
                DockBarAction(Icons.Default.ContentCopy, str("log.copy"), enabled = log.isNotEmpty()) {
                    clipboard.setText(AnnotatedString(log.joinToString("\n") { it.text }))
                }
                TextAction(str("common.clear"), Icons.Default.Delete, enabled = log.isNotEmpty()) { log.clear() }
            },
        ) { key(shownRun) { LogPane(log, Modifier.fillMaxSize()) } },
        DockPanelSpec(
            Block.LOGCAT, "Logcat", DockSide.BOTTOM, Icons.Default.Adb,
            toolbar = {
                DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("guide.open_logcat")) { openGuide(Guide.LOGCAT) }
                LogcatColumnsAction(logcat)
                DockBarAction(if (logcat.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    if (logcat.paused) str("logcat.resume") else str("logcat.pause")) { logcat.togglePause() }
                DockBarAction(Icons.Default.Refresh, str("logcat.restart"), enabled = logcat.device != null) { logcat.ensure(force = true) }
                DockBarAction(Icons.Default.ContentCopy, str("log.copy"), enabled = logcat.shown.isNotEmpty()) {
                    clipboard.setText(AnnotatedString(logcat.text()))
                }
                TextAction(str("common.clear"), Icons.Default.Delete, enabled = logcat.shown.isNotEmpty()) { logcat.clear() }
            },
        ) { LogcatBlock(logcat) },
        // Next to the log: that's where a failure shows up.
        DockPanelSpec(Block.TROUBLESHOOTING, str("block.troubleshooting"), DockSide.BOTTOM, Icons.Default.Healing, weight = .7f) {
            withDraft { d ->
                TroubleshootingBlock(
                    d, running, activeAction,
                    onClean = { run(RunAction.CLEAN, Runner::clean) },
                    onRestartAdb = { run(RunAction.RESTART_ADB) { _, onLine -> Runner.restartAdb(onLine) } },
                    onCancel = { shownRun.job?.cancel() },
                )
            }
        },
    )

    Surface(
        Modifier.fillMaxSize().dragAndDropTarget(
            shouldStartDragAndDrop = { true },
            target = dndTarget,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalDockStrings provides if (stringsLocale.language == "uk") DockStrings.Ukrainian else DockStrings.English) {
                DockHost(
                    hostId = "main",
                    panels = blocks,
                    modifier = Modifier.fillMaxSize(),
                    state = dock,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(str("block.empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (dragOver.value) {
                Box(
                    Modifier.matchParentSize().background(Color(0xCC1B2440)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = Color(0xFF9FB4FF),
                            modifier = Modifier.height(44.dp).width(44.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            str("drop.overlay"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }

    if (confirmProduction) draft?.let { ProductionDialog(it, ::publish) { confirmProduction = false } }

    pendingDevice?.let { (devices, answer) ->
        AlertDialog(
            onDismissRequest = { answer.complete(null) },
            title = { Text(str("run.choose_device")) },
            text = {
                Column {
                    devices.forEach { d ->
                        TextButton(onClick = { answer.complete(d) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(d.name, style = MaterialTheme.typography.bodyLarge)
                                Text(d.serial, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { OutlinedButton(onClick = { answer.complete(null) }) { Text(str("common.cancel")) } },
        )
    }

    pendingUninstall?.let { (pkg, answer) ->
        AlertDialog(
            onDismissRequest = { answer.complete(false) },
            title = { Text(str("run.incompatible_title")) },
            text = { Text(str("run.incompatible_text", pkg)) },
            confirmButton = {
                Button(
                    onClick = { answer.complete(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(str("run.uninstall_install")) }
            },
            dismissButton = { OutlinedButton(onClick = { answer.complete(false) }) { Text(str("common.cancel")) } },
        )
    }

    pendingDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(str("project.remove_title")) },
            text = {
                Text(str("project.remove_text", p.name.ifBlank { str("project.unnamed") }, p.path.ifBlank { str("project.the_folder") }))
            },
            confirmButton = {
                Button(
                    onClick = { delete(p); pendingDelete = null },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(str("common.remove")) }
            },
            dismissButton = { OutlinedButton(onClick = { pendingDelete = null }) { Text(str("common.cancel")) } },
        )
    }
}

/** Configured projects, then the drop hint; each row's menu can remove it (asks first). */
@Composable
private fun ProjectList(
    projects: List<Project>,
    selectedId: String?,
    runOf: (Project) -> ProjectRun,
    onSelect: (Project) -> Unit,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onSetup: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            items(projects, key = { it.id }) { p ->
                ProjectRow(p, p.id == selectedId, runOf(p), onSelect = { onSelect(p) }, onOpen = { onOpen(p) }, onDelete = { onDelete(p) })
                HorizontalDivider()
            }
            item { DropHint() }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        FirebaseStatus(onSetup)
    }
}

@Composable
private fun ProjectRow(p: Project, selected: Boolean, run: ProjectRun, onSelect: () -> Unit, onOpen: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(if (selected) colors.primaryContainer.copy(alpha = .55f) else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(if (selected) colors.primary else Color.Transparent))
        ProjectIcon(p, Modifier.padding(horizontal = 8.dp).size(28.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                p.name.ifBlank { str("project.unnamed") },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                shortPath(p.path).ifBlank { str("project.no_path") },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RunStatus(run)
        Box {
            IconButton(onClick = { menu = true }, Modifier.size(28.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = str("project.menu"), Modifier.size(18.dp))
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                MenuItem(str("project.open"), enabled = File(p.path).isDirectory) { menu = false; onOpen() }
                MenuItem(str("project.remove_menu"), enabled = run.action == null) { menu = false; onDelete() }
            }
        }
    }
}

/** Spinner while the project's pipeline runs, then how it ended. */
@Composable
private fun RunStatus(run: ProjectRun) {
    val ok = run.succeeded
    if (run.action != null) {
        val label = str("status.running")
        CircularProgressIndicator(Modifier.size(16.dp).semantics { contentDescription = label }, strokeWidth = 2.dp)
    } else if (ok != null) Icon(
        if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
        contentDescription = if (ok) str("status.succeeded") else str("status.failed"),
        Modifier.size(16.dp),
        tint = if (ok) Color(0xFF6BD98A) else Color(0xFFFF6B6B),
    )
}

/** The app's icon, or a folder when there is none (or it can't be decoded). */
@Composable
private fun ProjectIcon(project: Project, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, project.path, project.icon) {
        value = withContext(Dispatchers.IO) {
            runCatching { project.iconFile()?.let { SkiaImage.makeFromEncoded(it.readBytes()).toComposeImageBitmap() } }.getOrNull()
        }
    }
    image?.let { Image(it, contentDescription = null, modifier, filterQuality = FilterQuality.Medium) }
        ?: Icon(Icons.Outlined.Folder, contentDescription = null, modifier.padding(4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Native file chooser; null when cancelled. */
internal fun chooseFile(title: String, dir: String, extensions: Set<String>): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
        directory = dir.ifBlank { null }
        setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in extensions }
        isVisible = true // blocks until closed
    }
    return dialog.file?.let { File(dialog.directory, it) }
}

/** [path] with the home directory shortened to `~`. */
private fun shortPath(path: String): String {
    val home = System.getProperty("user.home")
    return if (path == home || path.startsWith(home + File.separator)) "~" + path.removePrefix(home) else path
}

/** Only a hint: the whole window accepts dropped folders. */
@Composable
private fun DropHint() {
    val line = MaterialTheme.colorScheme.outline
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .drawBehind {
                drawRoundRect(
                    line,
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .padding(horizontal = 12.dp, vertical = 24.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.DriveFolderUpload, contentDescription = null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
        Text(str("drop.hint"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    }
}

/** What the project is: display name and folder. */
@Composable
private fun SettingsBlock(draft: Project, onChange: (Project) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Field(str("settings.name"), draft.name) { onChange(draft.copy(name = it)) }
        Field(str("settings.path"), draft.path) { onChange(draft.copy(path = it)) }
        Field(
            str("settings.icon"), draft.icon, placeholder = "app/src/main/res/mipmap-*/ic_launcher",
            leading = { ProjectIcon(draft, Modifier.padding(end = 8.dp).size(20.dp)) },
            trailing = {
                DockBarAction(Icons.Default.FolderOpen, str("settings.icon_button")) {
                    chooseFile(str("settings.icon_dialog"), draft.iconFile()?.parent ?: draft.path, setOf("png", "webp", "jpg", "jpeg"))?.let { onChange(draft.copy(icon = draft.iconPath(it))) }
                }
            },
        ) { onChange(draft.copy(icon = it)) }
    }
}

/** What to build, where the APK goes, and what testers are told. */
@Composable
private fun BuildBlock(draft: Project, enabled: Boolean, onChange: (Project) -> Unit, onDetectFlavors: () -> Unit, onHelp: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionCard(str("build.configuration"), {
            TextAction(str("build.rescan"), Icons.Default.Refresh, enabled, onDetectFlavors)
            DockBarAction(Icons.AutoMirrored.Filled.HelpOutline, str("guide.open_flavors"), onClick = onHelp)
        }) {
            VariantPicker(draft, enabled, onChange)
            Field(str("build.task"), draft.gradleTask, mono = true, inline = true) { onChange(draft.copy(gradleTask = it)) }
            AdvancedBuildOptions(draft, onChange)
        }
        SectionCard("Firebase App Distribution") {
            AppPicker(draft, enabled, onChange)
            HorizontalDivider()
            GroupsPicker(draft, enabled, onChange)
            Field(str("firebase.testers"), draft.firebaseTesters) { onChange(draft.copy(firebaseTesters = it)) }
        }
        SectionCard(str("releases.notes")) {
            Field("", draft.releaseNotes, singleLine = false, minLines = 3, mono = true, description = str("releases.notes")) {
                onChange(draft.copy(releaseNotes = it))
            }
        }
    }
}

/** Rarely touched build settings, folded away unless one of them is set. */
@Composable
private fun AdvancedBuildOptions(project: Project, onChange: (Project) -> Unit) {
    var expanded by remember(project.id) { mutableStateOf(project.apkFilter.isNotBlank() || project.signing.enabled || project.signing.gradleConfig.isNotBlank()) }
    Row(
        Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 2.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(
            if (expanded) Icons.Default.ArrowDropDown else Icons.AutoMirrored.Filled.ArrowRight,
            contentDescription = if (expanded) str("common.collapse") else str("common.expand"),
        )
        Text(str("build.advanced"), style = MaterialTheme.typography.titleSmall)
    }
    if (!expanded) return
    Field(str("build.apk_filter"), project.apkFilter) { onChange(project.copy(apkFilter = it)) }

    val s = project.signing
    fun set(new: Signing) = onChange(project.copy(signing = new))
    HorizontalDivider()
    Text(str("build.signing"), style = MaterialTheme.typography.titleSmall)
    Text(str("build.signing_hint"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val configs = remember(project.path) { ProjectAnalyzer.signingConfigs(File(project.path)) }
    if (configs.isNotEmpty() || s.gradleConfig.isNotBlank()) {
        DropdownField(str("build.signing_source"), s.gradleConfig.ifBlank { str("build.signing_manual") }, true) { dismiss ->
            MenuItem(str("build.signing_manual")) { set(s.copy(gradleConfig = "")); dismiss() }
            configs.forEach { (name, c) ->
                MenuItem(if (c.complete) name else str("build.signing_incomplete", name), enabled = c.complete) { set(s.copy(gradleConfig = name)); dismiss() }
            }
        }
    }
    if (s.gradleConfig.isNotBlank()) {
        val c = configs[s.gradleConfig]?.takeIf { it.complete }
        Text(
            if (c != null) str("build.signing_from_gradle", c.storeFile, c.keyAlias) else str("run.signing_missing", s.gradleConfig),
            style = MaterialTheme.typography.bodySmall,
            color = if (c != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
        return
    }
    Field(
        str("build.signing_store"), s.storeFile, mono = true, placeholder = str("build.signing_store_hint"),
        trailing = {
            DockBarAction(Icons.Default.FolderOpen, str("build.signing_store_button")) {
                chooseFile(str("build.signing_store_dialog"), s.storeFile.substringBeforeLast('/', project.path), setOf("jks", "keystore", "ks", "p12"))
                    ?.let { set(s.copy(storeFile = it.path)) }
            }
        },
    ) { set(s.copy(storeFile = it)) }
    if (s.enabled) {
        Field(str("build.signing_store_password"), s.storePassword, secret = true) { set(s.copy(storePassword = it)) }
        Field(str("build.signing_alias"), s.keyAlias, mono = true) { set(s.copy(keyAlias = it)) }
        Field(str("build.signing_key_password"), s.keyPassword, secret = true) { set(s.copy(keyPassword = it)) }
        if (Keyring.available || s.inKeyring) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(s.inKeyring, { set(s.copy(inKeyring = it)) })
            Text(str("build.signing_keyring"), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Releases already in App Distribution for [appId], newest first; a click opens one in the console. */
@Composable
private fun ReleasesBlock(appId: String, tick: Int) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    // Keyed state: a late reply for another app (or before a refresh) lands in discarded state.
    var releases by remember(appId, tick, appLanguage) { mutableStateOf(emptyList<Release>()) }
    var nextPage by remember(appId, tick, appLanguage) { mutableStateOf<String?>(null) }
    var loading by remember(appId, tick, appLanguage) { mutableStateOf(false) }
    var status by remember(appId, tick, appLanguage) { mutableStateOf("") }

    suspend fun load() {
        loading = true
        status = str("releases.loading")
        Releases.list(appId, pageSize = 10, pageToken = nextPage)
            .onSuccess {
                releases = releases + it.releases
                nextPage = it.nextPageToken
                status = if (releases.isEmpty()) str("releases.empty") else ""
            }
            .onFailure { status = it.message ?: str("releases.failed") }
        loading = false
    }

    LaunchedEffect(appId, tick, appLanguage) {
        if (appId.isBlank()) { status = str("releases.no_app"); return@LaunchedEffect }
        delay(400) // the App ID field changes on every keystroke
        load()
    }

    var query by remember(appId) { mutableStateOf("") }
    // ponytail: searches the loaded pages only; use the API's `filter` parameter if histories get long.
    val shown = releases.filter { r -> listOf(r.version, r.build, r.notes).any { it.contains(query.trim(), ignoreCase = true) } }

    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp)) {
        Field(
            "", query, description = str("releases.search"), placeholder = str("releases.search_hint"),
            leading = { Icon(Icons.Default.Search, contentDescription = null, Modifier.padding(end = 8.dp).size(18.dp)) },
        ) { query = it }
        Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
            HorizontalDivider()
            ReleaseRow(
                version = { TableHeader(str("releases.version")) },
                notes = { TableHeader(str("releases.notes")) },
                published = { TableHeader(str("releases.published")) },
            )
            HorizontalDivider()
        }
        LazyColumn(Modifier.weight(1f)) {
            items(shown) { r ->
                ReleaseRow(
                    Modifier.clickable(enabled = r.consoleUri.isNotBlank(), onClickLabel = str("releases.open")) { uriHandler.openUri(r.consoleUri) },
                    version = {
                        Text(r.version, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("#${r.build}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    },
                    notes = { Text(r.notes.trim(), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    published = { Text(publishedAt(r.createTime), style = MaterialTheme.typography.bodySmall, maxLines = 1) },
                )
                HorizontalDivider()
            }
            item {
                val message = status.ifEmpty { if (shown.isEmpty() && releases.isNotEmpty()) str("releases.no_matches") else "" }
                if (message.isNotEmpty()) Text(message, Modifier.padding(6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (nextPage != null && !loading) OutlinedButton(
                    onClick = { scope.launch { load() } },
                    modifier = Modifier.padding(6.dp).height(controlHeight),
                    shape = MaterialTheme.shapes.extraSmall,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) { Text(str("common.load_more")) }
            }
        }
    }
}

/** One line of the builds table; the header uses it too, so the columns line up. */
@Composable
private fun ReleaseRow(
    modifier: Modifier = Modifier,
    version: @Composable () -> Unit,
    notes: @Composable () -> Unit,
    published: @Composable () -> Unit,
) = Row(modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Column(Modifier.width(84.dp)) { version() }
    Box(Modifier.weight(1f)) { notes() }
    Box(Modifier.width(88.dp), contentAlignment = Alignment.CenterEnd) { published() }
}

@Composable
private fun TableHeader(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)

private val thisYear get() = DateTimeFormatter.ofPattern(str("date.this_year"), stringsLocale)
private val otherYear get() = DateTimeFormatter.ofPattern(str("date.other_year"), stringsLocale)

private fun publishedAt(rfc3339: String): String = runCatching {
    val t = Instant.parse(rfc3339).atZone(ZoneId.systemDefault())
    (if (t.year == Year.now().value) thisYear else otherYear).format(t)
}.getOrDefault(rfc3339)

/** Header action of the Build block. While *this* action runs it turns into a red Cancel; while another runs it's disabled. */
@Composable
private fun RunHeaderAction(
    label: String,
    icon: ImageVector,
    thisAction: RunAction,
    activeAction: RunAction?,
    enabled: Boolean,
    onRun: () -> Unit,
    onCancel: () -> Unit,
) {
    if (activeAction != thisAction) return DockBarAction(icon, label, enabled = enabled && activeAction == null, onClick = onRun)
    DockTooltip(str("action.cancel_running", label)) {
        IconButton(onCancel, Modifier.size(24.dp)) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                Icon(Icons.Default.Stop, str("action.cancel_running", label), Modifier.size(10.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Green play button (as in Android Studio) opening a menu of run actions; a cancel spinner while one of them runs. */
@Composable
private fun RunPlayAction(
    actions: List<Triple<RunAction, String, ImageVector>>,
    activeAction: RunAction?,
    enabled: Boolean,
    onRun: (RunAction) -> Unit,
    onCancel: () -> Unit,
) {
    actions.firstOrNull { it.first == activeAction }?.let { (a, label, icon) ->
        return RunHeaderAction(label, icon, a, activeAction, enabled, {}, onCancel)
    }
    var menu by remember { mutableStateOf(false) }
    val on = enabled && activeAction == null
    Box {
        DockTooltip(str("action.run")) {
            IconButton({ menu = true }, Modifier.size(24.dp), enabled = on) {
                Icon(Icons.Default.PlayArrow, str("action.run"), Modifier.size(18.dp), tint = if (on) Color(0xFF59A869) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .38f))
            }
        }
        DropdownMenu(menu, onDismissRequest = { menu = false }) {
            actions.forEach { (a, label, icon) -> DockMenuItem(label, { menu = false; onRun(a) }, leadingIcon = icon) }
        }
    }
}

/** Flavor and build type; both are encoded in the Gradle task. */
@Composable
private fun VariantPicker(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    val flavorLabel = when {
        project.flavors.isEmpty() -> str("build.flavors_none")
        project.flavors.any { it.equals(project.currentFlavor, ignoreCase = true) } -> project.currentFlavor
        else -> str("build.flavor_select")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DropdownField(str("build.flavor"), flavorLabel, enabled && project.flavors.isNotEmpty(), Modifier.weight(1f)) { dismiss ->
            MenuItem(str("build.flavor_no")) { onChange(project.withVariant(flavor = "")); dismiss() }
            project.flavors.forEach { f ->
                MenuItem(f) { onChange(project.withVariant(flavor = f)); dismiss() }
            }
        }
        DropdownField(str("build.type"), project.currentBuildType, enabled, Modifier.weight(1f)) { dismiss ->
            listOf("Release", "Debug").forEach { t -> MenuItem(t) { onChange(project.withVariant(type = t)); dismiss() } }
        }
    }
}

/** Which Firebase app the upload targets: picked by applicationId, or typed as a raw App ID. */
@Composable
private fun AppPicker(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (project.firebaseApps.isNotEmpty()) {
            DropdownField(str("firebase.application_id"), project.currentApp.ifBlank { str("firebase.app_custom") }, enabled, Modifier.weight(1f)) { dismiss ->
                project.firebaseApps.forEach { (pkg, id) ->
                    MenuItem(pkg) { onChange(project.copy(firebaseAppId = id)); dismiss() }
                }
            }
        }
        Field(
            str("firebase.app_id"), project.firebaseAppId, Modifier.weight(1f), mono = true,
            trailing = {
                DockBarAction(Icons.Default.ContentCopy, str("firebase.copy_app_id"), enabled = project.firebaseAppId.isNotBlank()) {
                    clipboard.setText(AnnotatedString(project.firebaseAppId))
                }
            },
        ) { onChange(project.copy(firebaseAppId = it)) }
    }
}

/** Groups fetched per App ID, so switching back and forth doesn't re-run the CLI every time. */
private val groupCache = mutableMapOf<String, List<TesterGroup>>()

/**
 * Tester groups: chips fetched from Firebase (the console is the only place they change), plus
 * manual entry for groups the CLI can't list yet. Loads once per App ID; the refresh
 * button re-reads it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupsPicker(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    val scope = rememberCoroutineScope()
    val appId = project.firebaseAppId
    var available by remember(appId) { mutableStateOf(groupCache[appId]) }
    var status by remember(appId, appLanguage) { mutableStateOf("") }
    var loading by remember(appId, appLanguage) { mutableStateOf(false) }

    fun load() {
        if (appId.isBlank() || loading) return
        loading = true
        status = str("groups.loading")
        scope.launch {
            Groups.list(appId)
                .onSuccess { groupCache[appId] = it; available = it; status = if (it.isEmpty()) str("groups.empty") else "" }
                .onFailure { status = it.message ?: str("groups.failed") }
            loading = false
        }
    }

    LaunchedEffect(appId, appLanguage) { if (available == null) load() }

    val selected = Groups.parse(project.firebaseGroups)
    // Manually typed groups that the fetch didn't return still get a chip, so nothing looks lost.
    val chips = (available.orEmpty().map { it.alias } + selected).distinct()

    // Null = the manual entry is closed.
    var manual by remember(project.id) { mutableStateOf<String?>(null) }
    fun addManual() {
        onChange(project.copy(firebaseGroups = (selected + Groups.parse(manual.orEmpty())).distinct().joinToString(",")))
        manual = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionHeader(str("groups.title")) {
            TextAction(str("groups.refresh"), Icons.Default.Refresh, enabled && !loading && appId.isNotBlank(), ::load)
        }
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Without this every chip reserves a 48dp touch target.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { alias ->
                    val count = available.orEmpty().firstOrNull { it.alias == alias }?.testerCount
                    val on = alias in selected
                    FilterChip(
                        selected = on,
                        enabled = enabled,
                        onClick = { onChange(project.copy(firebaseGroups = Groups.toggle(project.firebaseGroups, alias))) },
                        label = { Text(if (count != null) "$alias · $count" else alias) },
                        leadingIcon = if (on) ({ Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }) else null,
                        modifier = Modifier.height(controlHeight),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled, on,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                            selectedBorderWidth = 1.dp,
                        ),
                    )
                }
            }
        }
        val typed = manual
        if (typed == null) TextAction(str("groups.add_manually"), Icons.Default.Add, enabled) { manual = "" }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(
                "", typed, description = str("groups.alias"),
                modifier = Modifier.weight(1f).onPreviewKeyEvent {
                    val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                    if (enter && it.type == KeyEventType.KeyDown && enabled) addManual()
                    enter
                },
            ) { manual = it }
            TextAction(str("common.add"), Icons.Default.Check, enabled, ::addManual)
            TextAction(str("common.cancel"), Icons.Default.Close) { manual = null }
        }
    }
}

/** Webhook builder: one row per hook — on/off, event, URL, optional `Name: value` headers. */
@Composable
private fun HooksEditor(project: Project, others: List<Project>, enabled: Boolean, onChange: (Project) -> Unit) {
    fun update(i: Int, h: Hook) = onChange(project.copy(hooks = project.hooks.toMutableList().also { it[i] = h }))
    var copying by remember { mutableStateOf(false) }
    if (copying) CopyHooksDialog(others, onCopy = { onChange(project.copy(hooks = project.hooks + it)) }) { copying = false }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton(str("hooks.add"), Icons.Default.Add, enabled) { onChange(project.copy(hooks = project.hooks + Hook())) }
            CompactButton(str("hooks.copy_from"), Icons.Default.ContentCopy, enabled && others.isNotEmpty()) { copying = true }
        }
        project.hooks.forEachIndexed { i, hook ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(hook.enabled, onCheckedChange = { update(i, hook.copy(enabled = it)) }, enabled = enabled)
                DropdownField("", hook.event.name.lowercase(), enabled, Modifier.width(170.dp)) { dismiss ->
                    HookEvent.entries.forEach { e ->
                        MenuItem(e.name.lowercase()) { update(i, hook.copy(event = e)); dismiss() }
                    }
                }
                IconButton(onClick = { onChange(project.copy(hooks = project.hooks.filterIndexed { j, _ -> j != i })) }, enabled = enabled) {
                    Icon(Icons.Default.Delete, contentDescription = str("hooks.remove"))
                }
            }
            Field(str("hooks.url"), hook.url, enabled = enabled) { update(i, hook.copy(url = it)) }
            Field(str("hooks.headers"), hook.headers, singleLine = false) { update(i, hook.copy(headers = it)) }
            Field(
                str("hooks.body"),
                hook.body,
                singleLine = false,
            ) { update(i, hook.copy(body = it)) }
        }
    }
}

/** Pick a project, tick its webhooks, append the ticked ones to the current draft. */
@Composable
private fun CopyHooksDialog(sources: List<Project>, onCopy: (List<Hook>) -> Unit, onDismiss: () -> Unit) {
    var source by remember { mutableStateOf(sources.first()) }
    var picked by remember(source) { mutableStateOf(source.hooks.indices.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("hooks.copy_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DropdownField(str("hooks.copy_source"), source.name, enabled = true, Modifier.fillMaxWidth()) { dismiss ->
                    sources.forEach { p -> MenuItem(p.name) { source = p; dismiss() } }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    source.hooks.forEachIndexed { i, h ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i in picked, onCheckedChange = { picked = if (it) picked + i else picked - i })
                            Text(
                                "${h.event.name.lowercase()} → ${h.url.ifBlank { str("common.none") }}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCopy(source.hooks.filterIndexed { i, _ -> i in picked }); onDismiss() }, enabled = picked.isNotEmpty()) {
                Text(str("hooks.copy_confirm", picked.size))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str("common.cancel")) } },
    )
}

@Composable
private fun LogPane(log: List<LogLine>, modifier: Modifier = Modifier) = TailList(log.size, modifier) { i ->
    val line = log[i]
    Text(
        text = line.text,
        color = colorFor(line),
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
    )
}

/** Dark selectable list of [count] rows that follows the tail until the user scrolls up. */
@Composable
internal fun TailList(count: Int, modifier: Modifier = Modifier, row: @Composable (Int) -> Unit) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Follow the tail until the user scrolls up; reaching the end (or clearing) resumes it. Judged by
    // scroll direction, not by distance to the end: a burst of lines moves the end away on its own.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var last = 0 to 0
        snapshotFlow { Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.canScrollForward) }
            .collect { (index, offset, more) ->
                val movedUp = index < last.first || index == last.first && offset < last.second
                if (!more) follow = true else if (movedUp) follow = false
                last = index to offset
            }
    }
    LaunchedEffect(count) {
        if (follow && count > 0) listState.scrollToItem(count - 1)
    }
    Surface(
        modifier = modifier,
        color = Color(0xFF12141A),
        shape = MaterialTheme.shapes.small,
    ) {
        Box(Modifier.fillMaxSize()) {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 22.dp, bottom = 10.dp),
                ) {
                    items(count) { row(it) }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp),
                // The default thumb is black, i.e. invisible on this background.
                style = LocalScrollbarStyle.current.copy(
                    thickness = 10.dp,
                    unhoverColor = Color.White.copy(alpha = .3f),
                    hoverColor = Color.White.copy(alpha = .6f),
                ),
            )
            if (!follow) FilledTonalIconButton(
                onClick = { follow = true; scope.launch { if (count > 0) listState.scrollToItem(count - 1) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 10.dp).size(32.dp),
            ) { Icon(Icons.Default.ArrowDownward, contentDescription = str("log.scroll_end"), Modifier.size(18.dp)) }
        }
    }
}

private fun colorFor(line: LogLine): Color = when (line) {
    is LogLine.Cmd -> Color(0xFF7FB0FF)
    is LogLine.Info -> Color(0xFFB0B4C0)
    is LogLine.Success -> Color(0xFF6BD98A)
    is LogLine.Failure -> Color(0xFFFF6B6B)
    is LogLine.Out -> Color(0xFFDDE1E8)
}

@Composable
private fun FirebaseStatus(onSetup: () -> Unit) {
    var version by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val result = runCatching {
            val pb = ProcessBuilder(Runner.firebaseBinary(), "--version").redirectErrorStream(true)
            Runner.nodeBinDir()?.let { dir ->
                val env = pb.environment()
                env["PATH"] = dir + java.io.File.pathSeparator + (env["PATH"] ?: "")
            }
            val p = pb.start()
            val out = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            // firebase --version prints just the version; keep the first plausible line.
            out.lineSequence().firstOrNull { it.isNotBlank() && it.first().isDigit() }
                ?: out.lineSequence().firstOrNull().orEmpty()
        }.getOrElse { "" }
        version = result
        checked = true
    }
    val ok = version.isNotBlank()
    Text(
        if (!checked) str("cli.checking") else if (ok) "Firebase CLI $version" else str("cli.missing"),
        style = MaterialTheme.typography.bodySmall,
        color = if (ok) Color(0xFF6BD98A) else Color(0xFFFFB86B),
    )
    if (checked && !ok) TextAction(str("guide.open_setup"), Icons.AutoMirrored.Filled.HelpOutline, onClick = onSetup)
}
