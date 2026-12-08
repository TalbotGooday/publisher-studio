package com.fivesky.fbpublisher.idea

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
        renderer = SimpleListCellRenderer.create("") { it.ifEmpty { "no flavor" } }
    }
    private val typeBox = ComboBox(arrayOf("Debug", "Release"))
    private val notes = JBTextArea(4, 0).apply {
        lineWrap = true
        wrapStyleWord = true
        emptyText.text = "What's new for testers (optional)"
        toolTipText = "Shown to testers in the App Distribution email and app. Remembered for the next upload."
    }

    private var releases: List<Release> = emptyList()
    private var nextPage: String? = null
    /** Bumped on every fresh load, so a reply for an older flavor/app is dropped. */
    private var generation = 0
    private val moreButton = JButton("Load more").apply {
        isVisible = false
        addActionListener { loadReleases(more = true) }
    }
    private val model = object : DefaultTableModel(arrayOf("Version", "Build", "Uploaded", "Notes"), 0) {
        override fun isCellEditable(row: Int, column: Int) = false
    }
    private val table = JBTable(model).apply {
        toolTipText = "Double-click to open the release in the Firebase console"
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
        row("Flavor:") {
            cell(flavorBox).align(AlignX.FILL).resizableColumn()
            cell(InplaceButton(IconButton("Guide: ${Guide.VARIANTS.title}", AllIcons.Actions.Help)) { service.openGuide(Guide.VARIANTS) })
        }
        row("Build type:") { cell(typeBox) }
        row { label("Release notes:") }
        row { cell(JBScrollPane(notes).apply { border = IdeBorderFactory.createBorder() }).align(AlignX.FILL) }
        separator()
        row {
            label("Published builds")
            cell(InplaceButton(IconButton("Reload published builds from Firebase", AllIcons.Actions.Refresh)) { loadReleases() })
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
            table.emptyText.text = "No Firebase app selected"
            return
        }
        table.emptyText.text = "Loading…"
        service.loadReleases(appId, nextPage) { result ->
            ApplicationManager.getApplication().invokeLater {
                if (gen != generation) return@invokeLater // flavor/app changed meanwhile
                result
                    .onSuccess { page ->
                        releases = releases + page.releases
                        nextPage = page.nextPageToken
                        moreButton.isVisible = nextPage != null
                        page.releases.forEach { model.addRow(arrayOf(it.version, it.build, it.uploadedAt, it.notes.lineSequence().first())) }
                        table.emptyText.text = "Nothing published yet"
                    }
                    .onFailure {
                        table.emptyText.text = it.message ?: "Couldn't load releases"
                        moreButton.isVisible = nextPage != null // let a failed "more" be retried
                    }
            }
        }
    }
}
