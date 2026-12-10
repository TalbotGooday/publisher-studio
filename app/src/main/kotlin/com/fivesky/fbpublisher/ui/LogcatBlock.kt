package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.fivesky.docking.DockBarAction
import com.fivesky.docking.DockMenuItem
import com.fivesky.fbpublisher.model.Store
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.logcat.Logcat
import com.fivesky.fbpublisher.logcat.LogcatEntry
import com.fivesky.fbpublisher.logcat.LogcatFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Entries kept per session; the oldest go first. */
private const val MAX_ENTRIES = 50_000
private const val MAX_HISTORY = 20

/** Optional parts of a row; the message is always shown. [name] is persisted in settings.json — don't rename. */
internal enum class LogcatColumn { TIME, PID, TAG, LEVEL }

@Composable
private fun LogcatColumn.label() = when (this) {
    LogcatColumn.TIME -> str("logcat.col_time")
    LogcatColumn.PID -> str("logcat.col_pid")
    LogcatColumn.TAG -> str("logcat.col_tag")
    LogcatColumn.LEVEL -> str("logcat.col_level")
}

/**
 * A live `adb logcat` session. Lives in [App], not in the panel, so the log keeps flowing while the
 * panel is hidden. Device or package change = a new session from the start of the device buffer.
 */
internal class LogcatState(private val scope: CoroutineScope) {
    var devices by mutableStateOf(emptyList<Runner.Device>())
        private set
    var device by mutableStateOf<Runner.Device?>(null)
    /** applicationId to follow; blank = the whole device. */
    var pkg by mutableStateOf("")
    private var queryText by mutableStateOf("")
    var query: String
        get() = queryText
        set(q) { queryText = q; filter = LogcatFilter(q); refilter() }
    var paused by mutableStateOf(false)
        private set
    var streaming by mutableStateOf(false)
        private set
    /** Running apps for the package picker; filled when it opens. */
    var processes by mutableStateOf(emptyList<String>())
        private set
    var hidden by mutableStateOf(Store.loadSettings().logcatHidden.mapNotNull { n -> LogcatColumn.entries.find { it.name == n } }.toSet())
        private set
    /** Filters used lately, newest first. */
    var history by mutableStateOf(Store.loadSettings().logcatFilters)
        private set
    /** What the list shows: [all] through [filter] (frozen while [paused]). */
    val shown = mutableStateListOf<LogcatEntry>()

    private val all = ArrayDeque<LogcatEntry>()
    private var filter = LogcatFilter("")
    private var job: Job? = null
    private var session: Pair<String, String>? = null

    suspend fun refreshDevices() {
        devices = withContext(Dispatchers.IO) { Runner.devices() }
        if (device !in devices) device = devices.firstOrNull()
    }

    suspend fun refreshProcesses() {
        processes = device?.serial?.let { withContext(Dispatchers.IO) { Logcat.packages(it) } }.orEmpty()
    }

    fun toggle(column: LogcatColumn) {
        hidden = if (column in hidden) hidden - column else hidden + column
        Store.saveSettings(Store.loadSettings().copy(logcatHidden = hidden.map { it.name }.toSet()))
    }

    /** Put [q] on top of [history]. */
    fun keep(q: String) {
        val t = q.trim()
        if (t.isEmpty() || history.firstOrNull() == t) return
        saveHistory((listOf(t) + (history - t)).take(MAX_HISTORY))
    }

    fun clearHistory() = saveHistory(emptyList())

    private fun saveHistory(h: List<String>) {
        history = h
        Store.saveSettings(Store.loadSettings().copy(logcatFilters = h))
    }

    /** (Re)start unless the session for this device and package is already running. */
    fun ensure(force: Boolean = false) {
        val serial = device?.serial ?: return stop()
        val key = serial to pkg.trim()
        if (!force && key == session && streaming) return
        stop()
        clear()
        session = key
        streaming = true
        val pending = ArrayList<LogcatEntry>()
        job = scope.launch {
            // Batch every 100 ms so a chatty device doesn't recompose per line.
            val flusher = launch { while (isActive) { delay(100); flush(pending) } }
            try {
                withContext(Dispatchers.IO) {
                    Logcat.stream(serial, key.second.ifBlank { null }).collect { synchronized(pending) { pending += it } }
                }
                flush(pending) // the device went away: keep its last lines
            } finally {
                flusher.cancel()
                // A cancelled session must not touch the one that replaced it.
                if (job === coroutineContext.job) streaming = false
            }
        }
    }

    fun stop() { job?.cancel(); job = null; streaming = false }

    fun clear() { all.clear(); shown.clear() }

    fun togglePause() { paused = !paused; if (!paused) refilter() }

    // ponytail: rescans up to MAX_ENTRIES on the UI thread; move to Dispatchers.Default if typing a filter stutters.
    private fun refilter() {
        if (paused) return
        shown.clear()
        shown.addAll(if (filter.isEmpty) all else all.filter(filter::matches))
    }

    private fun flush(pending: ArrayList<LogcatEntry>) {
        val batch = synchronized(pending) { pending.toList().also { pending.clear() } }
        if (batch.isEmpty()) return
        all.addAll(batch)
        if (!paused) shown.addAll(batch.filter(filter::matches))
        // Trim in chunks: removing from the head of a state list is O(n).
        if (all.size > MAX_ENTRIES * 11 / 10) {
            val dropped = List(all.size - MAX_ENTRIES) { all.removeFirst() }
            if (!paused) shown.removeRange(0, dropped.count(filter::matches).coerceAtMost(shown.size))
        }
    }

    /** The shown rows as plain text, with the same columns as on screen. */
    fun text(): String = shown.joinToString("\n") { it.styled(hidden).text }
}

private fun levelColor(level: Char): Color = when (level) {
    'V' -> Color(0xFF8A8F9C)
    'D' -> Color(0xFF7FB0FF)
    'I' -> Color(0xFF6BD98A)
    'W' -> Color(0xFFFFB86B)
    else -> Color(0xFFFF6B6B)
}

private fun LogcatEntry.styled(hidden: Set<LogcatColumn>): AnnotatedString = buildAnnotatedString {
    fun show(c: LogcatColumn) = c !in hidden
    val p = process
    if (p != null) {
        withStyle(SpanStyle(color = Color(0xFFC792EA), fontWeight = FontWeight.Bold)) {
            if (show(LogcatColumn.TIME)) append("$time  ")
            append("── ")
            append(if (p.started) str("logcat.process_started", p.name, pid) else str("logcat.process_ended", p.name, pid))
            append(" ──")
        }
        return@buildAnnotatedString
    }
    val dim = Color(0xFF6C7280)
    if (show(LogcatColumn.TIME)) withStyle(SpanStyle(color = dim)) { append("$time ") }
    if (show(LogcatColumn.PID)) withStyle(SpanStyle(color = dim)) { append("${"%5d".format(pid)}-${"%-5d".format(tid)} ") }
    if (show(LogcatColumn.TAG)) withStyle(SpanStyle(color = Color(0xFFB0B4C0))) { append(tag.take(23).padEnd(23) + " ") }
    val c = levelColor(level)
    if (show(LogcatColumn.LEVEL)) {
        withStyle(SpanStyle(color = Color(0xFF12141A), background = c, fontWeight = FontWeight.Bold)) { append(" $level ") }
        append(' ')
    }
    withStyle(SpanStyle(color = if (level == 'V' || level == 'D' || level == 'I') Color(0xFFDDE1E8) else c)) { append(message) }
}

@Composable
internal fun LogcatBlock(state: LogcatState) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { state.refreshDevices() }
    // Debounced: typing a package name shouldn't restart adb per keystroke.
    LaunchedEffect(state.device, state.pkg) { delay(400); state.ensure() }
    // A filter left alone for 2 s counts as used (Enter records it at once).
    LaunchedEffect(state.query) { delay(2000); state.keep(state.query) }

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        DropdownField(str("logcat.device"), state.device?.name ?: str("logcat.no_device"), enabled = true, Modifier.width(200.dp)) { dismiss ->
            state.devices.forEach { d -> MenuItem("${d.name} (${d.serial})") { state.device = d; dismiss() } }
            MenuItem(str("common.refresh")) { dismiss(); scope.launch { state.refreshDevices() } }
        }
        // While the field holds a full name, offer every app; while typing, the matching ones.
        val apps = state.processes.let { all -> if (state.pkg in all) all else all.filter { it.contains(state.pkg.trim(), ignoreCase = true) } }
        SuggestField(
            str("logcat.package"), state.pkg, Modifier.width(260.dp), str("logcat.package_hint"), apps,
            onOpen = { scope.launch { state.refreshProcesses() } },
            onValueChange = { state.pkg = it },
            header = { dismiss -> MenuItem(str("logcat.whole_device")) { state.pkg = ""; dismiss() } },
        )
        SuggestField(
            str("logcat.filter"), state.query, Modifier.weight(1f).onPreviewKeyEvent { e ->
                (e.type == KeyEventType.KeyDown && e.key == Key.Enter).also { if (it) state.keep(state.query) }
            },
            str("logcat.filter_hint"), state.history,
            onValueChange = { state.query = it },
            footer = { dismiss -> if (state.history.isNotEmpty()) MenuItem(str("logcat.clear_history")) { state.clearHistory(); dismiss() } },
        )
    }
    if (!state.streaming) {
        Text(if (state.device == null) str("logcat.no_device_hint") else str("logcat.stopped"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val hidden = state.hidden
    TailList(state.shown.size, Modifier.fillMaxWidth().weight(1f)) { i ->
        val e = state.shown[i]
        Text(remember(e, hidden) { e.styled(hidden) }, fontFamily = FontFamily.Monospace, fontSize = 12.sp, softWrap = true)
    }
}

/** Text field whose arrow opens [options] (picking one replaces the text), with optional [header]/[footer] items. */
@Composable
private fun SuggestField(
    label: String,
    value: String,
    modifier: Modifier,
    placeholder: String,
    options: List<String>,
    onOpen: () -> Unit = {},
    header: @Composable (dismiss: () -> Unit) -> Unit = {},
    footer: @Composable (dismiss: () -> Unit) -> Unit = {},
    onValueChange: (String) -> Unit,
) = BoxWithConstraints(modifier) {
    var open by remember { mutableStateOf(false) }
    val width = maxWidth
    Field(
        label, value, Modifier.fillMaxWidth(), mono = true, placeholder = placeholder,
        trailing = {
            Icon(
                Icons.Default.ArrowDropDown, str("logcat.suggestions"),
                Modifier.size(20.dp).clip(MaterialTheme.shapes.extraSmall).clickable { onOpen(); open = true },
            )
        },
        onValueChange = onValueChange,
    )
    DropdownMenu(open, { open = false }, Modifier.widthIn(min = width).heightIn(max = 400.dp)) {
        val dismiss = { open = false }
        header(dismiss)
        if (options.isEmpty()) MenuItem(str("common.none"), enabled = false) {}
        options.take(200).forEach { o -> MenuItem(o) { onValueChange(o); dismiss() } }
        footer(dismiss)
    }
}

/** Toolbar button with a menu of the columns to show. */
@Composable
internal fun LogcatColumnsAction(state: LogcatState) = Box {
    var open by remember { mutableStateOf(false) }
    DockBarAction(Icons.Default.ViewColumn, str("logcat.columns")) { open = true }
    DropdownMenu(open, { open = false }) {
        LogcatColumn.entries.forEach { c -> DockMenuItem(c.label(), { state.toggle(c) }, selected = c !in state.hidden) }
    }
}
