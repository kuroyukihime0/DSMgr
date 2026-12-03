package com.iky.dsmgr

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.jetbrains.skia.Image

fun main() = application {
    initDsmgrKoin()
    val windowIcon = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream("icon.png")
                ?: object {}.javaClass.classLoader?.getResourceAsStream("icon.png")
            stream?.use { bytes ->
                BitmapPainter(Image.makeFromEncoded(bytes.readBytes()).toComposeImageBitmap())
            }
        }.getOrNull()
    }
    Window(
        onCloseRequest = ::exitApplication,
        title = "DSMgr",
        icon = windowIcon,
        state = rememberWindowState(width = 1160.dp, height = 780.dp),
    ) {
        DsmgrApp()
    }
}
