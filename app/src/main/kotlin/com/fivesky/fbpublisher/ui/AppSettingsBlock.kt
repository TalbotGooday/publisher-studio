package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fivesky.fbpublisher.i18n.LANGUAGES
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Store
import java.io.File
import java.util.Locale

/** Language chosen in Settings, "" for the system one. Also a `remember` key for state that holds translated text. */
internal var appLanguage by mutableStateOf(Store.loadSettings().language)

/** Settings of the app itself, not of a project. */
@Composable
internal fun AppSettingsBlock() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp)) {
    fun name(tag: String) = if (tag !in LANGUAGES) str("app_settings.system")
        else Locale.forLanguageTag(tag).let { l -> l.getDisplayLanguage(l).replaceFirstChar { it.uppercase(l) } }

    DropdownField(str("app_settings.language"), name(appLanguage), enabled = true) { dismiss ->
        (listOf("") + LANGUAGES).forEach { tag ->
            MenuItem(name(tag)) {
                dismiss()
                appLanguage = tag
                Store.saveSettings(Store.loadSettings().copy(language = tag))
            }
        }
    }
    Text(str("app_settings.language_note"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    // The .deb registers itself; an AppImage or an unpacked build does not. Hidden in a Gradle run: nothing stable to launch.
    val launcher = remember { System.getenv("APPIMAGE") ?: System.getProperty("jpackage.app-path") }
    if (System.getProperty("os.name").startsWith("Linux") && launcher != null) {
        var status by remember { mutableStateOf("") }
        CompactButton(str("app_settings.desktop_entry"), Icons.Default.AddToHomeScreen) {
            status = runCatching { installDesktopEntry(launcher) }
                .fold({ str("app_settings.desktop_entry_done", it) }, { str("app_settings.desktop_entry_failed", it.message) })
        }
        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Writes a freedesktop menu entry for [exec] to ~/.local/share/applications and returns its path. */
private fun installDesktopEntry(exec: String): String {
    val share = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
        ?: File(System.getProperty("user.home"), ".local/share")
    val icon = File(share, "icons/publisher-studio.png").apply { parentFile.mkdirs() }
    object {}.javaClass.getResourceAsStream("/icon.png")!!.use { input -> icon.outputStream().use { input.copyTo(it) } }
    val entry = File(share, "applications/publisher-studio.desktop").apply { parentFile.mkdirs() }
    entry.writeText(
        """
        [Desktop Entry]
        Type=Application
        Name=Publisher Studio
        Comment=Build Android projects and distribute them to Firebase App Distribution
        Exec="${exec.replace("\"", "\\\"")}"
        Icon=${icon.absolutePath}
        Terminal=false
        Categories=Development;
        """.trimIndent() + "\n"
    )
    entry.setExecutable(true)
    return entry.path
}
