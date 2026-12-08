package com.fivesky.fbpublisher

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.fivesky.fbpublisher.ui.App
import java.awt.GraphicsEnvironment

fun main() = application {
    // Room for Build and Google Play side by side, but never larger than the screen.
    val screen = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Firebase Publisher",
        state = rememberWindowState(size = DpSize(minOf(1440, screen.width).dp, minOf(900, screen.height).dp)),
    ) {
        // Below this the dock zones have nothing left to give.
        window.minimumSize = java.awt.Dimension(820, 560)
        App()
    }
}
