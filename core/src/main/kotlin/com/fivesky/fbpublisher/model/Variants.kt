package com.fivesky.fbpublisher.model

private val TASK = Regex("""assemble(\w*?)(Release|Debug)\b""")

/** Flavor encoded in [Project.gradleTask], or "" when the task has none. */
val Project.currentFlavor: String
    get() = TASK.find(gradleTask)?.groupValues?.get(1).orEmpty().replaceFirstChar { it.lowercase() }

/** Build type encoded in [Project.gradleTask]; defaults to "Release". */
val Project.currentBuildType: String
    get() = TASK.find(gradleTask)?.groupValues?.get(2) ?: "Release"

/** Package name of the selected Firebase app, or "" when it isn't one of [Project.firebaseApps]. */
val Project.currentApp: String
    get() = firebaseApps.entries.firstOrNull { it.value == firebaseAppId }?.key.orEmpty()

/**
 * Apply flavor/type/app/groups/notes overrides, rebuilding the assemble task accordingly.
 * A null override keeps whatever the stored task already encodes. Picking a flavor also
 * pulls in that flavor's Firebase App ID (or the app matching its applicationId) and (when unset) its tester groups. [app] is a package
 * name from [Project.firebaseApps] (or a raw App ID) and wins over the flavor's App ID.
 */
fun Project.withVariant(
    flavor: String? = null,
    type: String? = null,
    groups: String? = null,
    notes: String? = null,
    app: String? = null,
): Project {
    val fl = flavor ?: currentFlavor
    val ty = (type ?: currentBuildType).replaceFirstChar { it.uppercase() }

    var r = copy(gradleTask = "assemble${fl.replaceFirstChar { it.uppercase() }}$ty")
    if (flavor != null && fl.isNotBlank()) {
        (flavorAppIds[fl] ?: flavorPackages[fl]?.let(firebaseApps::get))?.let { r = r.copy(firebaseAppId = it) }
        flavorGroups[fl]?.let { g -> if (r.firebaseGroups.isBlank()) r = r.copy(firebaseGroups = g) }
    }
    if (app != null) r = r.copy(firebaseAppId = firebaseApps[app] ?: app)
    if (groups != null) r = r.copy(firebaseGroups = groups)
    if (notes != null) r = r.copy(releaseNotes = notes)
    return r
}

/** applicationId the Google Play upload targets. */
val Project.playPackageName: String
    get() = playPackage.trim().ifBlank { flavorPackages[currentFlavor] ?: currentApp }

private val BUNDLE_TASK = Regex("""(?<![A-Za-z])(?:assemble|bundle)(\w*?)(Release|Debug)\b""")

/**
 * [Project.gradleTask] turned into its release App Bundle task — Play takes no APKs and no debug
 * builds. Module prefix and extra arguments stay. Null for a custom task we can't translate.
 */
val Project.bundleTask: String?
    get() = if (BUNDLE_TASK.containsMatchIn(gradleTask)) BUNDLE_TASK.replace(gradleTask) { "bundle${it.groupValues[1]}Release" } else null

/** Production reaches every user, so a rollout there needs an explicit go-ahead. Covers `wear:production` etc. */
fun isProductionTrack(track: String): Boolean = track.trim().substringAfterLast(':') == "production"

/** Service account keys already set up in other projects: key path → names of the projects using it. */
fun List<Project>.playKeysBesides(project: Project): Map<String, List<String>> =
    filter { it.id != project.id && it.playKeyPath.isNotBlank() && it.playKeyPath != project.playKeyPath }
        .groupBy({ it.playKeyPath }, { it.name })
