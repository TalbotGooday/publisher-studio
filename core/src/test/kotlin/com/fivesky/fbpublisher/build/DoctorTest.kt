package com.fivesky.fbpublisher.build

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DoctorTest {
    @Test
    fun readsSignInStateFromTheCli() {
        assertFalse(Doctor.signedIn("""{"status":"success"}"""))
        assertTrue(Doctor.signedIn("""{"status":"success","result":[{"user":{},"tokens":{}}]}"""))
    }
}
