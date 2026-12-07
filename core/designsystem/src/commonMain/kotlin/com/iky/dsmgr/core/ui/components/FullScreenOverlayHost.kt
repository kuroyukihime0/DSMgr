package com.iky.dsmgr.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

@Stable
data class FullScreenOverlayEntry(
    val token: Any,
    val overlay: @Composable () -> Unit,
)

@Stable
class FullScreenOverlayState {
    private val _entries = mutableStateListOf<FullScreenOverlayEntry>()
    val entries: List<FullScreenOverlayEntry> get() = _entries
    val content: (@Composable () -> Unit)? get() = _entries.lastOrNull()?.overlay

    fun set(token: Any, overlay: @Composable () -> Unit) {
        val idx = _entries.indexOfFirst { it.token === token }
        if (idx >= 0) {
            _entries[idx] = FullScreenOverlayEntry(token, overlay)
        } else {
            _entries.add(FullScreenOverlayEntry(token, overlay))
        }
    }

    fun clear(token: Any) {
        _entries.removeAll { it.token === token }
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
    DisposableEffect(host, token) {
        host.set(token) { latestContent() }
        onDispose {
            host.clear(token)
        }
    }
}
