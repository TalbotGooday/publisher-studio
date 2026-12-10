package com.fivesky.fbpublisher.logcat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogcatTest {
    private fun e(line: String) = parseLogcat(line)!!

    @Test
    fun parsesThreadtime() {
        assertEquals(
            LogcatEntry("12-10 15:55:16.122", 2835, 2840, 'I', "Telephony", "onServiceStateChanged: newState=0"),
            e("12-10 15:55:16.122  2835  2840 I Telephony: onServiceStateChanged: newState=0"),
        )
        assertEquals("", e("12-10 15:55:16.119 16411 16411 D CellBroadcastReceiver: ").message)
        assertNull(parseLogcat("--------- beginning of main"))
    }

    @Test
    fun followsTheAppAcrossRestarts() {
        val app = AppPids("com.app", listOf(100))
        assertEquals(100, app.filter(e("12-10 10:00:00.000   100   100 D Foo: before"))?.pid)
        assertNull(app.filter(e("12-10 10:00:00.000   555   555 D Foo: someone else")))

        val killed = app.filter(e("12-10 10:00:01.000  1618  1722 I ActivityManager: Killing 100:com.app/u0a806 (adj 0): stop com.app"))
        assertEquals(ProcessEvent(false, "com.app"), killed?.process)
        assertNull(app.filter(e("12-10 10:00:02.000  1618  1726 I ActivityManager: Start proc 300:com.app.other/u0a9 for activity")))

        val started = app.filter(e("12-10 10:00:02.000  1618  1726 I ActivityManager: Start proc 200:com.app:sync/u0a806 for service"))
        assertEquals(ProcessEvent(true, "com.app:sync"), started?.process)
        assertEquals(200, started?.pid)
        assertEquals(setOf(200), app.pids)
        assertNull(app.filter(e("12-10 10:00:03.000   100   100 D Foo: stale pid")))
        assertEquals(200, app.filter(e("12-10 10:00:03.000   200   201 E Foo: after"))?.pid)

        assertEquals(ProcessEvent(false, "com.app:sync"),
            app.filter(e("12-10 10:00:04.000  1618  1722 I ActivityManager: Process com.app:sync (pid 200) has died: fg"))?.process)
        assertTrue(app.pids.isEmpty())
    }

    @Test
    fun filtersLikeAndroidStudio() {
        val a = e("12-10 10:00:00.000   100   101 W Network: timeout after 30s")
        val b = e("12-10 10:00:00.000   100   101 D Ui: frame skipped")
        val c = e("12-10 10:00:00.000   200   201 E chatty: uid=1000 expire 3 lines")
        val all = listOf(a, b, c)
        fun q(query: String) = all.filter(LogcatFilter(query)::matches)

        assertEquals(all, q(""))
        assertEquals(listOf(a, c), q("level:W"))
        assertEquals(listOf(a, b), q("tag:Network tag:Ui"))
        assertEquals(listOf(a, b), q("-tag:chatty"))
        assertEquals(listOf(a), q("timeout"))
        assertEquals(listOf(b), q("msg~:fr.me"))
        assertEquals(listOf(c), q("pid:200"))
        assertEquals(listOf(a), q("tag~:net level:I"))
        assertEquals(emptyList(), q("tag~:[")) // broken regex = literal, never a crash
        assertEquals(listOf(a, c), q("~:^(net|cha)")) // bare regex: tag or message
        assertEquals(listOf(c), q("line~:\"\\bE chatty:\"")) // whole line, level included
        assertEquals(listOf(a), q("msg:\"after 30s\"")) // quotes keep the space
        assertEquals(listOf(b), q("msg~:\"frame +skipped\" tid:101"))
        assertEquals(listOf(a, b), q("-\"expire 3\""))
        assertEquals(all, q("tag: msg~:")) // half-typed terms filter nothing yet
        val marker = a.copy(process = ProcessEvent(true, "com.app"))
        assertTrue(LogcatFilter("tag:nothing").matches(marker))
    }

    @Test
    fun listsOnlyAppProcesses() = assertEquals(
        listOf("com.app", "com.other"),
        Logcat.parsePackages(
            """
            USER           NAME
            root           [kthreadd]
            system         android.hardware.boot-service.default
            u0_a12         com.other
            u0_a7          com.app:sync
            u0_a7          com.app
            u0_i3          com.android.chrome:sandboxed_process0
            """.trimIndent(),
        ),
    )
}
