package com.iky.dsmgr.core.ui.components

import androidx.compose.runtime.Composable

/**
 * Adjusts status bar & navigation bar icon contrast for full-screen overlays:
 * - [darkBackground] = true -> light (white) icons on dark canvas
 * - [darkBackground] = false -> dark icons on light canvas
 * Restores previous system bar appearance on dispose.
 */
@Composable
expect fun PlatformDarkSystemBarsEffect(darkBackground: Boolean = true)
