package com.fivesky.fbpublisher.idea

import com.fivesky.fbpublisher.build.LogLine
import com.fivesky.fbpublisher.build.Runner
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
            RunAction("Distribute", "Build and upload the APK to Firebase App Distribution", AllIcons.Actions.Upload, Runner::buildAndDistribute, remember = true),
            RunAction("Run on Device", "Build, install and launch the APK via adb", AllIcons.Actions.Execute, Runner::buildAndLaunch),
            RunAction("Clean", "Delete build outputs and stop idle Gradle daemons, so the next build starts from scratch", AllIcons.Actions.GC, Runner::clean),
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
        )
        val toolbar = ActionManager.getInstance().createActionToolbar("FirebasePublisher", actions, true)

        val panel = SimpleToolWindowPanel(true, true)
        panel.setContent(PublishPanel(service).component)
        toolbar.targetComponent = panel
        panel.toolbar = toolbar.component

        ApplicationManager.getApplication().executeOnPooledThread {
            service.checkFirebaseCli()
            service.reloadGroups(quiet = true)
        }
        toolWindow.contentManager.addContent(ContentFactory.getInstance().createContent(panel, null, false))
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

private class StopAction : AnAction("Stop", "Cancel the running task", AllIcons.Actions.Suspend), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.isRunning == true
    }

    override fun actionPerformed(e: AnActionEvent) = e.service?.stop() ?: Unit
}

/** Pick a folder and run it through the same analysis the CLI's `fbpub add` uses. */
private class AddAction : AnAction("Add Project", "Pick a project folder and add it", AllIcons.General.Add), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        val ide = e.project ?: return
        val dir = FileChooser.chooseFile(
            FileChooserDescriptorFactory.createSingleFolderDescriptor().withTitle("Select Android Project Folder"),
            ide,
            null,
        ) ?: return
        val service = ide.service<FbpubService>()
        ApplicationManager.getApplication().executeOnPooledThread { service.addProject(File(dir.path)) }
    }
}

private class RemoveAction : AnAction("Remove Project", "Remove the selected project from the list", AllIcons.General.Remove), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        val service = e.service
        e.presentation.isEnabled = service != null && !service.isRunning && service.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val service = e.service ?: return
        val target = service.current() ?: return
        val ok = Messages.showYesNoDialog(
            e.project, "Remove '${target.name}' from Firebase Publisher?", "Remove Project", Messages.getQuestionIcon(),
        ) == Messages.YES
        if (ok) service.removeProject(target.id)
    }
}

private class RenameAction : AnAction("Rename Project", "Set a custom name for the selected project", AllIcons.Actions.Edit), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val service = e.service ?: return
        val target = service.current() ?: return
        val name = Messages.showInputDialog(e.project, "Project name:", "Rename Project", null, target.name, null)
            ?.trim()?.takeIf { it.isNotEmpty() } ?: return
        service.rename(name)
    }
}

private class HooksAction : AnAction("Webhooks…", "Webhooks fired on build, upload and launch events", AllIcons.General.Web), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        val service = e.service
        e.presentation.isEnabled = service != null && !service.isRunning && service.current() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val ide = e.project ?: return
        val service = e.service ?: return
        val target = service.current() ?: return
        val dialog = HooksDialog(ide, target.hooks)
        if (dialog.showAndGet()) service.setHooks(dialog.hooks)
    }
}

private class RescanAction : AnAction("Rescan", "Re-read flavors and Firebase apps (applicationIds) from the project", AllIcons.Actions.Refresh), DumbAware {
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
        e.presentation.text = e.presentation.text.ifBlank { "no project" }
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
        e.presentation.description = "Firebase app (applicationId) to upload to"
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
        e.presentation.text = selected.ifBlank { "no groups" }
        e.presentation.description = "Tester groups the upload targets"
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
            group.add(object : AnAction("No groups loaded"), DumbAware {
                override fun actionPerformed(e: AnActionEvent) = Unit
                override fun update(e: AnActionEvent) { e.presentation.isEnabled = false }
                override fun getActionUpdateThread() = ActionUpdateThread.BGT
            })
        }
        group.add(Separator())
        group.add(object : AnAction("Reload from Firebase", null, AllIcons.Actions.Refresh), DumbAware {
            override fun actionPerformed(e: AnActionEvent) = service.reloadGroups()
        })
        return group
    }
}
