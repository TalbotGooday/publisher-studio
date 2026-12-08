package com.fivesky.fbpublisher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fivesky.fbpublisher.i18n.LANGUAGES
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.model.Store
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
}
