package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.guide.Guide
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogBuilder
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.IdeBorderFactory
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.AlignY
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.JBUI
import javax.swing.DefaultCellEditor
import javax.swing.JComponent
import javax.swing.ListSelectionModel
import javax.swing.event.DocumentEvent
import javax.swing.table.AbstractTableModel
import com.intellij.openapi.project.Project as IdeProject

/** Webhook builder: one row per hook (on/off, event, URL); headers of the selected row below. */
class HooksDialog(ide: IdeProject, initial: List<Hook>) : DialogWrapper(ide) {

    private val rows = initial.toMutableList()
    val hooks: List<Hook> get() = rows.toList()

    private val model = object : AbstractTableModel() {
        private val names = arrayOf("On", "Event", "URL", "JSON body (blank = default)")
        override fun getRowCount() = rows.size
        override fun getColumnCount() = names.size
        override fun getColumnName(c: Int) = names[c]
        override fun getColumnClass(c: Int): Class<*> = if (c == 0) java.lang.Boolean::class.java else Any::class.java
        override fun isCellEditable(r: Int, c: Int) = true
        override fun getValueAt(r: Int, c: Int): Any = rows[r].let { h ->
            when (c) { 0 -> h.enabled; 1 -> h.event; 2 -> h.url; else -> h.body }
        }
        override fun setValueAt(v: Any?, r: Int, c: Int) {
            rows[r] = rows[r].let { h ->
                when (c) {
                    0 -> h.copy(enabled = v as Boolean)
                    1 -> h.copy(event = v as HookEvent)
                    2 -> h.copy(url = (v as String).trim())
                    else -> h.copy(body = v as String)
                }
            }
        }
    }

    private val table = JBTable(model).apply {
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        columnModel.getColumn(0).maxWidth = 40
        columnModel.getColumn(1).preferredWidth = 150
        columnModel.getColumn(1).cellEditor = DefaultCellEditor(ComboBox(HookEvent.entries.toTypedArray()))
        columnModel.getColumn(2).preferredWidth = 300
        columnModel.getColumn(3).preferredWidth = 300
        emptyText.text = "No webhooks — add one with +"
    }

    private val headers = JBTextArea(4, 0).apply {
        emptyText.text = "Authorization: Bearer …"
        toolTipText = "Extra request headers for the selected hook, one per line: Name: value"
        isEnabled = false
    }

    /** Set while loading the selected row's headers, so the listener doesn't write them back. */
    private var filling = false

    init {
        title = "Webhooks"
        table.selectionModel.addListSelectionListener {
            val i = table.selectedRow
            filling = true
            headers.text = rows.getOrNull(i)?.headers.orEmpty()
            headers.isEnabled = i >= 0
            filling = false
        }
        headers.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: DocumentEvent) {
                val i = table.selectedRow
                if (!filling && i >= 0) rows[i] = rows[i].copy(headers = headers.text)
            }
        })
        init()
    }

    override fun createCenterPanel(): JComponent {
        val list = ToolbarDecorator.createDecorator(table)
            .setAddAction {
                stopEditing()
                rows += Hook()
                model.fireTableRowsInserted(rows.lastIndex, rows.lastIndex)
                table.selectionModel.setSelectionInterval(rows.lastIndex, rows.lastIndex)
            }
            .setRemoveAction {
                stopEditing()
                val i = table.selectedRow.takeIf { it >= 0 } ?: return@setRemoveAction
                rows.removeAt(i)
                model.fireTableRowsDeleted(i, i)
            }
            .disableUpDownActions()
            .createPanel()
        return panel {
            row { cell(list).align(AlignX.FILL).align(AlignY.FILL) }.resizableRow()
            row { label("Headers of the selected hook:") }
            row { cell(JBScrollPane(headers).apply { border = IdeBorderFactory.createBorder() }).align(AlignX.FILL) }
            row { comment("JSON body placeholders: {event} {project} {task} {appId} {message} {apk} {timestamp} — put them inside quotes.") }
            row {
                // A modal dialog covers the Guides tab, so the guide opens in its own window.
                link("Guide with Telegram and Slack examples") {
                    DialogBuilder(table).apply {
                        setTitle(Guide.WEBHOOKS.title)
                        setCenterPanel(guidePanel(Guide.WEBHOOKS).apply { preferredSize = JBUI.size(560, 600) })
                        removeAllActions()
                        addCloseButton()
                    }.show()
                }
            }
            row { comment("Fired by Distribute / Run on Device, the desktop app and the fbpub CLI alike. A failing hook never fails the build.") }
        }.apply { preferredSize = java.awt.Dimension(820, 400) }
    }

    private fun stopEditing() {
        table.cellEditor?.stopCellEditing()
    }

    override fun doOKAction() {
        stopEditing() // keep a URL that is still being typed
        super.doOKAction()
    }
}
