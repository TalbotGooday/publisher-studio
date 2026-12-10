package com.fivesky.fbpublisher.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * A single Android project the user wants to build and distribute.
 *
 * [gradleTask] is whatever assembles the artifact — e.g. "assembleRelease",
 * ":app:assembleRelease", or a flavored task like "assembleFreeRelease".
 * [apkFilter] optionally narrows APK auto-detection when a task produces several
 * (substring match on the file name, e.g. "free-release").
 */
@Serializable
data class Project(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val path: String = "",
    /** Icon file, absolute or relative to [path]; blank = the `app` module's launcher icon (see [iconFile]). */
    val icon: String = "",
    val gradleTask: String = "assembleRelease",
    val apkFilter: String = "",
    /** The Firebase App ID uploads go to — normally one of [firebaseApps]. */
    val firebaseAppId: String = "",
    /** Every Android app in google-services.json: package name → Firebase App ID (the picker's options). */
    val firebaseApps: Map<String, String> = emptyMap(),
    val firebaseGroups: String = "",
    val firebaseTesters: String = "",
    val releaseNotes: String = "",
    /** Product flavors detected in the app module's build.gradle (for the UI picker). */
    val flavors: List<String> = emptyList(),
    /** Per-flavor Firebase App ID, from each flavor's `firebaseAppDistribution { appId = … }`. */
    val flavorAppIds: Map<String, String> = emptyMap(),
    /** Per-flavor tester groups, from each flavor's `firebaseAppDistribution { groups = … }`. */
    val flavorGroups: Map<String, String> = emptyMap(),
    /** Per-flavor applicationId from build.gradle (defaultConfig/flavor applicationId + applicationIdSuffix). */
    val flavorPackages: Map<String, String> = emptyMap(),
    /** Webhooks fired by the Runner pipeline; stored per user, like everything in this file. */
    val hooks: List<Hook> = emptyList(),
    /** Path to the Google Play service account's JSON key. Only the path is stored, never the key itself. */
    val playKeyPath: String = "",
    /** applicationId in Google Play; blank = the flavor's applicationId, else the selected Firebase app's (see [playPackageName]). */
    val playPackage: String = "",
    val playTrack: String = "internal",
    /** Leave the release as a draft in Play Console instead of rolling it out. */
    val playDraft: Boolean = false,
    /** "What's new" in the store. Separate from [releaseNotes]: those are for testers, these can go public. */
    val playNotes: String = "",
    /** Keystore that replaces the Gradle signing config of whatever variant is built (e.g. a debug build signed with the release key). */
    val signing: Signing = Signing(),
)

/**
 * Signing override, passed to Gradle as `-Pandroid.injected.signing.*`, as Android Studio's
 * "Generate Signed APK" does. Blank [storeFile] = off. Passwords are stored in plain text, like the project's
 * own build.gradle, unless [inKeyring]: then [Store] keeps them in the OS password manager ([Keyring]).
 */
@Serializable
data class Signing(
    val storeFile: String = "",
    val storePassword: String = "",
    val keyAlias: String = "",
    val keyPassword: String = "",
    val inKeyring: Boolean = false,
    /** Name of a `signingConfigs` entry in build.gradle; when set it replaces the fields above, re-read on every build. */
    val gradleConfig: String = "",
) {
    val enabled: Boolean get() = storeFile.isNotBlank()

    /** Every value present: usable as an override. */
    val complete: Boolean get() = listOf(storeFile, storePassword, keyAlias, keyPassword).all { it.isNotBlank() }

    /** Gradle arguments for the override; empty when it's off. */
    fun gradleArgs(): List<String> = if (!enabled) emptyList() else listOf(
        "-Pandroid.injected.signing.store.file=${storeFile.trim()}",
        "-Pandroid.injected.signing.store.password=$storePassword",
        "-Pandroid.injected.signing.key.alias=${keyAlias.trim()}",
        "-Pandroid.injected.signing.key.password=$keyPassword",
    )

    /** [arg] as the log shows it: password values hidden. */
    fun mask(arg: String): String =
        if (arg.startsWith("-Pandroid.injected.signing.") && arg.substringBefore('=').endsWith(".password")) arg.substringBefore('=') + "=***" else arg
}

/** Pipeline moments a [Hook] can subscribe to. Sent lowercased as the payload's `event`. */
enum class HookEvent { BUILD_STARTED, BUILD_SUCCEEDED, BUILD_FAILED, UPLOAD_SUCCEEDED, UPLOAD_FAILED, LAUNCHED, LAUNCH_FAILED }

/**
 * POST a JSON payload to [url] whenever [event] fires. [headers] is raw text, one `Name: value`
 * per line (e.g. `Authorization: Bearer …`), kept as a string so the editor never eats a half-typed line.
 */
@Serializable
data class Hook(
    val event: HookEvent = HookEvent.UPLOAD_SUCCEEDED,
    val url: String = "",
    val headers: String = "",
    /**
     * JSON body template; blank = the default payload. `{event}`, `{project}`, `{task}`, `{appId}`,
     * `{message}`, `{apk}`, `{timestamp}` are replaced with JSON-escaped values, so put them inside quotes.
     */
    val body: String = "",
    val enabled: Boolean = true,
)

