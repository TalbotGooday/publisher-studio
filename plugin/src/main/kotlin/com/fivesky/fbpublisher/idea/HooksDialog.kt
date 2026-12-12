package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Hook
import com.fivesky.fbpublisher.model.HookEvent
import com.fivesky.fbpublisher.guide.Guide
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.CheckBoxList
import com.intellij.ui.SimpleListCellRenderer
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
import com.fivesky.fbpublisher.model.Project as FbProject

/** Webhook builder: one row per hook (on/off, event, URL); headers of the selected row below. */
/** [others]: projects whose webhooks can be copied in. */
class HooksDialog(private val ide: IdeProject, initial: List<Hook>, private val others: List<FbProject>) : DialogWrapper(ide) {

    private val rows = initial.toMutableList()
    val hooks: List<Hook> get() = rows.toList()

    private val model = object : AbstractTableModel() {
        private val names = arrayOf(str("ide.hooks.on"), str("ide.hooks.event"), "URL", str("ide.hooks.body"))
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
        emptyText.text = str("ide.hooks.empty")
    }

    private val headers = JBTextArea(4, 0).apply {
        emptyText.text = "Authorization: Bearer …"
        toolTipText = str("ide.hooks.headers_hint")
        isEnabled = false
    }

    /** Set while loading the selected row's headers, so the listener doesn't write them back. */
    private var filling = false

    init {
        title = str("block.webhooks")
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
            .addExtraAction(object : DumbAwareAction(str("hooks.copy_from"), null, AllIcons.Actions.Copy) {
                override fun getActionUpdateThread() = ActionUpdateThread.EDT
                override fun update(e: AnActionEvent) { e.presentation.isEnabled = others.isNotEmpty() }
                override fun actionPerformed(e: AnActionEvent) {
                    stopEditing()
                    val pick = CopyHooksDialog(ide, others)
                    if (!pick.showAndGet() || pick.picked.isEmpty()) return
                    val from = rows.size
                    rows += pick.picked
                    model.fireTableRowsInserted(from, rows.lastIndex)
                }
            })
            .disableUpDownActions()
            .createPanel()
        return panel {
            row { cell(list).align(AlignX.FILL).align(AlignY.FILL) }.resizableRow()
            row { label(str("ide.hooks.headers")) }
            row { cell(JBScrollPane(headers).apply { border = IdeBorderFactory.createBorder() }).align(AlignX.FILL) }
            row { comment(str("ide.hooks.placeholders")) }
            row {
                // A modal dialog covers the Guides tab, so the guide opens in its own window.
                link(str("ide.hooks.guide")) {
                    DialogBuilder(table).apply {
                        setTitle(Guide.WEBHOOKS.title)
                        setCenterPanel(guidePanel(Guide.WEBHOOKS).apply { preferredSize = JBUI.size(560, 600) })
                        removeAllActions()
                        addCloseButton()
                    }.show()
                }
            }
            row { comment(str("ide.hooks.about")) }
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

/** Pick a source project, tick which of its webhooks to copy. */
private class CopyHooksDialog(ide: IdeProject, private val sources: List<FbProject>) : DialogWrapper(ide) {
    private val source = ComboBox(sources.toTypedArray()).apply {
        renderer = SimpleListCellRenderer.create("") { it.name }
    }
    private val list = CheckBoxList<Int>()

    /** Ticked hooks of the chosen project, in their original order. */
    val picked: List<Hook>
        get() = (source.selectedItem as FbProject).hooks.filterIndexed { i, _ -> list.isItemSelected(i) }

    init {
        title = str("hooks.copy_title")
        source.addActionListener { fill() }
        fill()
        init()
    }

    private fun fill() {
        val hooks = (source.selectedItem as FbProject).hooks
        list.clear()
        hooks.forEachIndexed { i, h -> list.addItem(i, "${h.event.name.lowercase()} → ${h.url.ifBlank { str("common.none") }}", true) }
    }

    override fun createCenterPanel(): JComponent = panel {
        row(str("hooks.copy_source")) { cell(source).align(AlignX.FILL) }
        row { cell(JBScrollPane(list)).align(AlignX.FILL).align(AlignY.FILL) }.resizableRow()
    }.apply { preferredSize = java.awt.Dimension(560, 320) }
}
