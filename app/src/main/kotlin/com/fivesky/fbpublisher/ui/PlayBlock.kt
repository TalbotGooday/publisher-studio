package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fivesky.fbpublisher.build.Play
import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.model.Project
import com.fivesky.fbpublisher.model.bundleTask
import com.fivesky.fbpublisher.model.currentApp
import com.fivesky.fbpublisher.model.playPackageName
import com.fivesky.fbpublisher.ui.docking.DockBarAction
import kotlinx.coroutines.launch

/** Google Play publishing. Until a key is chosen it shows the setup guide instead of the form. */
@Composable
internal fun PlayBlock(
    project: Project,
    running: Boolean,
    onChange: (Project) -> Unit,
) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
    Field(
        "Service account key (JSON)", project.playKeyPath, enabled = !running, placeholder = "Choose the key file",
        trailing = {
            DockBarAction(Icons.Default.FolderOpen, "Choose key…", enabled = !running) {
                chooseFile("Choose service account key", project.playKeyPath.substringBeforeLast('/', ""), setOf("json"))
                    ?.let { onChange(project.copy(playKeyPath = it.path)) }
            }
        },
    ) { onChange(project.copy(playKeyPath = it)) }

    if (project.playKeyPath.isBlank()) {
        HorizontalDivider()
        GuideView(Guide.GOOGLE_PLAY)
        return@Column
    }

    val scope = rememberCoroutineScope()
    // Keyed state: a reply for another project or key lands in discarded state.
    var tracks by remember(project.id, project.playKeyPath, project.playPackageName) { mutableStateOf(emptyList<String>()) }
    var status by remember(project.id, project.playKeyPath, project.playPackageName) { mutableStateOf("") }
    var checking by remember(project.id, project.playKeyPath, project.playPackageName) { mutableStateOf(false) }

    Field("Package name in Google Play", project.playPackage, enabled = !running, mono = true, placeholder = project.currentApp.ifBlank { "com.example.app" }) {
        onChange(project.copy(playPackage = it))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
        DropdownField("Track", project.playTrack, !running, Modifier.weight(1f)) { dismiss ->
            (Play.DEFAULT_TRACKS + tracks + project.playTrack).distinct().forEach { t ->
                MenuItem(t) { onChange(project.copy(playTrack = t)); dismiss() }
            }
        }
        TextAction("Check access", Icons.Default.VerifiedUser, enabled = !checking && !running) {
            checking = true
            status = "Checking…"
            scope.launch {
                Play().tracks(project)
                    .onSuccess { tracks = it; status = "Access works. Tracks: ${it.joinToString()}" }
                    .onFailure { status = it.message ?: it.toString() }
                checking = false
            }
        }
    }
    if (status.isNotEmpty()) LinkedText(status)
    Field(
        "What's new (${project.playNotes.trim().length}/${Play.MAX_NOTES}, shown in the store)", project.playNotes,
        singleLine = false, minLines = 3, enabled = !running,
    ) { onChange(project.copy(playNotes = it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(project.playDraft, { onChange(project.copy(playDraft = it)) }, enabled = !running)
        Text("Create as draft", style = MaterialTheme.typography.bodyMedium)
    }
    Text(
        project.bundleTask?.let { "Builds $it" } ?: "The Gradle task must be assemble… or bundle…",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Asked before a production release: it reaches every user. */
@Composable
internal fun ProductionDialog(project: Project, onPublish: (rollout: Boolean) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Release to production?") },
    text = { Text("${project.playPackageName} will be rolled out to all users. With a draft you can review it in Play Console first.") },
    confirmButton = {
        TextButton(onClick = { onDismiss(); onPublish(true) }) { Text("Roll out to everyone", color = MaterialTheme.colorScheme.error) }
        Button(onClick = { onDismiss(); onPublish(false) }) { Text("Create draft") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)
