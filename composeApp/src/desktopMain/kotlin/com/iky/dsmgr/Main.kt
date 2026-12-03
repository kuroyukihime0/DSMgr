package com.iky.dsmgr

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    initDsmgrKoin()
    Window(
        onCloseRequest = ::exitApplication,
        title = "DSMgr",
        state = rememberWindowState(width = 1120.dp, height = 760.dp),
    ) {
        DsmgrApp()
    }
}
