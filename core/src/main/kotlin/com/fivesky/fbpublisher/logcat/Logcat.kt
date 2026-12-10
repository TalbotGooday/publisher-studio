package com.fivesky.fbpublisher.logcat

import com.fivesky.fbpublisher.build.Runner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** One `logcat -v threadtime` line. [process] is set on the synthetic "process started/ended" rows. */
data class LogcatEntry(
    val time: String,
    val pid: Int,
    val tid: Int,
    val level: Char,
    val tag: String,
    val message: String,
    val process: ProcessEvent? = null,
)

data class ProcessEvent(val started: Boolean, val name: String)

private const val LEVELS = "VDIWEF"

/** Severity rank for [LogcatEntry.level]: V=0 … F=5 (A, "assert", counts as F). */
fun levelRank(level: Char): Int = if (level == 'A') 5 else LEVELS.indexOf(level.uppercaseChar())

private val THREADTIME = Regex("""^(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEFA])\s+(.*?)\s*: ?(.*)$""")

/** A threadtime line, or null for the rest (`--------- beginning of main`, adb noise). */
fun parseLogcat(line: String): LogcatEntry? = THREADTIME.matchEntire(line)?.destructured?.let { (time, pid, tid, level, tag, msg) ->
    LogcatEntry(time, pid.toInt(), tid.toInt(), level[0], tag, msg)
}

private val START = Regex("""Start proc (\d+):([^/\s]+)/""")
private val KILL = Regex("""Killing (\d+):([^/\s]+)/""")
private val DIED = Regex("""Process (\S+) \(pid (\d+)\) has died""")

/**
 * The pids of [pkg]'s processes (the main one and `pkg:service` ones), followed across restarts
 * through ActivityManager's start/kill lines — what a fixed `--pid` can't do.
 */
class AppPids(private val pkg: String, initial: Collection<Int> = emptyList()) {
    val pids: MutableSet<Int> = initial.toMutableSet()

    private fun ours(process: String) = process == pkg || process.startsWith("$pkg:")

    /** [e] if it belongs to the app, a process row if it starts/ends one of its processes, else null. */
    fun filter(e: LogcatEntry): LogcatEntry? {
        if (e.tag == "ActivityManager") {
            START.find(e.message)?.destructured?.let { (pid, name) ->
                if (ours(name)) return e.copy(pid = pid.toInt(), process = ProcessEvent(true, name)).also { pids += it.pid }
            }
            (KILL.find(e.message)?.destructured?.let { (pid, name) -> pid to name }
                ?: DIED.find(e.message)?.destructured?.let { (name, pid) -> pid to name })
                ?.let { (pid, name) ->
                    if (ours(name) && pids.remove(pid.toInt())) return e.copy(pid = pid.toInt(), process = ProcessEvent(false, name))
                }
        }
        return e.takeIf { it.pid in pids }
    }
}

/**
 * Android Studio-style query: terms separated by spaces, all must hold. Keys: `tag:`, `message:` (`msg:`),
 * `pid:`, `tid:`, `level:` (minimum, e.g. `level:W`), `line:` (the whole `time pid tid level tag: message` line).
 * `key~:regex` matches a regex instead of a substring; a bare `~:regex` tries tag and message. `-term` negates,
 * a bare word matches tag or message. `"double quotes"` keep spaces in a value. Case is ignored.
 * Positive terms with the same key are alternatives: `tag:A tag:B` shows both tags. Full rules: guides/logcat.md.
 */
class LogcatFilter(query: String) {
    private class Term(val key: String, val negate: Boolean, val test: (String) -> Boolean)

    private val terms: List<Term> = tokenize(query).mapNotNull { raw ->
        val negate = raw.startsWith("-") && raw.length > 1
        val t = if (negate) raw.substring(1) else raw
        val m = TERM.matchEntire(t)
        val key = m?.groupValues?.get(1)?.lowercase()?.let { if (it == "msg") "message" else it }?.ifEmpty { "text" } ?: "text"
        val value = m?.groupValues?.get(3) ?: t
        if (value.isEmpty()) return@mapNotNull null // a half-typed `tag:` filters nothing yet
        val test: (String) -> Boolean = when {
            key == "level" -> levelRank(value[0]).let { min -> { lvl: String -> levelRank(lvl[0]) >= min } }
            m?.groupValues?.get(2) == "~" -> runCatching { Regex(value, RegexOption.IGNORE_CASE) }
                .getOrElse { Regex(Regex.escape(value), RegexOption.IGNORE_CASE) }
                .let { re -> { s: String -> re.containsMatchIn(s) } }
            key == "pid" || key == "tid" -> { s: String -> s == value }
            else -> { s: String -> s.contains(value, ignoreCase = true) }
        }
        Term(key, negate, test)
    }
    private val alternatives = terms.filter { !it.negate }.groupBy { it.key }.values
    private val exclusions = terms.filter { it.negate }

    val isEmpty: Boolean get() = terms.isEmpty()

    private fun Term.hits(e: LogcatEntry): Boolean = when (key) {
        "tag" -> test(e.tag)
        "message" -> test(e.message)
        "pid" -> test(e.pid.toString())
        "tid" -> test(e.tid.toString())
        "level" -> test(e.level.toString())
        "line" -> test("${e.time} ${e.pid} ${e.tid} ${e.level} ${e.tag}: ${e.message}")
        else -> test(e.tag) || test(e.message)
    }

    /** Process rows always pass: they're the landmarks between runs. */
    fun matches(e: LogcatEntry): Boolean = e.process != null ||
        alternatives.all { group -> group.any { it.hits(e) } } && exclusions.none { it.hits(e) }

    private companion object {
        val TERM = Regex("""^(tag|message|msg|pid|tid|level|line|)(~?):(.*)$""", RegexOption.IGNORE_CASE)

        /** Splits on spaces outside double quotes and drops the quotes; `\"` is a literal quote. */
        fun tokenize(query: String): List<String> {
            val out = mutableListOf<String>()
            val cur = StringBuilder()
            var quoted = false
            var any = false // "" is a token too
            var i = 0
            while (i < query.length) {
                val c = query[i]
                when {
                    c == '\\' && i + 1 < query.length && query[i + 1] == '"' -> { cur.append('"'); i++ }
                    c == '"' -> { quoted = !quoted; any = true }
                    c.isWhitespace() && !quoted -> { if (cur.isNotEmpty() || any) out += cur.toString(); cur.clear(); any = false }
                    else -> cur.append(c)
                }
                i++
            }
            if (cur.isNotEmpty() || any) out += cur.toString()
            return out.filter { it != "-" }
        }
    }
}

object Logcat {
    /** Current pids of [pkg] on [serial]; empty when it isn't running. */
    fun pidsOf(serial: String, pkg: String): List<Int> = runCatching {
        val p = ProcessBuilder(Runner.adbBinary(), "-s", serial, "shell", "pidof", pkg).redirectErrorStream(true).start()
        p.inputStream.bufferedReader().readText().trim().split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }.also { p.waitFor() }
    }.getOrDefault(emptyList())

    /** applicationIds of the apps running on [serial] (`pkg:service` folded into `pkg`), sorted. */
    fun packages(serial: String): List<String> = runCatching {
        val p = ProcessBuilder(Runner.adbBinary(), "-s", serial, "shell", "ps", "-A", "-o", "USER,NAME").redirectErrorStream(true).start()
        parsePackages(p.inputStream.bufferedReader().readText()).also { p.waitFor() }
    }.getOrDefault(emptyList())

    private val APP_USER = Regex("""u\d+_a\d+""")

    /** `ps -o USER,NAME` output → processes of installed apps (users `u0_a123`): no HALs, daemons or kernel threads. */
    internal fun parsePackages(ps: String): List<String> = ps.lineSequence().drop(1)
        .map { it.trim().split(Regex("\\s+")) }
        .filter { it.size == 2 && APP_USER.matches(it[0]) }
        .map { it[1].substringBefore(':') }
        .distinct().sorted().toList()

    /**
     * The device log from the start of its buffer, live. With [pkg] only that app's lines (followed
     * across restarts) plus process start/end rows. Completes when the device goes away; cancelling kills adb.
     */
    fun stream(serial: String, pkg: String?): Flow<LogcatEntry> = channelFlow {
        val pids = pkg?.let { AppPids(it, pidsOf(serial, it)) }
        val proc = ProcessBuilder(Runner.adbBinary(), "-s", serial, "logcat", "-v", "threadtime")
            .redirectErrorStream(true).start()
        launch {
            runCatching {
                proc.inputStream.bufferedReader().forEachLine { line ->
                    val e = parseLogcat(line) ?: return@forEachLine
                    (if (pids == null) e else pids.filter(e))?.let { trySendBlocking(it) }
                }
            }
            channel.close()
        }
        awaitClose { proc.destroy() }
    }.flowOn(Dispatchers.IO)
}
