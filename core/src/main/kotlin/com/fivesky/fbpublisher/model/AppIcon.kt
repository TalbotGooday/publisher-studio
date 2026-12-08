package com.fivesky.fbpublisher.model

import java.io.File

private val DENSITIES = listOf("xxxhdpi", "xxhdpi", "xhdpi", "hdpi", "mdpi")

/** The project's icon: [Project.icon] when set, else the sharpest launcher icon of the `app` module. Touches the disk. */
fun Project.iconFile(): File? {
    if (path.isBlank() && icon.isBlank()) return null
    if (icon.isNotBlank()) return File(path).resolve(icon).takeIf { it.isFile } // resolve keeps an absolute icon path as is
    return DENSITIES.asSequence()
        .flatMap { d -> sequenceOf("webp", "png").map { File(path, "app/src/main/res/mipmap-$d/ic_launcher.$it") } }
        .firstOrNull { it.isFile }
}

/** [file] as stored in [Project.icon]: relative when it lies inside the project folder. */
fun Project.iconPath(file: File): String =
    if (path.isNotBlank() && file.startsWith(File(path))) file.relativeTo(File(path)).invariantSeparatorsPath else file.path
