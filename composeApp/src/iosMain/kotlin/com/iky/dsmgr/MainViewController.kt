package com.iky.dsmgr

import androidx.compose.ui.window.ComposeUIViewController

fun MainViewController() = ComposeUIViewController {
    initDsmgrKoin()
    DsmgrApp()
}
