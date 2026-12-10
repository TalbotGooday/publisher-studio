package com.fivesky.fbpublisher.analyze

import com.fivesky.fbpublisher.model.Signing
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SigningConfigsTest {
    @Test
    fun kotlinDslWithPropertiesFile() {
        val root = Files.createTempDirectory("fbpub").toFile()
        root.resolve("keystore.properties").writeText("storeFile=/keys/up.jks\nstorePassword=s3cret\nkeyAlias=upload\nkeyPassword=k3y\n")
        root.resolve("app").mkdirs()
        root.resolve("app/build.gradle.kts").writeText(
            """
            val keystore = Properties().apply { val file = rootProject.file("keystore.properties"); if (file.exists()) file.inputStream().use { load(it) } }
            android {
                buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
                signingConfigs {
                    create("release") {
                        keystore.getProperty("storeFile")?.let { storeFile = file(it) }
                        storePassword = keystore.getProperty("storePassword")
                        keyAlias = keystore["keyAlias"] as String
                        keyPassword = keystore.getProperty("keyPassword")
                    }
                    create("allyz-debug") { storeFile = file("${'$'}rootDir/debug.jks"); storePassword = "a"; keyAlias = "b"; keyPassword = "c" }
                    create("half") { storeFile = file("x.jks"); keyAlias = "a" }
                }
            }
            """.trimIndent()
        )
        val c = ProjectAnalyzer.signingConfigs(root)
        assertEquals(Signing("/keys/up.jks", "s3cret", "upload", "k3y"), c["release"])
        assertEquals(Signing(root.resolve("debug.jks").path, "a", "b", "c"), c["allyz-debug"])
        assertFalse(c.getValue("half").complete)
    }

    @Test
    fun groovyLiterals() {
        val root = Files.createTempDirectory("fbpub").toFile()
        root.resolve("app").mkdirs()
        root.resolve("app/build.gradle").writeText(
            """
            android {
                signingConfigs {
                    prod {
                        storeFile file('keys/prod.jks') // relative to the module
                        storePassword 'pw1'
                        keyAlias 'prod'
                        keyPassword 'pw2'
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(
            Signing(root.resolve("app/keys/prod.jks").path, "pw1", "prod", "pw2"),
            ProjectAnalyzer.signingConfigs(root)["prod"],
        )
    }
}
