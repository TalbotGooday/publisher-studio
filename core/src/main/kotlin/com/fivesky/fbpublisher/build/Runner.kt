package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.analyze.ProjectAnalyzer
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.bundleTask
import com.fivesky.fbpublisher.model.isProductionTrack
import com.fivesky.fbpublisher.model.playPackageName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** A single line of output emitted while running a pipeline. */
sealed interface LogLine {
    val text: String

    data class Cmd(override val text: String) : LogLine
    data class Out(override val text: String) : LogLine
    data class Info(override val text: String) : LogLine
    data class Success(override val text: String) : LogLine
    data class Failure(override val text: String) : LogLine
}

object Runner {

    /** Emit [line], fire [event]'s webhooks, and return whether it was a success. */
    private suspend fun report(project: Project, event: HookEvent, line: LogLine, onLine: (LogLine) -> Unit, apk: File? = null): Boolean {
        onLine(line)
        Hooks.fire(project, event, line.text, apk, onLine)
        return line is LogLine.Success
    }

    /** Resolve the firebase CLI, tolerating a PATH that lacks the npm global bin dir. */
    fun firebaseBinary(): String {
        val candidates = listOf(
            File(System.getProperty("user.home"), ".npm-global/bin/firebase"),
            File("/usr/local/bin/firebase"),
            File("/opt/homebrew/bin/firebase"), // macOS: GUI apps don't get Homebrew's PATH
            File("/usr/bin/firebase"),
        )
        return candidates.firstOrNull { it.canExecute() }?.absolutePath ?: "firebase"
    }

    /** `firebase --version`, or null when the CLI is missing or can't run (e.g. Node too old). */
    fun firebaseVersion(): String? = runCatching {
        val pb = ProcessBuilder(firebaseBinary(), "--version").redirectErrorStream(true)
        nodeBinDir()?.let { dir -> pb.environment().compute("PATH") { _, old -> dir + File.pathSeparator + (old ?: "") } }
        val p = pb.start()
        val out = p.inputStream.bufferedReader().readText().trim()
        out.lines().last().takeIf { p.waitFor() == 0 }
    }.getOrNull()

    private fun nodeMajor(node: File): Int = runCatching {
        val p = ProcessBuilder(node.absolutePath, "--version").redirectErrorStream(true).start()
        val v = p.inputStream.bufferedReader().readText().trim().removePrefix("v")
        p.waitFor()
        v.substringBefore('.').toInt()
    }.getOrDefault(-1)

    /**
     * firebase-tools 15+ requires Node >= 20. The `node` on the app's PATH may be older, so if
     * needed we locate a newer Node (nvm / fnm / gradle-managed) and prepend its bin dir to the
     * child process PATH. Returns null when the default node is already recent enough.
     */
    fun nodeBinDir(): String? {
        val onPath = runCatching {
            val p = ProcessBuilder("node", "--version").redirectErrorStream(true).start()
            val v = p.inputStream.bufferedReader().readText().trim().removePrefix("v")
            p.waitFor()
            v.substringBefore('.').toIntOrNull() ?: -1
        }.getOrDefault(-1)
        if (onPath >= 20) return null

        val home = System.getProperty("user.home")
        val roots = listOf(
            File(home, ".nvm/versions/node") to "bin",
            File(home, ".gradle/nodejs") to "bin",
            File(home, ".fnm/node-versions") to "installation/bin",
        )
        return roots
            .flatMap { (root, sub) -> root.listFiles()?.map { File(it, sub) } ?: emptyList() }
            .filter { File(it, "node").canExecute() }
            .map { it to nodeMajor(File(it, "node")) }
            .filter { it.second >= 20 }
            .maxByOrNull { it.second }
            ?.first?.absolutePath
    }

    /**
     * Run [command] in [workingDir], streaming merged stdout/stderr through [onLine].
     *
     * Suspend so it can honour coroutine cancellation (the Cancel button). The stdout read blocks
     * and never returns on its own, so the wait runs in [runInterruptible]: cancelling the job
     * interrupts that thread, the `finally` force-destroys the child, and destroying it closes the
     * stream, which unblocks the reader coroutine.
     */
    private suspend fun exec(
        command: List<String>,
        workingDir: File,
        onLine: (LogLine) -> Unit,
        prependPath: String? = null,
        shown: List<String> = command,
    ): Int = coroutineScope {
        onLine(LogLine.Cmd("\$ ${shown.joinToString(" ")}"))
        val pb = ProcessBuilder(command)
            .directory(workingDir)
            .redirectErrorStream(true)
        if (prependPath != null) {
            val env = pb.environment()
            env["PATH"] = prependPath + File.pathSeparator + (env["PATH"] ?: "")
            onLine(LogLine.Info(str("run.node", prependPath)))
        }
        val process = pb.start()
        val reader = launch(Dispatchers.IO) {
            process.inputStream.bufferedReader().forEachLine { onLine(LogLine.Out(it)) }
        }
        try {
            val code = runInterruptible(Dispatchers.IO) { process.waitFor() }
            reader.join()
            code
        } finally {
            if (process.isAlive) {
                // Kill descendants too: a child (gradle worker, sleep, adb helper) can keep the
                // stdout pipe open, so the reader would otherwise block until it exits on its own.
                val descendants = process.descendants().toList()
                process.destroyForcibly()
                descendants.forEach { it.destroyForcibly() }
            }
        }
    }

    /** Every APK under build/outputs matching [Project.apkFilter], newest first. */
    private fun apkCandidates(project: Project): List<File> {
        val root = File(project.path)
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .onEnter { it.name != ".git" }
            .filter {
                it.isFile &&
                    it.extension.equals("apk", ignoreCase = true) &&
                    it.path.replace('\\', '/').contains("/build/outputs/") &&
                    (project.apkFilter.isBlank() || it.name.contains(project.apkFilter))
            }
            .sortedByDescending { it.lastModified() }
            .toList()
    }

    /** Newest APK produced under build/outputs, optionally filtered by [Project.apkFilter]. */
    fun findApk(project: Project, notBefore: Long): File? =
        apkCandidates(project).firstOrNull { it.lastModified() >= notBefore - 5_000 }

    /**
     * Locate the APK after a build started at [start]. Prefers one this build wrote, but falls back
     * to the newest existing APK — Gradle leaves the file untouched when the task is UP-TO-DATE,
     * so "build succeeded" does not imply a freshly stamped artifact.
     */
    private fun locateBuiltApk(project: Project, start: Long, onLine: (LogLine) -> Unit): File? {
        findApk(project, start)?.let { return it }
        // Match the variant the task asked for, so an up-to-date release build never falls back to
        // a stale debug APK sitting elsewhere in the tree.
        val variant = Regex("""assemble(\w*?)(Release|Debug)\b""").find(project.gradleTask)
        val words = listOfNotNull(variant?.groupValues?.get(1), variant?.groupValues?.get(2))
            .filter { it.isNotBlank() }
            .map { it.lowercase() }
        val stale = apkCandidates(project).firstOrNull { apk ->
            val path = apk.path.replace('\\', '/').lowercase()
            words.all { it in path }
        } ?: return null
        onLine(LogLine.Info(str("run.apk_up_to_date")))
        return stale
    }

    /**
     * The App Bundle [Project.gradleTask] (a `bundle…` task) wrote: `<module>/build/outputs/bundle/<variant>/x.aab`.
     * Publishing the wrong one is worse than failing, so the variant folder must match exactly and
     * several modules producing the same variant is an error rather than a guess.
     */
    internal fun findBundle(project: Project, notBefore: Long): Result<File> = runCatching {
        val root = File(project.path)
        val (modulePath, variant) = Regex("""(\S*:)?bundle(\w+)""").find(project.gradleTask)?.destructured
            ?: error(str("run.not_bundle_task", project.gradleTask))
        // ":us:app:bundleRelease" → us/app; a module remapped in settings.gradle falls back to the whole project.
        val module = File(root, modulePath.trim(':').replace(':', '/')).takeIf { it.isDirectory } ?: root
        val all = module.walkTopDown()
            .onEnter { it.name != ".git" }
            .filter {
                it.isFile && it.extension.equals("aab", ignoreCase = true) &&
                    it.parentFile.name.equals(variant, ignoreCase = true) &&
                    it.invariantSeparatorsPath.contains("/outputs/bundle/")
            }
            .toList()
        // An up-to-date task leaves the file untouched, so "nothing fresh" still means the existing one is right.
        val bundles = all.filter { it.lastModified() >= notBefore - 5_000 }.ifEmpty { all }
            .groupBy { it.parentFile }.values.map { dir -> dir.maxBy { it.lastModified() } }
        when (bundles.size) {
            0 -> error(str("run.no_aab", variant.replaceFirstChar { it.lowercase() }))
            1 -> bundles.single()
            else -> error(str("run.several_bundles", project.gradleTask.substringAfterLast(':')) + "\n" +
                bundles.joinToString("\n") { it.path })
        }
    }

    /**
     * Build the release App Bundle and publish it to [Project.playTrack] on Google Play.
     * On a production track the release stays a draft unless [rollout] is set.
     */
    suspend fun buildAndPublish(project: Project, rollout: Boolean = false, play: Play = Play(), onLine: (LogLine) -> Unit): Boolean {
        val track = project.playTrack.trim()
        val draft = project.playDraft || isProductionTrack(track) && !rollout
        suspend fun fail(message: String, aab: File? = null) =
            report(project, HookEvent.UPLOAD_FAILED, LogLine.Failure(message), onLine, aab)

        val task = project.bundleTask
            ?: return fail(str("run.no_bundle_task", project.gradleTask))
        if (track.isEmpty()) return fail(str("run.no_track"))
        if (project.playNotes.trim().length > Play.MAX_NOTES) return fail(str("run.notes_too_long", Play.MAX_NOTES))

        // Ask Play before the build: a wrong key or track shouldn't cost a ten-minute Gradle run.
        onLine(LogLine.Info(str("run.play_checking", project.playPackageName.ifBlank { str("run.no_package") })))
        val tracks = play.tracks(project).getOrElse { return fail("Google Play: ${it.message ?: it}") }
        if (track !in tracks && track !in Play.DEFAULT_TRACKS) return fail(str("run.unknown_track", track, tracks.joinToString()))

        val bundled = project.copy(gradleTask = task)
        val start = System.currentTimeMillis()
        if (!build(bundled, onLine)) return false
        val aab = withContext(Dispatchers.IO) { findBundle(bundled, start) }.getOrElse { return fail(it.message ?: it.toString()) }
        onLine(LogLine.Info(str("run.found_bundle", aab.path)))
        val versionCode = play.publish(project, aab, draft, onLine)
            .getOrElse { return fail("Google Play: ${it.message ?: it}", aab) }
        return report(bundled, HookEvent.UPLOAD_SUCCEEDED, LogLine.Success(
            if (draft) str("run.draft_created", versionCode, track)
            else str("run.released", versionCode, track),
        ), onLine, aab)
    }

    internal fun gradlew(project: Project): File? =
        File(project.path, if (isWindows()) "gradlew.bat" else "gradlew").takeIf { it.exists() }?.apply { setExecutable(true) }

    /**
     * Drop everything the next build could reuse: build outputs and the idle Gradle daemons, which keep
     * buildSrc statics (e.g. a lazily read local.properties) that `gradlew clean` can't touch.
     *
     * Not `gradlew --stop`: that also kills busy daemons — an IDE build, or the one running this very
     * app when it was started with `fbpub gui`. `clean` itself runs without a daemon, so none is left behind.
     */
    suspend fun clean(project: Project, onLine: (LogLine) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val dir = File(project.path)
        val gradlew = gradlew(project)
        if (gradlew == null) {
            onLine(LogLine.Failure(str("run.no_gradlew", dir.path)))
            return@withContext false
        }
        onLine(LogLine.Info(str("run.cleaning", project.name)))
        val status = mutableListOf<String>()
        val statusCode = exec(listOf(gradlew.absolutePath, "--status"), dir, { status += it.text; onLine(it) })
        currentCoroutineContext().ensureActive()
        if (statusCode != 0) {
            onLine(LogLine.Failure(str("run.daemons_failed", statusCode)))
            return@withContext false
        }
        val daemons = status.mapNotNull { Regex("""^\s*(\d+)\s+(IDLE|BUSY|CANCELED)\b""").find(it)?.destructured }
            .map { (pid, state) -> pid.toLong() to state }
        for ((pid, state) in daemons) {
            val process = ProcessHandle.of(pid).orElse(null) ?: continue
            if (state == "IDLE") {
                process.destroy()
                runCatching { process.onExit().get(10, TimeUnit.SECONDS) }.onFailure { process.destroyForcibly() }
                onLine(LogLine.Info(str("run.daemon_stopped", pid)))
            } else if (generateSequence(ProcessHandle.current()) { it.parent().orElse(null) }.none { it.pid() == pid }) {
                onLine(LogLine.Info(str("run.daemon_busy", pid)))
            }
        }
        val code = exec(listOf(gradlew.absolutePath, "--no-daemon", "clean"), dir, onLine)
        currentCoroutineContext().ensureActive()
        onLine(if (code == 0) LogLine.Success(str("run.cleaned")) else LogLine.Failure(str("run.clean_failed", code)))
        code == 0
    }

    /** Run gradle build only. Returns true on success. */
    suspend fun build(project: Project, onLine: (LogLine) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val dir = File(project.path)
        val gradlew = gradlew(project)
            ?: return@withContext report(project, HookEvent.BUILD_FAILED, LogLine.Failure(str("run.no_gradlew", dir.path)), onLine)
        val signing = project.signing.gradleConfig.takeIf { it.isNotBlank() }?.let { name ->
            ProjectAnalyzer.signingConfigs(dir)[name]?.takeIf { it.complete }
                ?: return@withContext report(project, HookEvent.BUILD_FAILED, LogLine.Failure(str("run.signing_missing", name)), onLine)
        } ?: project.signing
        val cmd = listOf(gradlew.absolutePath) + project.gradleTask.trim().split(Regex("\\s+")) + signing.gradleArgs()
        report(project, HookEvent.BUILD_STARTED, LogLine.Info(str("run.building", project.name)), onLine)
        if (signing.enabled) onLine(LogLine.Info(str("run.signing", File(signing.storeFile).name, signing.keyAlias)))
        val code = exec(cmd, dir, onLine, shown = cmd.map(signing::mask))
        currentCoroutineContext().ensureActive() // a cancelled build reports as cancelled, not failed
        if (code == 0) report(project, HookEvent.BUILD_SUCCEEDED, LogLine.Success(str("run.build_ok")), onLine)
        else report(project, HookEvent.BUILD_FAILED, LogLine.Failure(str("run.build_failed", code)), onLine)
    }

    /** Upload [apk] to Firebase App Distribution. Returns true on success. */
    suspend fun distribute(project: Project, apk: File, onLine: (LogLine) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            if (project.firebaseAppId.isBlank()) {
                return@withContext report(project, HookEvent.UPLOAD_FAILED,
                    LogLine.Failure(str("run.no_app_id")), onLine, apk)
            }
            val cmd = buildList {
                add(firebaseBinary())
                add("appdistribution:distribute")
                add(apk.absolutePath)
                add("--app"); add(project.firebaseAppId)
                if (project.firebaseGroups.isNotBlank()) { add("--groups"); add(project.firebaseGroups) }
                if (project.firebaseTesters.isNotBlank()) { add("--testers"); add(project.firebaseTesters) }
                if (project.releaseNotes.isNotBlank()) { add("--release-notes"); add(project.releaseNotes) }
            }
            onLine(LogLine.Info(str("run.uploading", apk.name)))
            val code = exec(cmd, File(project.path), onLine, prependPath = nodeBinDir())
            currentCoroutineContext().ensureActive()
            if (code == 0) report(project, HookEvent.UPLOAD_SUCCEEDED, LogLine.Success(str("run.distributed")), onLine, apk)
            else report(project, HookEvent.UPLOAD_FAILED, LogLine.Failure(str("run.upload_failed", code)), onLine, apk)
        }

    /** Build, locate the APK, then distribute it. */
    suspend fun buildAndDistribute(project: Project, onLine: (LogLine) -> Unit): Boolean {
        val start = System.currentTimeMillis()
        if (!build(project, onLine)) return false
        val apk = locateBuiltApk(project, start, onLine)
            ?: return report(project, HookEvent.UPLOAD_FAILED,
                LogLine.Failure(str("run.no_apk")), onLine)
        onLine(LogLine.Info(str("run.found_apk", apk.path)))
        return distribute(project, apk, onLine)
    }

    /** Distribute the most recent existing APK without rebuilding. */
    suspend fun distributeExisting(project: Project, onLine: (LogLine) -> Unit): Boolean {
        val apk = findApk(project, 0)
            ?: return report(project, HookEvent.UPLOAD_FAILED, LogLine.Failure(str("run.no_existing_apk")), onLine)
        onLine(LogLine.Info(str("run.using_apk", apk.path)))
        return distribute(project, apk, onLine)
    }

    /** Resolve the Android SDK root from env or common install locations. */
    internal fun androidSdkRoot(): File? {
        val candidates = buildList {
            (System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT"))
                ?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
            val home = System.getProperty("user.home")
            add(File(home, "Android/Sdk"))
            add(File(home, "Library/Android/sdk")) // macOS
            add(File(System.getenv("LOCALAPPDATA") ?: home, "Android/Sdk")) // Windows
        }
        return candidates.firstOrNull { it.isDirectory }
    }

    private fun exe(name: String) = if (isWindows()) "$name.exe" else name

    /** Locate the adb binary, tolerating a PATH that lacks the SDK platform-tools dir. */
    fun adbBinary(): String {
        androidSdkRoot()?.let { sdk ->
            val adb = File(sdk, "platform-tools/${exe("adb")}")
            if (adb.canExecute()) return adb.absolutePath
        }
        return "adb"
    }

    /** Newest aapt in the SDK build-tools, used to read an APK's package + launcher activity. */
    internal fun aaptBinary(): File? {
        val sdk = androidSdkRoot() ?: return null
        return File(sdk, "build-tools").listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?.map { File(it, exe("aapt")) }
            ?.firstOrNull { it.canExecute() }
    }

    data class ApkLaunchInfo(val packageName: String, val launchActivity: String?)

    /** Read the package name and launcher activity from [apk] via `aapt dump badging`. */
    fun readApkLaunchInfo(apk: File): ApkLaunchInfo? {
        val aapt = aaptBinary() ?: return null
        return runCatching {
            val p = ProcessBuilder(aapt.absolutePath, "dump", "badging", apk.absolutePath)
                .redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            val pkg = Regex("""package: name='([^']+)'""").find(out)?.groupValues?.get(1)
                ?: return@runCatching null
            val act = Regex("""launchable-activity: name='([^']+)'""").find(out)?.groupValues?.get(1)
            ApkLaunchInfo(pkg, act)
        }.getOrNull()
    }

    /** A ready device/emulator: its adb serial and a name to show (the model, else the serial). */
    data class Device(val serial: String, val name: String)

    /** Devices/emulators reported by `adb devices -l` in the "device" (ready) state. */
    fun devices(adb: String = adbBinary()): List<Device> = runCatching {
        val p = ProcessBuilder(adb, "devices", "-l").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        parseDevices(out)
    }.getOrDefault(emptyList())

    internal fun parseDevices(out: String): List<Device> = out.lineSequence().drop(1)
        .map { it.trim().split(Regex("\\s+")) }
        .filter { it.size >= 2 && it[1] == "device" }
        .map { cols ->
            val model = cols.firstOrNull { it.startsWith("model:") }?.removePrefix("model:")?.replace('_', ' ')
            Device(cols[0], model ?: cols[0])
        }
        .toList()

    internal fun connectedDevices(adb: String): Int = devices(adb).size

    /**
     * The serial to install on: the only device, or the one [chooseDevice] picks when there are
     * several. Null (already reported) when none is connected or the choice was cancelled.
     */
    private suspend fun pickDevice(
        project: Project,
        adb: String,
        onLine: (LogLine) -> Unit,
        chooseDevice: suspend (List<Device>) -> Device?,
        apk: File? = null,
    ): String? {
        val all = devices(adb)
        val device = when (all.size) {
            0 -> null.also { report(project, HookEvent.LAUNCH_FAILED, LogLine.Failure(str("run.no_device")), onLine, apk) }
            1 -> all[0]
            else -> chooseDevice(all)
                ?: null.also { report(project, HookEvent.LAUNCH_FAILED, LogLine.Failure(str("run.no_device_chosen")), onLine, apk) }
        }
        device?.let { onLine(LogLine.Info(str("run.device", it.name, it.serial))) }
        return device?.serial
    }

    /** Restart the adb server — the usual cure for a device that is plugged in but missing or offline. */
    suspend fun restartAdb(onLine: (LogLine) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val adb = adbBinary()
        val home = File(System.getProperty("user.home"))
        runCatching {
            exec(listOf(adb, "kill-server"), home, onLine) // fails when no server runs, which is fine
            currentCoroutineContext().ensureActive()
            exec(listOf(adb, "start-server"), home, onLine).also { if (it == 0) exec(listOf(adb, "devices"), home, onLine) }
        }.fold(
            { code -> onLine(if (code == 0) LogLine.Success(str("run.adb_restarted")) else LogLine.Failure(str("run.adb_failed", code))); code == 0 },
            { e ->
                currentCoroutineContext().ensureActive()
                onLine(LogLine.Failure(str("run.adb_error", e.message)))
                false
            },
        )
    }

    /**
     * Install [apk] onto a connected device/emulator and launch it via adb. Returns true on success.
     * With several devices [chooseDevice] picks one (null cancels). On INSTALL_FAILED_UPDATE_INCOMPATIBLE
     * (signature mismatch) asks [confirmUninstall] with the package name; on yes uninstalls the old
     * build (its data goes too) and installs again.
     */
    suspend fun installAndLaunch(
        project: Project,
        apk: File,
        onLine: (LogLine) -> Unit,
        chooseDevice: suspend (List<Device>) -> Device? = { null },
        confirmUninstall: suspend (packageName: String) -> Boolean = { false },
    ): Boolean {
        val serial = withContext(Dispatchers.IO) { pickDevice(project, adbBinary(), onLine, chooseDevice, apk) }
            ?: return false
        return installOn(serial, project, apk, onLine, confirmUninstall)
    }

    private suspend fun installOn(
        serial: String,
        project: Project,
        apk: File,
        onLine: (LogLine) -> Unit,
        confirmUninstall: suspend (packageName: String) -> Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val adbPath = adbBinary()
            val dir = File(project.path)
            fun adb(vararg args: String) = listOf(adbPath, "-s", serial, *args)

            onLine(LogLine.Info(str("run.installing", apk.name)))
            val install = adb("install", "-r", apk.absolutePath)
            var incompatible = false
            var installCode = exec(install, dir, onLine = { line ->
                if (line is LogLine.Out && "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in line.text) incompatible = true
                onLine(line)
            })
            currentCoroutineContext().ensureActive()
            val pkg = if (installCode != 0 && incompatible) readApkLaunchInfo(apk)?.packageName else null
            if (pkg != null && confirmUninstall(pkg)) {
                onLine(LogLine.Info(str("run.uninstalling", pkg)))
                if (exec(adb("uninstall", pkg), dir, onLine) == 0) installCode = exec(install, dir, onLine)
                currentCoroutineContext().ensureActive()
            }
            if (installCode != 0) {
                return@withContext report(project, HookEvent.LAUNCH_FAILED, LogLine.Failure(str("run.install_failed")), onLine, apk)
            }

            val info = readApkLaunchInfo(apk)
            if (info == null) {
                return@withContext report(project, HookEvent.LAUNCH_FAILED,
                    LogLine.Failure(str("run.no_apk_package")), onLine, apk)
            }

            onLine(LogLine.Info(str("run.launching", info.packageName)))
            val launchCmd = if (info.launchActivity != null) {
                adb("shell", "am", "start", "-n", "${info.packageName}/${info.launchActivity}")
            } else {
                // Fall back to the launcher intent when the manifest has no explicit launchable activity.
                adb("shell", "monkey", "-p", info.packageName, "-c", "android.intent.category.LAUNCHER", "1")
            }
            if (exec(launchCmd, dir, onLine) == 0) report(project, HookEvent.LAUNCHED, LogLine.Success(str("run.launched", info.packageName)), onLine, apk)
            else report(project, HookEvent.LAUNCH_FAILED, LogLine.Failure(str("run.launch_failed")), onLine, apk)
        }

    /** Pick the device first (so nobody has to wait out the build to answer), build, then install and launch. */
    suspend fun buildAndLaunch(
        project: Project,
        onLine: (LogLine) -> Unit,
        chooseDevice: suspend (List<Device>) -> Device? = { null },
        confirmUninstall: suspend (packageName: String) -> Boolean = { false },
    ): Boolean {
        val serial = withContext(Dispatchers.IO) { pickDevice(project, adbBinary(), onLine, chooseDevice) }
            ?: return false
        val start = System.currentTimeMillis()
        if (!build(project, onLine)) return false
        val apk = locateBuiltApk(project, start, onLine)
            ?: return report(project, HookEvent.LAUNCH_FAILED,
                LogLine.Failure(str("run.no_apk")), onLine)
        onLine(LogLine.Info(str("run.found_apk", apk.path)))
        return installOn(serial, project, apk, onLine, confirmUninstall)
    }

    private fun isWindows() = System.getProperty("os.name").lowercase().contains("win")
}
