package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.build.Play
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.model.bundleTask
import com.fivesky.fbpublisher.model.isProductionTrack
import com.fivesky.fbpublisher.model.playKeysBesides
import com.fivesky.fbpublisher.model.playPackageName
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.IdeBorderFactory
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.HierarchyEvent
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent
import javax.swing.JPanel
import com.fivesky.fbpublisher.model.Project as FbProject
import com.intellij.openapi.project.Project as IdeProject

/** Google Play tab: publishing form, with the setup guide below it until a key is chosen. */
class PlayPanel(private val ide: IdeProject, private val service: FbpubService) {

    private val key = TextFieldWithBrowseButton().apply {
        (textField as? JBTextField)?.emptyText?.text = str("ide.play.key_hint")
        addActionListener { chooseKey() }
    }
    private val reuse = ActionLink(str("ide.play.key_reuse")) { chooseOtherKey(it.source as JComponent) }
    private val pkg = JBTextField()
    private val track = ComboBox<String>()
    private val notes = JBTextArea(4, 0).apply { lineWrap = true; wrapStyleWord = true }
    private val draft = JBCheckBox(str("play.draft"))
    private val target = JBLabel()

    /** Result of Check Access: in the form rather than a dialog, so its links can be clicked and the text copied. */
    private val status = htmlPane().apply { isOpaque = false; isVisible = false }

    /** The project the fields were filled from: edits always go back to it, even after a switch. */
    private var shown: FbProject? = null
    private val shownId get() = shown?.id

    private val form = panel {
        row(str("ide.play.project")) { cell(target) }
        row(str("ide.play.key")) { cell(key).align(AlignX.FILL) }
        row("") { cell(reuse) }
        row(str("ide.play.package")) { cell(pkg).align(AlignX.FILL) }
        row(str("ide.play.track")) {
            cell(track)
            button(str("ide.play.check")) { checkAccess() }
        }
        row { cell(status).align(AlignX.FILL) }
        row { label(str("ide.play.notes", Play.MAX_NOTES)) }
        row { cell(JBScrollPane(notes).apply { border = IdeBorderFactory.createBorder() }).align(AlignX.FILL) }
        row { cell(draft) }
    }.withBorder(JBUI.Borders.empty(8, 12))

    private val guide = guidePanel(Guide.GOOGLE_PLAY)

    val component = JPanel(BorderLayout()).apply {
        add(form, BorderLayout.NORTH)
        add(guide, BorderLayout.CENTER)
        // The flavor is picked in the build tab, so re-read it whenever this tab comes up.
        addHierarchyListener { if (it.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L) if (isShowing) refresh() else save() }
    }

    init {
        val saveOnBlur = object : FocusAdapter() {
            override fun focusLost(e: FocusEvent) {
                save()
                showTarget()
            }
        }
        listOf(key.textField, pkg, notes).forEach { it.addFocusListener(saveOnBlur) }
        service.onChanged += ::refresh
        refresh()
    }

    private fun refresh() {
        save() // don't lose text typed just before a project switch
        val p = service.current()
        if (shownId != p?.id) showStatus("")
        shown = p
        key.text = p?.playKeyPath.orEmpty()
        pkg.text = p?.playPackage.orEmpty()
        notes.text = p?.playNotes.orEmpty()
        draft.isSelected = p?.playDraft == true
        fillTracks(emptyList(), p?.playTrack ?: "internal")
        showTarget()
    }

    private fun showTarget() {
        val p = service.target()
        target.text = p?.let { "${it.name} · ${it.bundleTask ?: it.gradleTask}" } ?: str("ide.no_selection")
        pkg.emptyText.text = p?.copy(playPackage = "")?.playPackageName.orEmpty().ifBlank { "com.example.app" }
        guide.isVisible = key.text.isBlank()
        reuse.isVisible = shown?.let { service.projects().playKeysBesides(fields(it)).isNotEmpty() } == true
        component.revalidate()
    }

    private fun fillTracks(extra: List<String>, selected: String) {
        track.model = DefaultComboBoxModel((Play.DEFAULT_TRACKS + extra + selected).distinct().toTypedArray())
        track.selectedItem = selected
    }

    private fun fields(p: FbProject) = p.copy(
        playKeyPath = key.text.trim(),
        playPackage = pkg.text.trim(),
        playTrack = track.selectedItem as? String ?: "internal",
        playNotes = notes.text,
        playDraft = draft.isSelected,
    )

    /** Only when something was edited here: otherwise it would undo changes made in the app or CLI. */
    private fun save() {
        val before = shown ?: return
        val edited = fields(before)
        if (edited == before) return
        service.edit(before.id, ::fields)
        shown = edited
    }

    /** Reuse a key another project already has: one service account usually publishes them all. */
    private fun chooseOtherKey(anchor: JComponent) {
        val p = shown ?: return
        val keys = service.projects().playKeysBesides(fields(p))
        JBPopupFactory.getInstance().createPopupChooserBuilder(keys.keys.toList())
            .setTitle(str("ide.play.key_reuse_title"))
            .setRenderer(SimpleListCellRenderer.create("") { "${keys[it].orEmpty().joinToString()} — ${it.substringAfterLast('/')}" })
            .setItemChosenCallback { key.text = it; save(); showTarget() }
            .createPopup().showUnderneathOf(anchor)
    }

    private fun chooseKey() {
        val file = FileChooser.chooseFile(
            FileChooserDescriptorFactory.createSingleFileDescriptor("json").withTitle(str("ide.play.key_dialog")), ide, null,
        ) ?: return
        key.text = file.path
        save()
        showTarget()
    }

    private fun showStatus(message: String) {
        status.text = messageHtml(message)
        status.isVisible = message.isNotEmpty()
        component.revalidate()
    }

    private fun checkAccess() {
        save()
        val p = service.target() ?: return
        showStatus(str("common.checking"))
        service.loadTracks(p) { result ->
            ApplicationManager.getApplication().invokeLater({
                if (shownId != p.id) return@invokeLater // another project is on screen now
                result
                    .onSuccess {
                        fillTracks(it, track.selectedItem as? String ?: p.playTrack)
                        showStatus(str("ide.play.access_ok", p.playPackageName, it.joinToString()))
                    }
                    .onFailure { showStatus(it.message ?: it.toString()) }
            }, ide.disposed)
        }
    }

    val hasKey get() = key.text.isNotBlank()

    fun publish() {
        save()
        val p = service.target() ?: return Messages.showErrorDialog(ide, str("ide.play.add_first"), "Google Play")
        var rollout = false
        if (isProductionTrack(p.playTrack) && !p.playDraft) {
            val choice = Messages.showDialog(
                ide, str("play.production_text", p.playPackageName),
                str("ide.play.production_title"), arrayOf(str("ide.play.create_draft"), str("ide.play.roll_out"), str("common.cancel")), 0, Messages.getWarningIcon(),
            )
            if (choice != 0 && choice != 1) return
            rollout = choice == 1
        }
        service.run(
            str("guide.google_play"),
            { project, onLine -> Runner.buildAndPublish(project, rollout, onLine = onLine) },
            prepare = { it.copy(gradleTask = it.bundleTask ?: it.gradleTask, firebaseGroups = "") },
        )
    }
}
