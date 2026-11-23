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
)
