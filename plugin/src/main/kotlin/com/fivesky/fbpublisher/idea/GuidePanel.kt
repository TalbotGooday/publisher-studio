package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.guide.Markdown
import com.fivesky.fbpublisher.guide.MdSpan
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.HTMLEditorKitBuilder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JEditorPane
import javax.swing.JPanel
import javax.swing.event.HyperlinkEvent

/** A tutorial from :core in a scroll pane — the Swing twin of the desktop app's GuideView. */
fun guidePanel(guide: Guide) = JBScrollPane(
    htmlPane().apply {
        border = JBUI.Borders.empty(8, 12)
        text = html(guide)
        caretPosition = 0
    },
).apply { border = JBUI.Borders.empty() }

/** Selectable HTML text whose links open in the browser. */
fun htmlPane() = JEditorPane().apply {
    editorKit = HTMLEditorKitBuilder().withWordWrapViewFactory().build()
    isEditable = false
    addHyperlinkListener { e -> if (e.eventType == HyperlinkEvent.EventType.ACTIVATED) e.url?.let { BrowserUtil.browse(it) } }
}

/** A plain message, e.g. an API error, with its bare URLs as links. */
fun messageHtml(text: String) = Markdown.linkify(text).joinToString("", "<html><body>", "</body></html>", transform = ::html)

/** Styles are inline: what the IDE's default stylesheet gives headings and code varies between versions. */
private const val MONO = "font-family: monospace"

private fun html(guide: Guide) = guide.blocks.joinToString("", "<html><body>", "</body></html>") { b ->
    val body = b.spans.joinToString("", transform = ::html)
    when {
        // Not <pre>: it never wraps. Indents are margins, not &nbsp;, which would break pasted code.
        b.fence -> b.spans.single().text.lines().joinToString("", "<div style='margin: 6px 8px; $MONO'>", "</div>") { line ->
            val code = line.trimStart()
            "<div style='margin-left: ${7 * (line.length - code.length)}px'>${StringUtil.escapeXmlEntities(code).ifEmpty { "<br>" }}</div>"
        }
        b.heading > 0 -> "<p style='margin: ${if (b.heading == 1) 0 else 12}px 0 4px 0; font-size: ${if (b.heading == 1) 150 else 120}%'><b>$body</b></p>"
        b.marker.isNotEmpty() -> "<p style='margin: 3px 0 3px ${8 + 16 * b.indent}px'>${b.marker}&nbsp;$body</p>"
        else -> "<p style='margin: 6px 0'>$body</p>"
    }
}

private fun html(s: MdSpan): String {
    val text = StringUtil.escapeXmlEntities(s.text)
    return when {
        s.url != null -> "<a href=\"${StringUtil.escapeXmlEntities(s.url!!)}\"><u>$text</u></a>"
        s.bold -> "<b>$text</b>"
        s.code -> "<span style='$MONO'>$text</span>"
        else -> text
    }
}

/** Guides tab: a picker over the tutorials (tabs wouldn't fit the narrow tool window). */
class GuidesPanel {
    private val picker = ComboBox(Guide.entries.toTypedArray()).apply { renderer = SimpleListCellRenderer.create("") { it.title } }
    private var shown = guidePanel(Guide.entries.first())

    val component: JPanel = JPanel(BorderLayout()).apply {
        add(JPanel(BorderLayout()).apply { border = JBUI.Borders.empty(8, 12); add(picker) }, BorderLayout.NORTH)
        add(shown, BorderLayout.CENTER)
    }

    init {
        picker.addActionListener {
            component.remove(shown)
            shown = guidePanel(picker.selectedItem as Guide)
            component.add(shown, BorderLayout.CENTER)
            component.revalidate()
            component.repaint()
        }
    }

    fun open(guide: Guide) {
        picker.selectedItem = guide
    }
}
