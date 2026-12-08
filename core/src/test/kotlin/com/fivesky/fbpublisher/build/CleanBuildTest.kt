package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.model.Project
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CleanBuildTest {
    @Test
    fun cleanStopsIdleDaemonsButLeavesBusyOnesRunning() {
        val root = Files.createTempDirectory("fbpub").toFile()
        val idle = ProcessBuilder("sleep", "60").start()
        val busy = ProcessBuilder("sleep", "60").start()
        try {
            // Same layout as the real `gradlew --status`.
            File(root, "gradlew").writeText(
                """
                #!/bin/sh
                if [ "$1" = "--status" ]; then
                  echo "   PID STATUS   INFO"
                  echo " ${idle.pid()} IDLE     8.14.4"
                  echo " ${busy.pid()} BUSY     8.14.4"
                else
                  echo "args: $*"
                fi
                """.trimIndent() + "\n",
            )
            val log = mutableListOf<String>()
            assertTrue(runBlocking { Runner.clean(Project(path = root.path)) { synchronized(log) { log += it.text } } }, log.toString())
            assertFalse(idle.isAlive)
            assertTrue(busy.isAlive)
            assertTrue("args: --no-daemon clean" in log, log.toString())
        } finally {
            idle.destroyForcibly(); busy.destroyForcibly()
            root.deleteRecursively()
        }
    }
}
