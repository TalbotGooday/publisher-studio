package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.bundleTask
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayTest {
    private val root: File = Files.createTempDirectory("fbpub").toFile()
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val calls = mutableListOf<String>()
    private val bodies = mutableMapOf<String, String>()
    private val log = mutableListOf<String>()

    /** Method + path → status to fail with. */
    private val failing = mutableMapOf<String, Int>()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val call = "${ex.requestMethod} ${ex.requestURI.rawPath.substringAfter("/com.a.b/")}"
            synchronized(calls) { calls += call }
            bodies[call] = ex.requestBody.readAllBytes().decodeToString()
            val reply = when (call) {
                "POST /token" -> """{"access_token":"t"}"""
                "POST edits" -> """{"id":"7"}"""
                "GET edits/7/tracks" -> """{"tracks":[{"track":"internal"},{"track":"QA team"}]}"""
                "POST edits/7/bundles" -> """{"versionCode":42}"""
                "GET edits/7/details" -> """{"defaultLanguage":"uk"}"""
                "GET edits/7/tracks/production" -> """{"releases":[{"status":"completed","versionCodes":["41"]},{"status":"draft","versionCodes":["40"]}]}"""
                else -> "{}"
            }
            val status = failing[call] ?: 200
            val bytes = (if (status == 200) reply else """{"error":{"message":"nope"}}""").toByteArray()
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val url = "http://127.0.0.1:${server.address.port}"
    private val play = Play(url, "$url/token")

    @AfterTest
    fun tearDown() {
        server.stop(0)
        root.deleteRecursively()
    }

    private fun project(track: String): Project {
        val pem = "-----BEGIN PRIVATE KEY-----\\n" + Base64.getEncoder().encodeToString(keys.private.encoded) + "\\n-----END PRIVATE KEY-----\\n"
        val key = File(root, "key.json").apply { writeText("""{"type":"service_account","client_email":"me@x","private_key":"$pem"}""") }
        File(root, "gradlew").writeText("#!/bin/sh\necho \"args: $*\"\nmkdir -p app/build/outputs/bundle/freeRelease\necho aab > app/build/outputs/bundle/freeRelease/app.aab\n")
        return Project(path = root.path, gradleTask = "assembleFreeDebug", playKeyPath = key.path, playPackage = "com.a.b", playTrack = track, playNotes = "Нове")
    }

    private fun publish(p: Project, rollout: Boolean = false) =
        runBlocking { Runner.buildAndPublish(p, rollout, play) { synchronized(log) { log += it.text } } }

    @Test
    fun buildsTheReleaseBundleAndCommitsItToACustomTrack() {
        assertTrue(publish(project("QA team")), log.toString())
        assertTrue("args: bundleFreeRelease" in log, log.toString())
        assertEquals("aab\n", bodies["POST edits/7/bundles"])
        assertEquals(
            """{"track":"QA team","releases":[{"versionCodes":["42"],"status":"completed","releaseNotes":[{"language":"uk","text":"Нове"}]}]}""",
            bodies["PUT edits/7/tracks/QA%20team"],
        )
        assertEquals("POST edits/7:commit", calls.last())

        val (header, claims, signature) = bodies["POST /token"]!!.substringAfter("assertion=").split('.')
        assertTrue(Signature.getInstance("SHA256withRSA").run {
            initVerify(keys.public); update("$header.$claims".toByteArray()); verify(Base64.getUrlDecoder().decode(signature))
        })
    }

    @Test
    fun productionStaysADraftNextToTheLiveReleaseUnlessRolledOut() {
        assertTrue(publish(project("production")), log.toString())
        val put = "PUT edits/7/tracks/production"
        assertTrue(""""versionCodes":["42"],"status":"draft"""" in bodies[put]!!, bodies[put])
        assertTrue(""""41"""" in bodies[put]!! && """"40"""" !in bodies[put]!!, bodies[put])

        assertTrue(publish(project("production"), rollout = true), log.toString())
        assertTrue(""""versionCodes":["42"],"status":"completed"""" in bodies[put]!!, bodies[put])
    }

    @Test
    fun noAccessFailsBeforeTheBuild() {
        failing["POST edits"] = 403
        assertFalse(publish(project("internal")))
        assertTrue("Google Play: HTTP 403: nope" in log, log.toString())
        assertTrue(log.none { it.startsWith("args:") })
    }

    @Test
    fun aFailedUploadIsNeverCommitted() {
        failing["POST edits/7/bundles"] = 400
        assertFalse(publish(project("internal")))
        assertEquals("DELETE edits/7", calls.last())
        assertTrue("POST edits/7:commit" !in calls)
    }

    @Test
    fun bundleTaskKeepsModuleAndArguments() {
        fun task(t: String) = Project(gradleTask = t).bundleTask
        assertEquals(":us:app:bundleFreeRelease -Pci", task(":us:app:assembleFreeDebug -Pci"))
        assertEquals("bundleRelease", task("bundleRelease"))
        assertNull(task("customShip"))
    }

    @Test
    fun refusesToGuessBetweenModules() {
        listOf("us/app", "eu/app").forEach { File(root, "$it/build/outputs/bundle/release").mkdirs(); File(root, "$it/build/outputs/bundle/release/app.aab").writeText("x") }
        assertTrue(Runner.findBundle(Project(path = root.path, gradleTask = "bundleRelease"), 0).isFailure)
        assertEquals(File(root, "us/app/build/outputs/bundle/release/app.aab"), Runner.findBundle(Project(path = root.path, gradleTask = ":us:app:bundleRelease"), 0).getOrThrow())
    }
}
