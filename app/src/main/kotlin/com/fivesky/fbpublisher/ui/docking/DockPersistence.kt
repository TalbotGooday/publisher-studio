package com.fivesky.fbpublisher.ui.docking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import com.fivesky.fbpublisher.model.Store
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Layout of one host lives next to projects.json: ~/.firebase-publisher/dock-<hostId>.json. */
private val dockHostJson = Json { ignoreUnknownKeys = true }

private fun dockFile(hostId: String) = File(Store.dir, "dock-$hostId.json")

internal fun loadDockWorkspace(hostId: String): DockWorkspaceLayout = runCatching {
    dockFile(hostId).takeIf { it.exists() }?.let { dockHostJson.decodeFromString<DockWorkspaceLayout>(it.readText()) }
}.getOrNull()?.takeIf { it.schemaVersion == DOCK_WORKSPACE_SCHEMA_VERSION } ?: DockWorkspaceLayout()

internal fun saveDockWorkspace(hostId: String, layout: DockWorkspaceLayout) {
    // Порожня розкладка = «користувач нічого не чіпав»: не тримаємо пустий запис.
    runCatching {
        val file = dockFile(hostId)
        if (layout == DockWorkspaceLayout()) file.delete()
        else file.apply { parentFile.mkdirs() }.writeText(dockHostJson.encodeToString(layout))
    }
}

/**
 * Власник layout одного host. Проміжні кадри drag/resize змінюють пам'ять без I/O, а [commit]
 * записує тільки фінальний стан жесту.
 */
@Stable
internal class DockHostState(
    internal val hostId: String,
    initial: DockWorkspaceLayout,
    private val defaultLayout: DockWorkspaceLayout = DockWorkspaceLayout(),
) {
    var layout by mutableStateOf(initial)
        private set

    /** Розмір робочої рамки в dp. Не зберігається: у сховищі лежать частки, а не dp. */
    var frame by mutableStateOf(Size.Zero)

    /** Блок, висунутий зараз у бічну панель. Не зберігається: після перезапуску панель закрита. */
    var sheetPanel by mutableStateOf<String?>(null)

    fun update(save: Boolean = true, block: (DockWorkspaceLayout) -> DockWorkspaceLayout) {
        layout = block(layout)
        if (save) commit()
    }

    fun commit() = saveDockWorkspace(hostId, layout)

    fun reset() = update { defaultLayout }

    /** Вимір рамки, від якого рахується край: боки — від ширини, верх і низ — від висоти. */
    fun extentOf(side: DockSide) =
        (if (side.isVerticalStrip) frame.width else frame.height).takeIf { it > 0f }
}

@Composable
internal fun rememberDockHostState(
    hostId: String,
    defaultLayout: DockWorkspaceLayout = DockWorkspaceLayout(),
) = remember(hostId, defaultLayout) {
    val stored = loadDockWorkspace(hostId)
    DockHostState(hostId, stored.takeUnless { it == DockWorkspaceLayout() } ?: defaultLayout, defaultLayout)
}
