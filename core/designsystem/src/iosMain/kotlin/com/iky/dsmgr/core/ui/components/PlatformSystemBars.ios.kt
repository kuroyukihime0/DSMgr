package com.iky.dsmgr.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

@Composable
actual fun PlatformDarkSystemBarsEffect(darkBackground: Boolean) {
    DisposableEffect(darkBackground) {
        val targetStyle = if (darkBackground) {
            UIUserInterfaceStyle.UIUserInterfaceStyleDark
        } else {
            UIUserInterfaceStyle.UIUserInterfaceStyleLight
        }
        val windows = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
        val previousStyles = windows.map { it to it.overrideUserInterfaceStyle }
        windows.forEach { window ->
            window.overrideUserInterfaceStyle = targetStyle
        }
        onDispose {
            previousStyles.forEach { (window, prevStyle) ->
                window.overrideUserInterfaceStyle = prevStyle
            }
        }
    }
}
