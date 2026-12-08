package com.fivesky.fbpublisher.model

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppIconTest {
    @Test
    fun picksSharpestLauncherIconUnlessOneIsConfigured() {
        val root = Files.createTempDirectory("fbpub").toFile()
        try {
            fun touch(p: String) = File(root, p).apply { parentFile.mkdirs(); writeText("") }
            val p = Project(path = root.path)
            assertNull(p.iconFile())
            touch("app/src/main/res/mipmap-mdpi/ic_launcher.webp")
            val sharp = touch("app/src/main/res/mipmap-xxhdpi/ic_launcher.png")
            assertEquals(sharp, p.iconFile())

            val custom = touch("us/icon.png")
            assertEquals("us/icon.png", p.iconPath(custom))
            assertEquals(custom, p.copy(icon = "us/icon.png").iconFile())
            assertEquals(custom, p.copy(icon = custom.path).iconFile())
            assertEquals("/elsewhere/icon.png", p.iconPath(File("/elsewhere/icon.png")))
        } finally {
            root.deleteRecursively()
        }
    }
}
