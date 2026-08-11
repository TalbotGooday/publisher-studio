package com.fivesky.fbpublisher.model

import kotlin.test.Test
import kotlin.test.assertEquals

class VariantsTest {
    private val p = Project(
        name = "demo",
        gradleTask = "assembleFreeRelease",
        firebaseAppId = "base-id",
        flavorAppIds = mapOf("paid" to "paid-id"),
        flavorGroups = mapOf("paid" to "qa"),
    )

    @Test
    fun parsesCurrentVariant() {
        assertEquals("free", p.currentFlavor)
        assertEquals("Release", p.currentBuildType)
        assertEquals("", Project(gradleTask = "assembleDebug").currentFlavor)
    }

    @Test
    fun overridesKeepTheOtherHalf() {
        assertEquals("assembleFreeDebug", p.withVariant(type = "debug").gradleTask)
        assertEquals("assemblePaidRelease", p.withVariant(flavor = "paid").gradleTask)
        assertEquals("assembleRelease", p.withVariant(flavor = "").gradleTask)
    }

    @Test
    fun flavorPullsItsAppIdAndGroups() {
        val paid = p.withVariant(flavor = "paid")
        assertEquals("paid-id", paid.firebaseAppId)
        assertEquals("qa", paid.firebaseGroups)
        // an unknown flavor must not silently reuse another flavor's app id
        assertEquals("base-id", p.withVariant(flavor = "trial").firebaseAppId)
        assertEquals("manual", p.withVariant(flavor = "paid", groups = "manual").firebaseGroups)
    }
}
