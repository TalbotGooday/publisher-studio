package com.fivesky.fbpublisher

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocalization
import androidx.compose.ui.platform.PlatformLocalization
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.fivesky.fbpublisher.i18n.language
import com.fivesky.fbpublisher.i18n.str
import com.fivesky.fbpublisher.ui.App
import com.fivesky.fbpublisher.ui.appLanguage
import java.awt.GraphicsEnvironment

fun main() {
    language = { appLanguage }
    application {
        // Room for Build and Google Play side by side, but never larger than the screen.
        val screen = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Publisher Studio",
            icon = painterResource("icon.png"),
            state = rememberWindowState(size = DpSize(minOf(1440, screen.width).dp, minOf(900, screen.height).dp)),
        ) {
            // Below this the dock zones have nothing left to give.
            window.minimumSize = java.awt.Dimension(820, 560)
            CompositionLocalProvider(LocalLocalization provides TextMenu) { App() }
        }
    }
}

/** Right-click menu of text fields; Compose has it in English only. */
private object TextMenu : PlatformLocalization {
    override val copy get() = str("text.copy")
    override val cut get() = str("text.cut")
    override val paste get() = str("text.paste")
    override val selectAll get() = str("text.select_all")
}
