package com.fivesky.fbpublisher.ui

import com.fivesky.fbpublisher.i18n.str
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.fivesky.fbpublisher.model.playPackageName
import com.fivesky.fbpublisher.ui.docking.DockBarAction
import kotlinx.coroutines.launch

/** Google Play publishing. Until a key is chosen it shows the setup guide instead of the form. */
@Composable
internal fun PlayBlock(
    project: Project,
    running: Boolean,
    otherKeys: Map<String, List<String>>,
    onChange: (Project) -> Unit,
) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
    Field(
        str("play.key"), project.playKeyPath, enabled = !running, placeholder = str("play.key_hint"),
        trailing = {
            DockBarAction(Icons.Default.FolderOpen, str("play.key_button"), enabled = !running) {
                chooseFile(str("play.key_dialog"), project.playKeyPath.substringBeforeLast('/', ""), setOf("json"))
                    ?.let { onChange(project.copy(playKeyPath = it.path)) }
            }
        },
    ) { onChange(project.copy(playKeyPath = it)) }
    if (otherKeys.isNotEmpty()) {
        DropdownField(str("play.key_reuse"), str("play.key_reuse_hint"), !running, Modifier.fillMaxWidth()) { dismiss ->
            otherKeys.forEach { (path, names) ->
                MenuItem("${names.joinToString()} — ${path.substringAfterLast('/')}") { onChange(project.copy(playKeyPath = path)); dismiss() }
            }
        }
    }

    if (project.playKeyPath.isBlank()) {
        HorizontalDivider()
        GuideView(Guide.GOOGLE_PLAY)
        return@Column
    }

    val scope = rememberCoroutineScope()
    // Keyed state: a reply for another project or key lands in discarded state.
    var tracks by remember(project.id, project.playKeyPath, project.playPackageName, appLanguage) { mutableStateOf(emptyList<String>()) }
    var status by remember(project.id, project.playKeyPath, project.playPackageName, appLanguage) { mutableStateOf("") }
    var checking by remember(project.id, project.playKeyPath, project.playPackageName, appLanguage) { mutableStateOf(false) }

    Field(str("play.package"), project.playPackage, enabled = !running, mono = true, placeholder = project.copy(playPackage = "").playPackageName.ifBlank { "com.example.app" }) {
        onChange(project.copy(playPackage = it))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
        DropdownField(str("play.track"), project.playTrack, !running, Modifier.weight(1f)) { dismiss ->
            (Play.DEFAULT_TRACKS + tracks + project.playTrack).distinct().forEach { t ->
                MenuItem(t) { onChange(project.copy(playTrack = t)); dismiss() }
            }
        }
        TextAction(str("play.check"), Icons.Default.VerifiedUser, enabled = !checking && !running) {
            checking = true
            status = str("common.checking")
            scope.launch {
                Play().tracks(project)
                    .onSuccess { tracks = it; status = str("play.access_ok", it.joinToString()) }
                    .onFailure { status = it.message ?: it.toString() }
                checking = false
            }
        }
    }
    if (status.isNotEmpty()) LinkedText(status)
    Field(
        str("play.notes", project.playNotes.trim().length, Play.MAX_NOTES), project.playNotes,
        singleLine = false, minLines = 3, enabled = !running,
    ) { onChange(project.copy(playNotes = it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(project.playDraft, { onChange(project.copy(playDraft = it)) }, enabled = !running)
        Text(str("play.draft"), style = MaterialTheme.typography.bodyMedium)
    }
    Text(
        project.bundleTask?.let { str("play.builds", it) } ?: str("play.bad_task"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Asked before a production release: it reaches every user. */
@Composable
internal fun ProductionDialog(project: Project, onPublish: (rollout: Boolean) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(str("play.production_title")) },
    text = { Text(str("play.production_text", project.playPackageName)) },
    confirmButton = {
        TextButton(onClick = { onDismiss(); onPublish(true) }) { Text(str("play.roll_out"), color = MaterialTheme.colorScheme.error) }
        Button(onClick = { onDismiss(); onPublish(false) }) { Text(str("play.create_draft")) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(str("common.cancel")) } },
)
