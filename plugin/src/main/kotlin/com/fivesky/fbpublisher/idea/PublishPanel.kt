package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.build.Release
import com.fivesky.fbpublisher.guide.Guide
import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.ui.InplaceButton
import com.intellij.openapi.ui.popup.IconButton
import com.intellij.ui.IdeBorderFactory
import com.intellij.util.ui.JBUI
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.JBTable
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JPanel
import java.awt.BorderLayout
import java.awt.CardLayout
import javax.swing.event.DocumentEvent
import javax.swing.table.DefaultTableModel

/** Variant form (flavor, build type, release notes) plus the builds already published for that flavor's app. */
class PublishPanel(private val service: FbpubService) {

    private val flavorBox = ComboBox<String>().apply {
        renderer = SimpleListCellRenderer.create("") { it.ifEmpty { str("ide.no_flavor") } }
    }
    private val typeBox = ComboBox(arrayOf("Debug", "Release"))
    private val notes = JBTextArea(4, 0).apply {
        lineWrap = true
        wrapStyleWord = true
        emptyText.text = str("ide.notes_hint")
        toolTipText = str("ide.notes_about")
    }

    private var releases: List<Release> = emptyList()
    private var nextPage: String? = null
    /** Bumped on every fresh load, so a reply for an older flavor/app is dropped. */
    private var generation = 0
    private val moreButton = JButton(str("common.load_more")).apply {
        isVisible = false
        addActionListener { loadReleases(more = true) }
    }
    private val model = object : DefaultTableModel(arrayOf(str("releases.version"), str("ide.releases.build"), str("ide.releases.uploaded"), str("ide.releases.notes")), 0) {
        override fun isCellEditable(row: Int, column: Int) = false
    }
    private val table = JBTable(model).apply {
        toolTipText = str("ide.releases.open")
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount != 2) return
                releases.getOrNull(rowAtPoint(e.point))?.consoleUri?.takeIf { it.isNotBlank() }?.let(BrowserUtil::browse)
            }
        })
    }

    /** Set while filling the fields from the service, so their listeners don't write back. */
    private var filling = false

    private val form = panel {
        row(str("ide.flavor")) {
            cell(flavorBox).align(AlignX.FILL).resizableColumn()
            cell(InplaceButton(IconButton(str("ide.guide", Guide.VARIANTS.title), AllIcons.Actions.Help)) { service.openGuide(Guide.VARIANTS) })
        }
        row(str("ide.type")) { cell(typeBox) }
        row { label(str("ide.notes")) }
        row { cell(JBScrollPane(notes).apply { border = IdeBorderFactory.createBorder() }).align(AlignX.FILL) }
        separator()
        row {
            label(str("block.releases"))
            cell(InplaceButton(IconButton(str("ide.releases.reload"), AllIcons.Actions.Refresh)) { loadReleases() })
        }
    }.withBorder(JBUI.Borders.empty(0, 12))

    /** The form gets side padding; the table runs edge to edge. */
    private val publishing = JPanel(BorderLayout()).apply {
        add(form, BorderLayout.NORTH)
        add(JBScrollPane(table), BorderLayout.CENTER)
        add(JPanel().apply { add(moreButton) }, BorderLayout.SOUTH)
    }

    /** First run: no projects yet, so the getting-started guide takes the form's place. */
    private val cards = CardLayout()
    val component = JPanel(cards).apply {
        add(publishing, "form")
        add(guidePanel(Guide.FIREBASE), "guide")
    }

    init {
        flavorBox.addActionListener {
            if (filling) return@addActionListener
            service.flavor = flavorBox.selectedItem as? String ?: ""
            loadReleases() // another flavor usually means another Firebase app
        }
        typeBox.addActionListener { if (!filling) service.buildType = typeBox.selectedItem as String }
        notes.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: DocumentEvent) { if (!filling) service.notes = notes.text }
        })
        service.onChanged += ::refresh
        refresh()
    }

    private fun refresh() {
        filling = true
        val p = service.current()
        flavorBox.model = DefaultComboBoxModel((listOf("") + p?.flavors.orEmpty()).toTypedArray())
        flavorBox.selectedItem = service.effectiveFlavor()
        typeBox.selectedItem = service.effectiveBuildType()
        notes.text = service.effectiveNotes()
        filling = false
        cards.show(component, if (service.projects().isEmpty()) "guide" else "form")
        loadReleases()
    }

    /** Fresh first page, or with [more] the next page appended to the table. */
    private fun loadReleases(more: Boolean = false) {
        if (!more) {
            generation++
            model.rowCount = 0
            releases = emptyList()
            nextPage = null
        }
        val gen = generation
        moreButton.isVisible = false
        val appId = service.target()?.firebaseAppId.orEmpty()
        if (appId.isBlank()) {
            table.emptyText.text = str("releases.no_app")
            return
        }
        table.emptyText.text = str("releases.loading")
        service.loadReleases(appId, nextPage) { result ->
            ApplicationManager.getApplication().invokeLater {
                if (gen != generation) return@invokeLater // flavor/app changed meanwhile
                result
                    .onSuccess { page ->
                        releases = releases + page.releases
                        nextPage = page.nextPageToken
                        moreButton.isVisible = nextPage != null
                        page.releases.forEach { model.addRow(arrayOf(it.version, it.build, it.uploadedAt, it.notes.lineSequence().first())) }
                        table.emptyText.text = str("releases.empty")
                    }
                    .onFailure {
                        table.emptyText.text = it.message ?: str("releases.failed")
                        moreButton.isVisible = nextPage != null // let a failed "more" be retried
                    }
            }
        }
    }
}
