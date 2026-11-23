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
 * pulls in that flavor's Firebase App ID and (when unset) its tester groups. [app] is a package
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
        flavorAppIds[fl]?.let { r = r.copy(firebaseAppId = it) }
        flavorGroups[fl]?.let { g -> if (r.firebaseGroups.isBlank()) r = r.copy(firebaseGroups = g) }
    }
    if (app != null) r = r.copy(firebaseAppId = firebaseApps[app] ?: app)
    if (groups != null) r = r.copy(firebaseGroups = groups)
    if (notes != null) r = r.copy(releaseNotes = notes)
    return r
}
