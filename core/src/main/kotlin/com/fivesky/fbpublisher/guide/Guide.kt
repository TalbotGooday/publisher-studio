package com.fivesky.fbpublisher.guide

/** In-app tutorials. To add one: put a Markdown file into resources/guides and list it here. */
enum class Guide(val title: String, private val file: String) {
    FIREBASE("Get started with Firebase", "firebase.md"),
    VARIANTS("Flavors and several apps", "variants.md"),
    SIGNING("Sign release builds", "signing.md"),
    GOOGLE_PLAY("Publish to Google Play", "google-play.md"),
    WEBHOOKS("Webhooks", "webhooks.md"),
    TROUBLESHOOTING("Fix common problems", "troubleshooting.md");

    val blocks: List<MdBlock> by lazy {
        Markdown.parse(Guide::class.java.getResource("/guides/$file")!!.readText())
    }
}

/** A run of text with one style. */
data class MdSpan(val text: String, val bold: Boolean = false, val code: Boolean = false, val url: String? = null)

/** A heading ([heading] 1–3), a list item ([marker] is "1." or "•"), a ``` [fence] (one raw span) or a paragraph. */
data class MdBlock(val spans: List<MdSpan>, val heading: Int = 0, val marker: String = "", val indent: Int = 0, val fence: Boolean = false)

/**
 * The Markdown our own guides use: headings, paragraphs, lists, ``` fences, **bold**, `code` and [links](url).
 * ponytail: no tables or nested styles; take a real parser if a guide needs them.
 */
object Markdown {
    private val ITEM = Regex("""^(\s*)(\d+\.|[-*])\s+(.*)$""")
    private val HEADING = Regex("""^(#{1,3})\s+(.*)$""")
    private val URL = Regex("""https?://[^\s<>"']*[^\s<>"'.,;:!?)\]]""")
    private val INLINE = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)""")

    fun parse(text: String): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        var open: Pair<MdBlock, String>? = null // a block and its raw text: wrapped lines join it
        fun close() { open?.let { (block, raw) -> out += block.copy(spans = inline(raw)) }; open = null }
        var fence: MutableList<String>? = null
        for (line in text.lines()) {
            if (line.startsWith("```")) {
                close()
                val code = fence
                if (code != null) out += MdBlock(listOf(MdSpan(code.joinToString("\n"), code = true)), fence = true)
                fence = if (code == null) mutableListOf() else null
                continue
            }
            if (fence != null) { fence += line; continue }
            val heading = HEADING.find(line)
            val item = ITEM.find(line)
            when {
                line.isBlank() -> close()
                heading != null -> {
                    close()
                    out += MdBlock(inline(heading.groupValues[2]), heading = heading.groupValues[1].length)
                }
                item != null -> {
                    close()
                    val (space, marker, body) = item.destructured
                    open = MdBlock(emptyList(), marker = if (marker[0].isDigit()) marker else "•", indent = if (space.length >= 2) 1 else 0) to body
                }
                else -> open = open?.let { (block, raw) -> block to raw + " " + line.trim() } ?: (MdBlock(emptyList()) to line.trim())
            }
        }
        close()
        return out
    }

    /** Plain [text], e.g. an API error, with its bare URLs as links. Punctuation after a URL isn't part of it. */
    fun linkify(text: String): List<MdSpan> = buildList {
        var at = 0
        for (m in URL.findAll(text)) {
            if (m.range.first > at) add(MdSpan(text.substring(at, m.range.first)))
            add(MdSpan(m.value, url = m.value))
            at = m.range.last + 1
        }
        if (at < text.length) add(MdSpan(text.substring(at)))
    }

    private fun inline(s: String): List<MdSpan> = buildList {
        var at = 0
        for (m in INLINE.findAll(s)) {
            if (m.range.first > at) add(MdSpan(s.substring(at, m.range.first)))
            val (bold, code, label, url) = m.destructured
            add(
                when {
                    bold.isNotEmpty() -> MdSpan(bold, bold = true)
                    code.isNotEmpty() -> MdSpan(code, code = true)
                    else -> MdSpan(label, url = url)
                },
            )
            at = m.range.last + 1
        }
        if (at < s.length) add(MdSpan(s.substring(at)))
    }
}
