package com.fivesky.fbpublisher.analyze

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectAnalyzerTest {
    @Test
    fun collectsFlavorsFromEveryAppModule() {
        val root = Files.createTempDirectory("fbpub").toFile()
        fun module(dir: String, flavors: List<String>) {
            val m = root.resolve(dir).apply { mkdirs() }
            m.resolve("google-services.json").writeText(
                """{"client":[{"client_info":{"mobilesdk_app_id":"1:1:android:a","android_client_info":{"package_name":"x"}}}]}"""
            )
            m.resolve("build.gradle.kts").writeText(
                "android { productFlavors { " + flavors.joinToString(" ") { "create(\"$it\") { }" } + " } }"
            )
        }
        module("us/app", listOf("UsDev", "UsProd"))
        module("eu/app", listOf("euDev", "euProd"))

        val r = ProjectAnalyzer.analyze(root)
        assertEquals(1, r.projects.size) // same app id in both files → deduped
        assertEquals(setOf("UsDev", "UsProd", "euDev", "euProd"), r.projects[0].flavors.toSet())
        assertEquals(4, ProjectAnalyzer.flavorsForProject(root).size)

        val old = com.fivesky.fbpublisher.model.Project(name = "custom", path = root.path, firebaseAppId = "1:1:android:a")
        val fresh = ProjectAnalyzer.refresh(old)
        assertEquals("custom", fresh.name)
        assertEquals(mapOf("x" to "1:1:android:a"), fresh.firebaseApps)
        assertEquals(4, fresh.flavors.size)
        root.deleteRecursively()
    }

    @Test
    fun readsFlavorApplicationIds() {
        val root = Files.createTempDirectory("fbpub").toFile()
        val app = root.resolve("app/src/free").apply { mkdirs() }.parentFile.parentFile
        app.resolve("src/free/google-services.json").writeText(
            """{"client":[{"client_info":{"mobilesdk_app_id":"1:1:android:a","android_client_info":{"package_name":"com.x"}}}]}"""
        )
        app.resolve("build.gradle.kts").writeText(
            """
            android {
                namespace = "com.ns"
                defaultConfig { applicationId = "com.x" }
                productFlavors {
                    create("free") { dimension = "tier" }
                    create("paid") { applicationIdSuffix = ".paid" }
                    create("other") { applicationId = "com.other"; firebaseAppDistribution { appId = "1:2:android:b" } }
                }
            }
            """.trimIndent()
        )
        val p = ProjectAnalyzer.analyze(root).projects.single()
        assertEquals(mapOf("free" to "com.x", "paid" to "com.x.paid", "other" to "com.other"), p.flavorPackages)
        assertEquals(mapOf("other" to "1:2:android:b"), p.flavorAppIds)
        root.deleteRecursively()
    }
}
