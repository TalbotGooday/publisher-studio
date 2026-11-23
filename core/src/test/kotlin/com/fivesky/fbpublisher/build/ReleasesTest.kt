package com.fivesky.fbpublisher.build

import kotlin.test.Test
import kotlin.test.assertEquals

class ReleasesTest {
    @Test
    fun parsesReleases() {
        val body = """{"releases":[{"name":"projects/1/apps/a/releases/r1","displayVersion":"1.2.0",
            "buildVersion":"42","createTime":"2026-11-10T12:00:00Z","releaseNotes":{"text":"fix"},
            "firebaseConsoleUri":"https://console/x"},{"displayVersion":"1.1.0"}],"nextPageToken":"tok"}"""
        val page = Releases.parse(body)
        assertEquals("tok", page.nextPageToken)
        val r = page.releases
        assertEquals(Release("1.2.0", "42", "2026-11-10T12:00:00Z", "fix", "https://console/x"), r[0])
        assertEquals("", r[1].notes)
        assertEquals(ReleasePage(emptyList(), null), Releases.parse("{}"))
    }
}
