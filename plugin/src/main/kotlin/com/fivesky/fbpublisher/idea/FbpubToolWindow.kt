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
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import java.io.File
import javax.swing.Icon
import javax.swing.JComponent
import com.fivesky.fbpublisher.model.Project as FbProject
import com.intellij.openapi.project.Project as IdeProject

/** Tool window: a console plus the distribute/run buttons — they act on the selected project, not the open one. */
class FbpubToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: IdeProject, toolWindow: ToolWindow) {
        val service = project.service<FbpubService>()
        Disposer.register(toolWindow.disposable, service.console)

        val actions = DefaultActionGroup(
            RunAction("Distribute", "Build and upload the APK to Firebase App Distribution", AllIcons.Actions.Upload, Runner::buildAndDistribute),
            RunAction("Run on Device", "Build, install and launch the APK via adb", AllIcons.Actions.Execute, Runner::buildAndLaunch),
            StopAction(),
            Separator(),
            ProjectAction(),
            FlavorAction(),
            BuildTypeAction(),
            Separator(),
            AddAction(),
            RescanAction(),
        )
        val toolbar = ActionManager.getInstance().createActionToolbar("FirebasePublisher", actions, true)

        val panel = SimpleToolWindowPanel(true, true)
        panel.setContent(service.console.component)
        toolbar.targetComponent = panel
        panel.toolbar = toolbar.component

        service.log(
            LogLine.Info(
                "Project: " + (service.current()?.name
                    ?: "not configured yet — the first run analyzes this folder"),
            ),
        )
        toolWindow.contentManager.addContent(ContentFactory.getInstance().createContent(panel, null, false))
    }
}

private val AnActionEvent.service: FbpubService? get() = project?.service<FbpubService>()

private class RunAction(
    text: String,
    description: String,
    icon: Icon,
    private val pipeline: suspend (FbProject, (LogLine) -> Unit) -> Boolean,
) : AnAction(text, description, icon), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.service?.isRunning == false
    }

    override fun actionPerformed(e: AnActionEvent) {
        e.service?.run(templateText.orEmpty(), pipeline)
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

private class RescanAction : AnAction("Rescan Flavors", "Re-read product flavors from the build file", AllIcons.Actions.Refresh), DumbAware {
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

private class FlavorAction : ChoiceAction() {
    override fun items(service: FbpubService) =
        listOf("" to "no flavor") + (service.current()?.flavors ?: emptyList()).map { it to it }

    override fun current(service: FbpubService) = service.flavor
    override fun select(service: FbpubService, value: String) { service.flavor = value }
}

private class BuildTypeAction : ChoiceAction() {
    override fun items(service: FbpubService) = listOf("Debug" to "Debug", "Release" to "Release")
    override fun current(service: FbpubService) = service.effectiveBuildType()
    override fun select(service: FbpubService, value: String) { service.buildType = value }
}
