package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Runner
import com.fivesky.fbpublisher.guide.Guide
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ex.ComboBoxAction
import com.intellij.openapi.actionSystem.KeepPopupOnPerform
import com.intellij.openapi.actionSystem.ToggleAction
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import java.io.File
import javax.swing.Icon
import javax.swing.JComponent
import com.fivesky.fbpublisher.model.Project as FbProject
import com.intellij.openapi.project.Project as IdeProject

/** Tool window: run buttons and project pickers in the toolbar, the variant form and published builds below. */
class FbpubToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: IdeProject, toolWindow: ToolWindow) {
        val service = project.service<FbpubService>()

        val actions = DefaultActionGroup(
            RunAction(str("ide.distribute"), str("ide.distribute.about"), AllIcons.Actions.Upload, Runner::buildAndDistribute, remember = true),
            RunAction(str("ide.launch"), str("ide.launch.about"), AllIcons.Actions.Execute, { p, onLine ->
                val chooseDevice: suspend (List<Runner.Device>) -> Runner.Device? = { devices ->
                    var picked = -1
                    ApplicationManager.getApplication().invokeAndWait {
                        val names = devices.map { "${it.name} (${it.serial})" }.toTypedArray()
                        picked = Messages.showChooseDialog(
                            project, str("run.choose_device"), str("ide.launch"), Messages.getQuestionIcon(), names, names[0],
                        )
                    }
                    devices.getOrNull(picked)
                }
                Runner.buildAndLaunch(p, onLine, chooseDevice) { pkg ->
                    var ok = false
                    ApplicationManager.getApplication().invokeAndWait {
                        ok = Messages.showYesNoDialog(
                            project, str("run.incompatible_text", pkg), str("run.incompatible_title"),
                            str("run.uninstall_install"), str("common.cancel"), Messages.getWarningIcon(),
                        ) == Messages.YES
                    }
                    ok
                }
            }),
            StopAction(),
            Separator(),
            ProjectAction(),
            AppAction(),
            GroupsAction(),
            Separator(),
            AddAction(),
            RenameAction(),
            HooksAction(),
            RemoveAction(),
            RescanAction(),
            GuideAction(Guide.FIREBASE),
        )
        val play = PlayPanel(project, service)
        val playActions = DefaultActionGroup(PublishAction(play), StopAction(), Separator(), GuideAction(Guide.GOOGLE_PLAY))
        val trouble = TroubleshootingPanel(service)
        val troubleActions = DefaultActionGroup(
            CheckAction(trouble),
            RunAction(str("fix.clean"), str("ide.clean.about"), AllIcons.Actions.GC, Runner::clean),
            RunAction(str("fix.restart_adb"), str("ide.restart_adb.about"), AllIcons.Actions.Restart, { _, onLine -> Runner.restartAdb(onLine) }),
            StopAction(),
        )
        val guides = GuidesPanel()

        val contents = toolWindow.contentManager
        fun tab(title: String, component: JComponent) =
            ContentFactory.getInstance().createContent(component, title, false).also { contents.addContent(it) }
        tab(str("block.build"), withToolbar(actions, PublishPanel(service).component))
        tab("Google Play", withToolbar(playActions, play.component))
        tab(str("block.troubleshooting"), withToolbar(troubleActions, trouble.component))
        val guidesTab = tab(str("block.guides"), guides.component)
        service.openGuide = { guide ->
            guides.open(guide)
            toolWindow.activate { contents.setSelectedContent(guidesTab) }
        }

        ApplicationManager.getApplication().executeOnPooledThread {
            service.checkFirebaseCli()
            service.reloadGroups(quiet = true)
        }
    }

    private fun withToolbar(actions: DefaultActionGroup, content: JComponent) = SimpleToolWindowPanel(true, true).apply {
        setContent(content)
        toolbar = ActionManager.getInstance().createActionToolbar("PublisherStudio", actions, true)
            .also { it.targetComponent = this }.component
    }
}

private val AnActionEvent.service: FbpubService? get() = project?.service<FbpubService>()

private class RunAction(
    text: String,
    description: String,
    icon: Icon,
    private val pipeline: suspend (FbProject, (LogLine) -> Unit) -> Boolean,
    private val remember: Boolean = false,
) : AnAction(text, description, icon), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.isRunning == false
    }

    override fun actionPerformed(e: AnActionEvent) {
        e.service?.run(templateText.orEmpty(), pipeline, remember)
    }
}

/** Publish to Google Play; production asks first. Off until a key is chosen. */
private class PublishAction(private val panel: PlayPanel) :
    AnAction(str("action.publish"), str("ide.publish.about"), AllIcons.Actions.Upload), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.EDT // reads the form
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.isRunning == false && panel.hasKey
    }

    override fun actionPerformed(e: AnActionEvent) = panel.publish()
}

private class CheckAction(private val panel: TroubleshootingPanel) :
    AnAction(str("ide.check"), str("ide.check.about"), AllIcons.Actions.Checked), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.EDT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = !panel.checking
    }

    override fun actionPerformed(e: AnActionEvent) = panel.check()
}

/** Opens [guide] in the Guides tab. */
private class GuideAction(private val guide: Guide) : AnAction(str("ide.guide", guide.title), null, AllIcons.Actions.Help), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        e.service?.openGuide?.invoke(guide)
    }
}

private class StopAction : AnAction(str("ide.stop"), str("ide.stop.about"), AllIcons.Actions.Suspend), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.isRunning == true
    }

    override fun actionPerformed(e: AnActionEvent) = e.service?.stop() ?: Unit
}

/** Pick a folder and run it through the same analysis the CLI's `fbpub add` uses. */
private class AddAction : AnAction(str("ide.add"), str("ide.add.about"), AllIcons.General.Add), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        val ide = e.project ?: return
        val dir = FileChooser.chooseFile(
            FileChooserDescriptorFactory.createSingleFolderDescriptor().withTitle(str("ide.add.dialog")),
            ide,
            null,
        ) ?: return
        val service = ide.service<FbpubService>()
        ApplicationManager.getApplication().executeOnPooledThread { service.addProject(File(dir.path)) }
    }
}

private class RemoveAction : AnAction(str("ide.remove"), str("ide.remove.about"), AllIcons.General.Remove), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        val service = e.service
        e.presentation.isEnabled = service != null && !service.isRunning && service.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val service = e.service ?: return
        val target = service.current() ?: return
        val ok = Messages.showYesNoDialog(
            e.project, str("ide.remove.text", target.name), str("ide.remove"), Messages.getQuestionIcon(),
        ) == Messages.YES
        if (ok) service.removeProject(target.id)
    }
}

private class RenameAction : AnAction(str("ide.rename"), str("ide.rename.about"), AllIcons.Actions.Edit), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val service = e.service ?: return
        val target = service.current() ?: return
        val name = Messages.showInputDialog(e.project, str("ide.rename.label"), str("ide.rename"), null, target.name, null)
            ?.trim()?.takeIf { it.isNotEmpty() } ?: return
        service.rename(name)
    }
}

private class HooksAction : AnAction(str("ide.hooks"), str("ide.hooks.action_about"), AllIcons.General.Web), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        val service = e.service
        e.presentation.isEnabled = service != null && !service.isRunning && service.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val ide = e.project ?: return
        val service = e.service ?: return
        val target = service.current() ?: return
        val dialog = HooksDialog(ide, target.hooks, service.projects().filter { it.id != target.id && it.hooks.isNotEmpty() })
        if (dialog.showAndGet()) service.setHooks(dialog.hooks)
    }
}

private class RescanAction : AnAction(str("ide.rescan"), str("ide.rescan.about"), AllIcons.Actions.Refresh), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun actionPerformed(e: AnActionEvent) {
        val service = e.service ?: return
        ApplicationManager.getApplication().executeOnPooledThread { service.rescanFlavors() }
    }
}

/** Toolbar dropdown over a list of `value to label` items, writing the pick back into the service. */
private abstract class ChoiceAction : ComboBoxAction(), DumbAware {
    protected abstract fun items(service: FbpubService): List<Pair<String, String>>
    protected abstract fun current(service: FbpubService): String
    protected abstract fun select(service: FbpubService, value: String)

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val service = e.service
        e.presentation.text = service?.let { s ->
            val value = current(s)
            items(s).firstOrNull { it.first == value }?.second ?: value
        }.orEmpty()
        e.presentation.isEnabled = service?.isRunning == false
    }

    override fun createPopupActionGroup(button: JComponent, dataContext: DataContext): DefaultActionGroup {
        val service = CommonDataKeys.PROJECT.getData(dataContext)?.service<FbpubService>()
            ?: return DefaultActionGroup()
        return DefaultActionGroup(
            items(service).map { (value, label) ->
                object : AnAction(label), DumbAware {
                    override fun actionPerformed(e: AnActionEvent) = select(service, value)
                }
            },
        )
    }
}

/** Every configured project, so another one can be built without reopening it in the IDE. */
private class ProjectAction : ChoiceAction() {
    override fun items(service: FbpubService) = service.projects().map { it.id to it.name }
    override fun current(service: FbpubService) = service.current()?.id.orEmpty()
    override fun select(service: FbpubService, value: String) = service.select(value)

    override fun update(e: AnActionEvent) {
        super.update(e)
        e.presentation.text = e.presentation.text.ifBlank { str("ide.no_project") }
        e.presentation.description = e.service?.current()?.path
    }
}

/** The project's Firebase apps (applicationIds from google-services.json); hidden when there are none. */
private class AppAction : ChoiceAction() {
    override fun items(service: FbpubService) =
        service.current()?.firebaseApps.orEmpty().map { (pkg, id) -> id to pkg }

    override fun current(service: FbpubService) = service.current()?.firebaseAppId.orEmpty()
    override fun select(service: FbpubService, value: String) = service.selectApp(value)

    override fun update(e: AnActionEvent) {
        super.update(e)
        e.presentation.isVisible = e.service?.current()?.firebaseApps?.isNotEmpty() == true
        e.presentation.description = str("ide.app.about")
    }
}

/**
 * Multi-select over the App Distribution tester groups. The list comes from Firebase (groups are
 * edited in the console, not in the build file), so it is fetched in the background and only read
 * here — building a popup must not block the EDT.
 */
private class GroupsAction : ComboBoxAction(), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val service = e.service
        val selected = service?.effectiveGroups().orEmpty()
        e.presentation.text = selected.ifBlank { str("ide.groups.none") }
        e.presentation.description = str("ide.groups.about")
        e.presentation.isEnabled = service?.isRunning == false
    }

    override fun createPopupActionGroup(button: JComponent, dataContext: DataContext): DefaultActionGroup {
        val service = CommonDataKeys.PROJECT.getData(dataContext)?.service<FbpubService>()
            ?: return DefaultActionGroup()
        val selected = com.fivesky.fbpublisher.build.Groups.parse(service.effectiveGroups())
        val known = service.availableGroups.map { it.alias to "${it.alias}  (${it.testerCount})" }
        // Groups typed elsewhere (project config, CLI) still need a way to be switched off.
        val extra = selected.filter { a -> known.none { it.first == a } }.map { it to it }

        val group = DefaultActionGroup()
        (known + extra).forEach { (alias, label) ->
            group.add(
                object : ToggleAction(label), DumbAware {
                    override fun getActionUpdateThread() = ActionUpdateThread.BGT
                    override fun isSelected(e: AnActionEvent) = alias in selected
                    override fun setSelected(e: AnActionEvent, state: Boolean) = service.toggleGroup(alias)
                    override fun update(e: AnActionEvent) {
                        super.update(e)
                        // Ticking several groups in one pass beats reopening the popup each time.
                        e.presentation.setKeepPopupOnPerform(KeepPopupOnPerform.IfPreferred)
                    }
                },
            )
        }
        if (known.isEmpty() && extra.isEmpty()) {
            group.add(object : AnAction(str("ide.groups.not_loaded")), DumbAware {
                override fun actionPerformed(e: AnActionEvent) = Unit
                override fun update(e: AnActionEvent) { e.presentation.isEnabled = false }
                override fun getActionUpdateThread() = ActionUpdateThread.BGT
            })
        }
        group.add(Separator())
        group.add(object : AnAction(str("ide.groups.reload"), null, AllIcons.Actions.Refresh), DumbAware {
            override fun actionPerformed(e: AnActionEvent) = service.reloadGroups()
        })
        return group
    }
}
