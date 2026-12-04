package com.iky.dsmgr.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

@Stable
class FullScreenOverlayState {
    internal var ownerToken: Any? = null
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    fun set(token: Any, overlay: @Composable () -> Unit) {
        ownerToken = token
        content = overlay
    }

    fun clear(token: Any) {
        if (ownerToken === token) {
            ownerToken = null
            content = null
        }
    }
}

val LocalFullScreenOverlay = staticCompositionLocalOf<FullScreenOverlayState?> { null }

/**
 * Renders [content] directly in the root edge-to-edge Activity/Window overlay box
 * (above top bars and floating docks, extending behind status & navigation bars without Dialog window insets).
 */
@Composable
fun FullScreenOverlay(
    content: @Composable () -> Unit,
) {
    val host = LocalFullScreenOverlay.current
    if (host == null) {
        content()
        return
    }
    val token = remember { Any() }
    val latestContent by rememberUpdatedState(content)
    SideEffect {
        host.set(token) { latestContent() }
    }
    DisposableEffect(host, token) {
        onDispose {
            host.clear(token)
        }
    }
}
