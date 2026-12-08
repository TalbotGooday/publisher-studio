package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.build.Check
import com.fivesky.fbpublisher.guide.Guide
import com.intellij.icons.AllIcons
import com.intellij.openapi.application.ApplicationManager
import com.intellij.ui.components.JBLabel
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

/** Troubleshooting tab: environment check results above the list of common problems. */
class TroubleshootingPanel(private val service: FbpubService) {
    private val results = JPanel(BorderLayout())
    var checking = false
        private set

    val component = JPanel(BorderLayout()).apply {
        add(results, BorderLayout.NORTH)
        add(guidePanel(Guide.TROUBLESHOOTING), BorderLayout.CENTER)
    }

    fun check() {
        if (checking) return
        checking = true
        show(JBLabel(str("common.checking")).apply { border = JBUI.Borders.empty(8, 12) })
        service.checkSetup { checks ->
            ApplicationManager.getApplication().invokeLater {
                checking = false
                show(table(checks))
            }
        }
    }

    internal fun table(checks: List<Check>): JComponent = panel {
        checks.forEach { c ->
            row {
                icon(if (c.ok) AllIcons.General.InspectionsOK else AllIcons.General.Warning)
                text("<b>${c.name}</b>: ${com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(c.detail)}")
            }
        }
        separator()
    }.withBorder(JBUI.Borders.empty(8, 12, 0, 12))

    private fun show(content: JComponent) {
        results.removeAll()
        results.add(content)
        results.revalidate()
        results.repaint()
    }
}
