package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.Groups
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.currentApp
import com.fivesky.fbpublisher.model.Store
import com.fivesky.fbpublisher.build.TesterGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.io.File

/** The long-running pipelines a toolbar button can start; also the id of the active one. */
enum class RunAction { BUILD, DISTRIBUTE, LAUNCH, DISTRIBUTE_EXISTING }

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun App() = MaterialTheme(colorScheme = darkColorScheme()) {
    val scope = rememberCoroutineScope()
    val projects = remember { mutableStateListOf<Project>().apply { addAll(Store.load()) } }
    var selectedId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var draft by remember { mutableStateOf(projects.firstOrNull()) }
    // Non-null while a pipeline runs; names which toolbar button is active (so it shows Cancel).
    var activeAction by remember { mutableStateOf<RunAction?>(null) }
    var runJob by remember { mutableStateOf<Job?>(null) }
    val running = activeAction != null
    val log = remember { mutableStateListOf<LogLine>() }
    val logChannel = remember { Channel<LogLine>(Channel.UNLIMITED) }

    // Drain the log channel onto Compose state, preserving order.
    LaunchedEffect(Unit) {
        for (line in logChannel) log.add(line)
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

    fun run(which: RunAction, action: suspend (Project, (LogLine) -> Unit) -> Boolean) {
        val d = draft ?: return
        if (running) return
        saveDraft()
        log.clear()
        activeAction = which
        runJob = scope.launch {
            try {
                action(d) { line -> logChannel.trySend(line) }
            } catch (c: CancellationException) {
                logChannel.trySend(LogLine.Failure("Cancelled"))
                throw c
            } finally {
                activeAction = null
                runJob = null
            }
        }
    }

    fun cancel() {
        runJob?.cancel()
    }

    // Analyze dropped folders and add project configs (Firebase App ID from google-services.json).
    fun addFromFolders(files: List<File>) {
        log.clear()
        logChannel.trySend(LogLine.Info("Analyzing ${files.size} dropped item(s)…"))
        val added = mutableListOf<Project>()
        for (f in files) {
            val result = ProjectAnalyzer.analyze(f)
            result.messages.forEach { logChannel.trySend(LogLine.Out(it)) }
            for (p in result.projects) {
                val dupe = projects.any { it.path == p.path }
                if (dupe) {
                    logChannel.trySend(LogLine.Info("  already in list: ${p.name}"))
                } else {
                    projects.add(p)
                    added += p
                }
            }
        }
        if (added.isNotEmpty()) {
            persist()
            select(added.last())
            logChannel.trySend(LogLine.Success("Added ${added.size} project(s) — review and Save"))
        } else {
            logChannel.trySend(LogLine.Info("Nothing new added"))
        }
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

    Surface(
        Modifier.fillMaxSize().dragAndDropTarget(
            shouldStartDragAndDrop = { true },
            target = dndTarget,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            // ---- Left: project list ----
            Column(
                Modifier.width(300.dp).fillMaxHeight().padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Projects", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            val p = Project(name = "New project")
                            projects.add(p)
                            persist()
                            select(p)
                        },
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
                Text(
                    "Drag a project folder here to auto-add",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(projects, key = { it.id }) { p ->
                        val selected = p.id == selectedId
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    shape = MaterialTheme.shapes.small,
                                )
                                .clickable { select(p) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                p.name.ifBlank { "(unnamed)" },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                p.path.ifBlank { "no path set" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Divider(Modifier.padding(vertical = 8.dp))
                FirebaseStatus()
            }

            Divider(Modifier.fillMaxHeight().width(1.dp))

            // ---- Right: detail ----
            Box(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                val d = draft
                if (d == null) {
                    Text(
                        "Select a project on the left, or add a new one.",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    ProjectDetail(
                        draft = d,
                        activeAction = activeAction,
                        log = log,
                        onChange = { draft = it },
                        onSave = { saveDraft() },
                        onDelete = {
                            projects.removeAll { it.id == d.id }
                            persist()
                            draft = projects.firstOrNull()
                            selectedId = draft?.id
                        },
                        onBuild = { run(RunAction.BUILD, Runner::build) },
                        onBuildAndDistribute = { run(RunAction.DISTRIBUTE, Runner::buildAndDistribute) },
                        onBuildAndLaunch = { run(RunAction.LAUNCH, Runner::buildAndLaunch) },
                        onDistributeExisting = { run(RunAction.DISTRIBUTE_EXISTING, Runner::distributeExisting) },
                        onCancel = { cancel() },
                        onClearLog = { log.clear() },
                        onDetectFlavors = {
                            val fresh = ProjectAnalyzer.refresh(d)
                            draft = fresh
                            saveDraft()
                            val fl = ProjectAnalyzer.flavorsForProject(File(d.path))
                            if (fresh.firebaseApps.isNotEmpty()) {
                                logChannel.trySend(LogLine.Info("Firebase apps: " + fresh.firebaseApps.keys.joinToString()))
                            }
                            logChannel.trySend(
                                if (fl.isEmpty()) LogLine.Info("No product flavors found in ${d.path}")
                                else LogLine.Success(
                                    "Flavors: " + fl.joinToString { f ->
                                        f.name + (f.appId?.let { " ($it)" } ?: "")
                                    },
                                ),
                            )
                        },
                    )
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
                            "Drop Android project folder(s) here",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectDetail(
    draft: Project,
    activeAction: RunAction?,
    log: List<LogLine>,
    onChange: (Project) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBuild: () -> Unit,
    onBuildAndDistribute: () -> Unit,
    onBuildAndLaunch: () -> Unit,
    onDistributeExisting: () -> Unit,
    onCancel: () -> Unit,
    onClearLog: () -> Unit,
    onDetectFlavors: () -> Unit,
) {
    val running = activeAction != null
    // The form scrolls inside its own share of the window; the log pane keeps a guaranteed slice
    // (draggable) so it stays visible no matter how small the window is.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val available = maxHeight
    val minLog = 90.dp
    val minForm = 120.dp
    var requestedLog by remember { mutableStateOf(260.dp) }
    val logHeight = requestedLog.coerceIn(minLog, maxOf(minLog, available - minForm))

    Column(Modifier.fillMaxSize()) {
        ActionToolbar(
            activeAction = activeAction,
            onBuild = onBuild,
            onBuildAndDistribute = onBuildAndDistribute,
            onBuildAndLaunch = onBuildAndLaunch,
            onDistributeExisting = onDistributeExisting,
            onCancel = onCancel,
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Field("Name", draft.name) { onChange(draft.copy(name = it)) }
            Field("Project path (folder with gradlew)", draft.path) { onChange(draft.copy(path = it)) }
            Field("Gradle task", draft.gradleTask) { onChange(draft.copy(gradleTask = it)) }
            BuildPicker(
                project = draft,
                enabled = !running,
                onChange = onChange,
                onDetect = onDetectFlavors,
            )
            Field("APK name filter (optional)", draft.apkFilter) { onChange(draft.copy(apkFilter = it)) }
            Divider(Modifier.padding(vertical = 4.dp))
            AppPicker(draft, enabled = !running, onChange = onChange)
            Field("Firebase App ID (1:…:android:…)", draft.firebaseAppId) { onChange(draft.copy(firebaseAppId = it)) }
            GroupsPicker(draft, enabled = !running, onChange = onChange)
            Field("Testers emails (comma-separated)", draft.firebaseTesters) { onChange(draft.copy(firebaseTesters = it)) }
            Field("Release notes", draft.releaseNotes, singleLine = false) { onChange(draft.copy(releaseNotes = it)) }
            Divider(Modifier.padding(vertical = 4.dp))
            HooksEditor(draft, enabled = !running, onChange = onChange)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSave, enabled = !running) { Text("Save") }
                OutlinedButton(onClick = onDelete, enabled = !running) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        }

        ResizeHandle { delta -> requestedLog = (requestedLog - delta).coerceAtLeast(minLog) }

        val clipboard = LocalClipboardManager.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Output", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(log.joinToString("\n") { it.text })) },
                enabled = log.isNotEmpty(),
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(4.dp)); Text("Copy")
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onClearLog, enabled = !running) {
                Icon(Icons.Default.Clear, contentDescription = null)
                Spacer(Modifier.width(4.dp)); Text("Clear")
            }
        }
        Spacer(Modifier.height(6.dp))
        LogPane(log, Modifier.height(logHeight).fillMaxWidth())
    }
    }
}

/** Top toolbar holding the build/launch/publish actions. The active one becomes a Cancel button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionToolbar(
    activeAction: RunAction?,
    onBuild: () -> Unit,
    onBuildAndDistribute: () -> Unit,
    onBuildAndLaunch: () -> Unit,
    onDistributeExisting: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = MaterialTheme.shapes.small,
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolbarAction("Build", Icons.Default.Build, false, RunAction.BUILD, activeAction, onBuild, onCancel)
            ToolbarAction("Build & Launch", Icons.Default.PhoneAndroid, false, RunAction.LAUNCH, activeAction, onBuildAndLaunch, onCancel)
            ToolbarAction("Build & Distribute", Icons.Default.PlayArrow, false, RunAction.DISTRIBUTE, activeAction, onBuildAndDistribute, onCancel)
            ToolbarAction("Distribute last APK", Icons.Default.CloudUpload, true, RunAction.DISTRIBUTE_EXISTING, activeAction, onDistributeExisting, onCancel)
        }
    }
}

/**
 * One toolbar action. Idle: a normal (or [outlined]) button. While *this* action runs: a red
 * Cancel button. While a *different* action runs: disabled.
 */
@Composable
private fun ToolbarAction(
    label: String,
    icon: ImageVector,
    outlined: Boolean,
    thisAction: RunAction,
    activeAction: RunAction?,
    onRun: () -> Unit,
    onCancel: () -> Unit,
) {
    when {
        activeAction == thisAction -> Button(
            onClick = onCancel,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
            CircularProgressIndicator(
                Modifier.height(16.dp).width(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onError,
            )
            Spacer(Modifier.width(6.dp)); Text("Cancel")
        }
        outlined -> OutlinedButton(onClick = onRun, enabled = activeAction == null) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(4.dp)); Text(label)
        }
        else -> Button(onClick = onRun, enabled = activeAction == null) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(4.dp)); Text(label)
        }
    }
}

/** Thin grab bar that drags the log pane taller or shorter. [onDrag] receives the delta in dp. */
@Composable
private fun ResizeHandle(onDrag: (Dp) -> Unit) {
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .pointerHoverIcon(PointerIcon(java.awt.Cursor(java.awt.Cursor.N_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(with(density) { dragAmount.y.toDp() })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Divider(Modifier.fillMaxWidth().height(3.dp), color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
private fun BuildPicker(
    project: Project,
    enabled: Boolean,
    onChange: (Project) -> Unit,
    onDetect: () -> Unit,
) {
    // Derive current flavor + build type from the gradle task (e.g. assembleBeekeeperRelease).
    val match = Regex("""assemble(\w*?)(Release|Debug)\b""").find(project.gradleTask)
    val currentFlavor = match?.groupValues?.get(1).orEmpty().replaceFirstChar { it.lowercase() }
    val currentType = match?.groupValues?.get(2) ?: "Release"

    fun composeTask(flavor: String, type: String): String =
        "assemble${flavor.replaceFirstChar { it.uppercase() }}$type"

    fun applyFlavor(flavor: String) {
        var p = project.copy(gradleTask = composeTask(flavor, currentType))
        if (flavor.isNotEmpty()) {
            project.flavorAppIds[flavor]?.let { p = p.copy(firebaseAppId = it) }
            project.flavorGroups[flavor]?.let { g ->
                if (p.firebaseGroups.isBlank()) p = p.copy(firebaseGroups = g)
            }
        }
        onChange(p)
    }

    fun applyType(type: String) = onChange(project.copy(gradleTask = composeTask(currentFlavor, type)))

    val flavorLabel = when {
        project.flavors.isEmpty() -> "none"
        project.flavors.any { it.equals(currentFlavor, ignoreCase = true) } -> currentFlavor
        else -> "select…"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Flavor:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownField(flavorLabel, enabled = enabled && project.flavors.isNotEmpty()) { dismiss ->
            DropdownMenuItem(text = { Text("(no flavor)") }, onClick = { applyFlavor(""); dismiss() })
            project.flavors.forEach { f ->
                val id = project.flavorAppIds[f]
                DropdownMenuItem(
                    text = { Text(if (id != null) "$f   ·   $id" else f) },
                    onClick = { applyFlavor(f); dismiss() },
                )
            }
        }

        Text("Build:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownField(currentType, enabled = enabled) { dismiss ->
            listOf("Release", "Debug").forEach { t ->
                DropdownMenuItem(text = { Text(t) }, onClick = { applyType(t); dismiss() })
            }
        }

        OutlinedButton(onClick = onDetect, enabled = enabled) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Re-scan")
        }
    }
}

/** Which Firebase app (applicationId) of this project the upload targets. */
@Composable
private fun AppPicker(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    if (project.firebaseApps.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Application ID:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownField(project.currentApp.ifBlank { "custom" }, enabled = enabled) { dismiss ->
            project.firebaseApps.forEach { (pkg, id) ->
                DropdownMenuItem(
                    text = { Text("$pkg   ·   $id") },
                    onClick = { onChange(project.copy(firebaseAppId = id)); dismiss() },
                )
            }
        }
    }
}

@Composable
private fun DropdownField(
    label: String,
    enabled: Boolean,
    items: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text(label)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items { expanded = false }
        }
    }
}

/** Groups fetched per App ID, so switching back and forth doesn't re-run the CLI every time. */
private val groupCache = mutableMapOf<String, List<TesterGroup>>()

/**
 * Tester groups: chips fetched from Firebase (the console is the only place they change), plus the
 * raw comma-separated field for groups the CLI can't list yet. Loads once per App ID; the refresh
 * button re-reads it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupsPicker(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    val scope = rememberCoroutineScope()
    val appId = project.firebaseAppId
    var available by remember(appId) { mutableStateOf(groupCache[appId]) }
    var status by remember(appId) { mutableStateOf("") }
    var loading by remember(appId) { mutableStateOf(false) }

    fun load() {
        if (appId.isBlank() || loading) return
        loading = true
        status = "loading…"
        scope.launch {
            Groups.list(appId)
                .onSuccess { groupCache[appId] = it; available = it; status = if (it.isEmpty()) "no groups in this Firebase project" else "" }
                .onFailure { status = it.message ?: "couldn't load groups" }
            loading = false
        }
    }

    LaunchedEffect(appId) { if (available == null) load() }

    val selected = Groups.parse(project.firebaseGroups)
    // Manually typed groups that the fetch didn't return still get a chip, so nothing looks lost.
    val chips = (available.orEmpty().map { it.alias } + selected).distinct()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tester groups", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { load() }, enabled = enabled && !loading && appId.isNotBlank()) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (chips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { alias ->
                    val count = available.orEmpty().firstOrNull { it.alias == alias }?.testerCount
                    FilterChip(
                        selected = alias in selected,
                        enabled = enabled,
                        onClick = { onChange(project.copy(firebaseGroups = Groups.toggle(project.firebaseGroups, alias))) },
                        label = { Text(if (count != null) "$alias ($count)" else alias) },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                }
            }
        }
        Field("Tester groups (comma-separated)", project.firebaseGroups) { onChange(project.copy(firebaseGroups = it)) }
    }
}

/** Webhook builder: one row per hook — on/off, event, URL, optional `Name: value` headers. */
@Composable
private fun HooksEditor(project: Project, enabled: Boolean, onChange: (Project) -> Unit) {
    fun update(i: Int, h: Hook) = onChange(project.copy(hooks = project.hooks.toMutableList().also { it[i] = h }))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Webhooks", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { onChange(project.copy(hooks = project.hooks + Hook())) }, enabled = enabled) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp)); Text("Add hook")
            }
        }
        project.hooks.forEachIndexed { i, hook ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(hook.enabled, onCheckedChange = { update(i, hook.copy(enabled = it)) }, enabled = enabled)
                DropdownField(hook.event.name.lowercase(), enabled = enabled) { dismiss ->
                    HookEvent.entries.forEach { e ->
                        DropdownMenuItem(text = { Text(e.name.lowercase()) }, onClick = { update(i, hook.copy(event = e)); dismiss() })
                    }
                }
                OutlinedTextField(
                    value = hook.url,
                    onValueChange = { update(i, hook.copy(url = it)) },
                    label = { Text("URL (POST, JSON)") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onChange(project.copy(hooks = project.hooks.filterIndexed { j, _ -> j != i })) }, enabled = enabled) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove hook")
                }
            }
            Field("Headers (one per line, Name: value)", hook.headers, singleLine = false) { update(i, hook.copy(headers = it)) }
            Field(
                "JSON body (optional — blank sends the default; {event} {project} {task} {appId} {message} {apk} {timestamp})",
                hook.body,
                singleLine = false,
            ) { update(i, hook.copy(body = it)) }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LogPane(log: List<LogLine>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    // Follow the tail only while the user is already there — otherwise new lines would yank the
    // view away mid-scroll or mid-selection.
    LaunchedEffect(log.size) {
        if (log.isEmpty()) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastVisible >= log.size - 3) listState.scrollToItem(log.size - 1)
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
                    items(log) { line ->
                        Text(
                            text = line.text,
                            color = colorFor(line),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp),
            )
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
private fun FirebaseStatus() {
    var status by remember { mutableStateOf("Checking firebase CLI…") }
    var ok by remember { mutableStateOf(false) }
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
        if (result.isNotBlank()) {
            ok = true
            status = "firebase CLI $result"
        } else {
            ok = false
            status = "firebase CLI not found — run: npm i -g firebase-tools"
        }
    }
    Text(
        status,
        style = MaterialTheme.typography.bodySmall,
        color = if (ok) Color(0xFF6BD98A) else Color(0xFFFFB86B),
    )
}
