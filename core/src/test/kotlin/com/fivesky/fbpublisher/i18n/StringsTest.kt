package com.fivesky.fbpublisher.i18n

import java.io.File
import java.util.Locale
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Keys are plain strings, so a typo or a lost placeholder would only show up at runtime. */
class StringsTest {
    private val files = File("src/main/resources/i18n").listFiles()!!.associate { f ->
        f.name to Properties().apply { f.reader().use(::load) }.map { (k, v) -> "$k" to "$v" }.toMap()
    }
    private val base = files.getValue("strings.properties")

    @Test
    fun codeAndResourcesUseTheSameKeys() {
        val used = listOf("core", "app", "plugin").flatMap { File("../$it/src/main/kotlin").walk() }
            .filter { it.extension == "kt" }
            .flatMap { f -> Regex("""\bstr\("([^"]+)"""").findAll(f.readText()).map { it.groupValues[1] } }
            .toSortedSet()
        assertEquals(used, base.keys.toSortedSet())
    }

    @Test
    fun everyLanguageIsCompleteAndSelectable() {
        assertEquals(LANGUAGES.map { if (it == "en") "strings.properties" else "strings_$it.properties" }.toSet(), files.keys)
        files.forEach { (name, texts) -> assertEquals(emptySet(), base.keys - texts.keys, name) }
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("uk")) // English must win over the system language
            assertEquals(LANGUAGES, LANGUAGES.map { language = { it }; stringsLocale.language })
        } finally {
            Locale.setDefault(before)
            language = { "" }
        }
    }

    @Test
    fun translationsKeepKeysAndPlaceholders() = files.forEach { (name, texts) ->
        fun placeholders(s: String?) = Regex("""%(\d+\$)?s""").findAll(s.orEmpty()).map { it.value }.sorted().toList()
        texts.forEach { (key, text) ->
            assertTrue(key in base, "$name: unknown key $key")
            assertEquals(placeholders(base[key]), placeholders(text), "$name: $key")
        }
    }
}
