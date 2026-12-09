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
    fun appPickerSwitchesAppIdAndBeatsFlavor() {
        val q = p.copy(firebaseApps = mapOf("com.x" to "x-id", "com.y" to "y-id"))
        assertEquals("y-id", q.withVariant(app = "com.y").firebaseAppId)
        assertEquals("y-id", q.withVariant(flavor = "paid", app = "com.y").firebaseAppId)
        assertEquals("raw-id", q.withVariant(app = "raw-id").firebaseAppId)
        assertEquals("com.x", q.copy(firebaseAppId = "x-id").currentApp)
        assertEquals("", q.currentApp)
    }

    @Test
    fun flavorApplicationIdPicksFirebaseAppAndPlayPackage() {
        val q = Project(
            gradleTask = "assembleFreeRelease", firebaseAppId = "x-id",
            firebaseApps = mapOf("com.x" to "x-id", "com.x.paid" to "paid-id"),
            flavorPackages = mapOf("free" to "com.x", "paid" to "com.x.paid"),
        )
        assertEquals("com.x", q.playPackageName)
        val paid = q.withVariant(flavor = "paid")
        assertEquals("paid-id", paid.firebaseAppId)
        assertEquals("com.x.paid", paid.playPackageName)
        assertEquals("com.manual", paid.copy(playPackage = "com.manual").playPackageName)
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
