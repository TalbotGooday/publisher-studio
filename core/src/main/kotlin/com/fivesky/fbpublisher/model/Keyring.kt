package com.fivesky.fbpublisher.model

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The OS password manager, via its own CLI: `secret-tool` (libsecret: GNOME Keyring, KWallet) on Linux,
 * `security` (Keychain) on macOS. One secret per project id.
 */
// ponytail: no Windows — it has no stock CLI that reads Credential Manager; add JNA's CredRead if needed.
object Keyring {
    private const val SERVICE = "firebase-publisher"
    private val os = System.getProperty("os.name").lowercase()
    private val mac = "mac" in os

    val available: Boolean by lazy {
        mac || ("linux" in os && System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, "secret-tool").canExecute() })
    }

    fun get(account: String): String? = when {
        !available -> null
        mac -> run(listOf("security", "find-generic-password", "-s", SERVICE, "-a", account, "-w"))?.removeSuffix("\n")
        else -> run(listOf("secret-tool", "lookup", "service", SERVICE, "account", account))
    }

    // ponytail: macOS `security` takes the secret as an argument, briefly visible in `ps` to the same user.
    fun set(account: String, secret: String): Boolean = available && when {
        mac -> run(listOf("security", "add-generic-password", "-U", "-s", SERVICE, "-a", account, "-l", "Firebase Publisher signing", "-w", secret))
        else -> run(listOf("secret-tool", "store", "--label=Firebase Publisher signing", "service", SERVICE, "account", account), stdin = secret)
    } != null

    fun delete(account: String) {
        if (!available) return
        if (mac) run(listOf("security", "delete-generic-password", "-s", SERVICE, "-a", account))
        else run(listOf("secret-tool", "clear", "service", SERVICE, "account", account))
    }

    /** stdout, or null on failure. The timeout leaves time for an unlock prompt. */
    private fun run(cmd: List<String>, stdin: String? = null): String? = runCatching {
        val p = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        p.outputStream.use { out -> stdin?.let { out.write(it.toByteArray()) } }
        val text = p.inputStream.bufferedReader().readText()
        if (p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0) text else { p.destroy(); null }
    }.getOrNull()
}
