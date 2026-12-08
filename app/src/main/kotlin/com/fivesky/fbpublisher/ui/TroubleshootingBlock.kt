package com.fivesky.fbpublisher.ui

import com.fivesky.fbpublisher.i18n.str
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fivesky.fbpublisher.build.Check
import com.fivesky.fbpublisher.build.Doctor
import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.model.Project
import kotlinx.coroutines.launch

/** Quick fixes, an environment check and the list of common problems. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TroubleshootingBlock(
    project: Project,
    running: Boolean,
    activeAction: RunAction?,
    onClean: () -> Unit,
    onRestartAdb: () -> Unit,
    onCancel: () -> Unit,
) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
    val scope = rememberCoroutineScope()
    var checks by remember(project.id, appLanguage) { mutableStateOf(emptyList<Check>()) }
    var checking by remember(project.id, appLanguage) { mutableStateOf(false) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextAction(if (checking) str("common.checking") else str("fix.check"), Icons.Default.FactCheck, enabled = !checking) {
            checking = true
            scope.launch {
                try { checks = Doctor.check(project) } finally { checking = false }
            }
        }
        FixAction(str("fix.clean"), Icons.Default.CleaningServices, activeAction == RunAction.CLEAN, running, onClean, onCancel)
        FixAction(str("fix.restart_adb"), Icons.Default.RestartAlt, activeAction == RunAction.RESTART_ADB, running, onRestartAdb, onCancel)
    }
    checks.forEach { c ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (c.ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = if (c.ok) str("check.ok") else str("check.attention"),
                Modifier.size(16.dp),
                tint = if (c.ok) Color(0xFF6BD98A) else Color(0xFFFFB86B),
            )
            Text(c.name, Modifier.width(120.dp), style = MaterialTheme.typography.bodySmall)
            Text(c.detail, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider()
    GuideView(Guide.TROUBLESHOOTING)
}

/** Starts a fix; while it runs the same button cancels it. */
@Composable
private fun FixAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, running: Boolean, onRun: () -> Unit, onCancel: () -> Unit) =
    TextAction(if (active) str("action.cancel_running", label) else label, icon, enabled = active || !running, onClick = if (active) onCancel else onRun)
