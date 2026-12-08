package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File

/** One line of the environment check; [detail] says what was found or how to fix it. */
data class Check(val name: String, val ok: Boolean, val detail: String)

/** Checks the tools and settings every pipeline depends on. Changes nothing. */
object Doctor {
    suspend fun check(project: Project): List<Check> = withContext(Dispatchers.IO) {
        coroutineScope {
            listOf(
                async { listOf(gradlew(project)) },
                async { firebase() },
                async { listOf(appId(project)) },
                async { android() },
            ).awaitAll().flatten()
        }
    }

    private fun gradlew(p: Project): Check {
        val ok = Runner.gradlew(p) != null
        return Check("Project folder", ok, if (ok) "gradlew found" else "No gradlew in ${p.path.ifBlank { "the project path" }}")
    }

    private fun appId(p: Project): Check {
        val ok = Groups.projectNumber(p.firebaseAppId) != null
        return Check("Firebase App ID", ok, if (ok) p.firebaseAppId else "Not set — choose an application ID")
    }

    private fun firebase(): List<Check> {
        val version = Runner.firebaseVersion()
            ?: return listOf(Check("Firebase CLI", false, "Not found, or Node.js is older than 20 — npm install -g firebase-tools"))
        val signedIn = runCatching {
            val pb = ProcessBuilder(Runner.firebaseBinary(), "login:list", "--json").redirectError(ProcessBuilder.Redirect.DISCARD)
            Runner.nodeBinDir()?.let { dir -> pb.environment().compute("PATH") { _, old -> dir + File.pathSeparator + (old ?: "") } }
            signedIn(pb.start().inputStream.bufferedReader().readText())
        }.getOrDefault(false)
        return listOf(
            Check("Firebase CLI", true, version),
            Check("Firebase account", signedIn, if (signedIn) "Signed in" else "Not signed in — run firebase login"),
        )
    }

    /** `firebase login:list --json` leaves `result` out when nobody is signed in. */
    internal fun signedIn(json: String): Boolean =
        Json.parseToJsonElement(json).jsonObject["result"]?.jsonArray?.isNotEmpty() == true

    private fun android(): List<Check> {
        val sdk = Runner.androidSdkRoot()
            ?: return listOf(Check("Android SDK", false, "Not found — install it or set ANDROID_HOME"))
        val aapt = Runner.aaptBinary() != null
        val devices = Runner.connectedDevices(Runner.adbBinary())
        return listOf(
            Check("Android SDK", true, sdk.path),
            Check("Build-Tools", aapt, if (aapt) "aapt found" else "aapt not found — install Android SDK Build-Tools"),
            Check("Device", devices > 0, if (devices > 0) "$devices connected" else "None connected — needed only for Build & Launch"),
        )
    }
}
