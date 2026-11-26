package com.fivesky.fbpublisher.build

import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.model.Project
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HooksTest {
    @Test
    fun firesOnlyMatchingEnabledHooksWithHeaders() = runBlocking {
        val received = mutableListOf<Pair<String?, String>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex ->
                received += ex.requestHeaders.getFirst("X-Token") to ex.requestBody.readAllBytes().decodeToString()
                ex.sendResponseHeaders(204, -1); ex.close()
            }
            start()
        }
        try {
            val url = "http://127.0.0.1:${server.address.port}/hook"
            val project = Project(
                name = "demo",
                hooks = listOf(
                    Hook(HookEvent.BUILD_SUCCEEDED, url, headers = "X-Token: abc\nbroken line"),
                    Hook(HookEvent.BUILD_SUCCEEDED, url, enabled = false),
                    Hook(HookEvent.BUILD_FAILED, url),
                ),
            )
            val log = mutableListOf<LogLine>()
            Hooks.fire(project, HookEvent.BUILD_SUCCEEDED, "Build succeeded", null) { log += it }

            assertEquals(1, received.size)
            assertEquals("abc", received[0].first)
            assertTrue(""""event":"build_succeeded"""" in received[0].second)
            assertTrue(""""project":"demo"""" in received[0].second)
            assertTrue(log.single().text.endsWith("HTTP 204"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun renderEscapesValuesAndKeepsUnknownPlaceholders() {
        val out = Hooks.render(
            """{"chat_id": 42, "text": "{project}: {message} {apk} {nope}"}""",
            mapOf("project" to "Cal \"EU\"", "message" to "line1\nline2", "apk" to null),
        )
        assertEquals("""{"chat_id": 42, "text": "Cal \"EU\": line1\nline2  {nope}"}""", out)
    }

    @Test
    fun invalidTemplateIsReportedNotSent() = runBlocking {
        val project = Project(hooks = listOf(Hook(HookEvent.BUILD_FAILED, "http://127.0.0.1:1/x", body = "{oops")))
        val log = mutableListOf<LogLine>()
        Hooks.fire(project, HookEvent.BUILD_FAILED, "x", null) { log += it }
        assertTrue("error" in log.single().text)
        assertTrue("/x" !in log.single().text) // only scheme + host is logged
    }

    @Test
    fun deadEndpointDoesNotThrow() = runBlocking {
        val project = Project(hooks = listOf(Hook(HookEvent.UPLOAD_FAILED, "http://127.0.0.1:1/nope")))
        val log = mutableListOf<LogLine>()
        Hooks.fire(project, HookEvent.UPLOAD_FAILED, "x", null) { log += it }
        assertTrue("error" in log.single().text)
    }
}
