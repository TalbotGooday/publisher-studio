package com.fivesky.fbpublisher.build

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupsTest {
    @Test
    fun parsesAndTogglesAliases() {
        assertEquals(listOf("qa", "beta"), Groups.parse(" qa , beta ,, "))
        assertEquals(emptyList(), Groups.parse(""))
        assertEquals("qa,beta", Groups.toggle("qa", "beta"))
        assertEquals("beta", Groups.toggle("qa,beta", "qa"))
        assertEquals("qa", Groups.toggle("", "qa"))
    }

    @Test
    fun readsProjectNumberFromAppId() {
        assertEquals("1023907190248", Groups.projectNumber("1:1023907190248:android:1aebec3b"))
        assertNull(Groups.projectNumber(""))
    }
}
