package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.Store
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.io.File

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun App() = MaterialTheme(colorScheme = darkColorScheme()) {
    val scope = rememberCoroutineScope()
    val projects = remember { mutableStateListOf<Project>().apply { addAll(Store.load()) } }
    var selectedId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var draft by remember { mutableStateOf(projects.firstOrNull()) }
    var running by remember { mutableStateOf(false) }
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

    fun run(action: suspend (Project, (LogLine) -> Unit) -> Boolean) {
        val d = draft ?: return
        if (running) return
        saveDraft()
        running = true
        log.clear()
        scope.launch {
            try {
                action(d) { line -> logChannel.trySend(line) }
            } finally {
                running = false
            }
        }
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
                val dupe = projects.any { it.path == p.path && it.firebaseAppId == p.firebaseAppId }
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
                        running = running,
                        log = log,
                        onChange = { draft = it },
                        onSave = { saveDraft() },
                        onDelete = {
                            projects.removeAll { it.id == d.id }
                            persist()
                            draft = projects.firstOrNull()
                            selectedId = draft?.id
                        },
                        onBuild = { run(Runner::build) },
                        onBuildAndDistribute = { run(Runner::buildAndDistribute) },
                        onBuildAndLaunch = { run(Runner::buildAndLaunch) },
                        onDistributeExisting = { run(Runner::distributeExisting) },
                        onClearLog = { log.clear() },
                        onDetectFlavors = {
                            val fl = ProjectAnalyzer.flavorsForProject(File(d.path))
                            draft = d.copy(
                                flavors = fl.map { it.name },
                                flavorAppIds = fl.mapNotNull { f -> f.appId?.let { f.name to it } }.toMap(),
                                flavorGroups = fl.mapNotNull { f -> f.groups?.let { f.name to it } }.toMap(),
                            )
                            saveDraft()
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

@Composable
private fun ProjectDetail(
    draft: Project,
    running: Boolean,
    log: List<LogLine>,
    onChange: (Project) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBuild: () -> Unit,
    onBuildAndDistribute: () -> Unit,
    onBuildAndLaunch: () -> Unit,
    onDistributeExisting: () -> Unit,
    onClearLog: () -> Unit,
    onDetectFlavors: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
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
            Field("Firebase App ID (1:…:android:…)", draft.firebaseAppId) { onChange(draft.copy(firebaseAppId = it)) }
            Field("Tester groups (comma-separated)", draft.firebaseGroups) { onChange(draft.copy(firebaseGroups = it)) }
            Field("Testers emails (comma-separated)", draft.firebaseTesters) { onChange(draft.copy(firebaseTesters = it)) }
            Field("Release notes", draft.releaseNotes, singleLine = false) { onChange(draft.copy(releaseNotes = it)) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSave, enabled = !running) { Text("Save") }
                OutlinedButton(onClick = onDelete, enabled = !running) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onBuild, enabled = !running) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(Modifier.width(4.dp)); Text("Build")
                }
                Button(onClick = onBuildAndDistribute, enabled = !running) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp)); Text("Build & Distribute")
                }
                Button(onClick = onBuildAndLaunch, enabled = !running) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null)
                    Spacer(Modifier.width(4.dp)); Text("Build & Launch")
                }
                OutlinedButton(onClick = onDistributeExisting, enabled = !running) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(Modifier.width(4.dp)); Text("Distribute last APK")
                }
                if (running) {
                    CircularProgressIndicator(Modifier.padding(start = 4.dp).height(24.dp).width(24.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Output", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onClearLog, enabled = !running) {
                Icon(Icons.Default.Clear, contentDescription = null)
                Spacer(Modifier.width(4.dp)); Text("Clear")
            }
        }
        Spacer(Modifier.height(6.dp))
        LogPane(log, Modifier.weight(1f).fillMaxWidth())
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
    LaunchedEffect(log.size) {
        if (log.isNotEmpty()) listState.scrollToItem(log.size - 1)
    }
    Surface(
        modifier = modifier,
        color = Color(0xFF12141A),
        shape = MaterialTheme.shapes.small,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(10.dp),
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
