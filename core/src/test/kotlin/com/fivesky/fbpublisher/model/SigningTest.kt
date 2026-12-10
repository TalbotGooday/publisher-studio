package com.fivesky.fbpublisher.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SigningTest {
    private val s = Signing("/keys/rel.jks ", "st!pw", "alias", "k&pw")

    @Test fun offWhenNoKeystore() = assertTrue(Signing(keyAlias = "a").gradleArgs().isEmpty())

    @Test fun injectsAllFourProperties() = assertEquals(
        listOf(
            "-Pandroid.injected.signing.store.file=/keys/rel.jks",
            "-Pandroid.injected.signing.store.password=st!pw",
            "-Pandroid.injected.signing.key.alias=alias",
            "-Pandroid.injected.signing.key.password=k&pw",
        ),
        s.gradleArgs(),
    )

    @Test fun logHidesOnlyPasswords() = assertEquals(
        listOf(
            "-Pandroid.injected.signing.store.file=/keys/rel.jks",
            "-Pandroid.injected.signing.store.password=***",
            "-Pandroid.injected.signing.key.alias=alias",
            "-Pandroid.injected.signing.key.password=***",
        ),
        s.gradleArgs().map(s::mask),
    )
}
