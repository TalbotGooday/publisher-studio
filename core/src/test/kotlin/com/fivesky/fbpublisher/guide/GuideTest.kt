package com.fivesky.fbpublisher.guide

import com.fivesky.fbpublisher.i18n.LANGUAGES
import com.fivesky.fbpublisher.i18n.language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GuideTest {
    @Test
    fun parsesTheSubsetGuidesUse() {
        val blocks = Markdown.parse("# Title\n\nSome **bold** and\nwrapped `code`.\n\n1. Open [site](https://a.b/c)\n   now\n  - nested")
        assertEquals(
            listOf(
                MdBlock(listOf(MdSpan("Title")), heading = 1),
                MdBlock(listOf(MdSpan("Some "), MdSpan("bold", bold = true), MdSpan(" and wrapped "), MdSpan("code", code = true), MdSpan("."))),
                MdBlock(listOf(MdSpan("Open "), MdSpan("site", url = "https://a.b/c"), MdSpan(" now")), marker = "1."),
                MdBlock(listOf(MdSpan("nested")), marker = "•", indent = 1),
            ),
            blocks,
        )
    }

    @Test
    fun linkifiesBareUrlsInErrors() {
        val url = "https://console.developers.google.com/apis/overview?project=1"
        assertEquals(
            listOf(MdSpan("Enable it at "), MdSpan(url, url = url), MdSpan(". Then retry")),
            Markdown.linkify("Enable it at $url. Then retry"),
        )
    }

    @Test
    fun fencesKeepTheirTextRaw() = assertEquals(
        listOf(
            MdBlock(listOf(MdSpan("Run:"))),
            MdBlock(listOf(MdSpan("# not a heading\n\n  - **x**", code = true)), fence = true),
            MdBlock(listOf(MdSpan("next")), marker = "2."),
        ),
        Markdown.parse("Run:\n```\n# not a heading\n\n  - **x**\n```\n2. next"),
    )

    @Test
    fun everyGuideIsTranslatedAndLeavesNoRawMarkup() = try {
        Guide.entries.forEach { guide ->
            val versions = LANGUAGES.map { tag ->
                language = { tag }
                val text = guide.blocks.flatMap { it.spans }.filterNot { it.code }.joinToString("") { it.text }
                assertTrue(text.isNotBlank())
                assertTrue(listOf("**", "](", "`").none { it in text }, text)
                assertEquals(guide.title, guide.blocks.first().spans.single().text)
                text
            }
            assertEquals(LANGUAGES.size, versions.toSet().size, "$guide isn't translated")
        }
    } finally {
        language = { "" }
    }
}
