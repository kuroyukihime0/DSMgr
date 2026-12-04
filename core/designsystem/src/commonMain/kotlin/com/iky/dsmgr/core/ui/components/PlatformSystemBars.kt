package com.iky.dsmgr.core.ui.components

import androidx.compose.runtime.Composable

/**
 * Forces light (white) status bar & navigation bar icons while a dark full-screen overlay
 * (e.g. photo viewer) is visible, restoring the previous system bar appearance on dispose.
 */
@Composable
expect fun PlatformDarkSystemBarsEffect()
