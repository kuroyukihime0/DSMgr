package com.iky.dsmgr.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.OpsHubScreen
import com.iky.dsmgr.core.ui.components.FullScreenOverlayState
import com.iky.dsmgr.core.ui.components.LocalFullScreenOverlay
import com.iky.dsmgr.core.ui.i18n.LocalStrings
import com.iky.dsmgr.core.ui.i18n.StringsZhHans
import com.iky.dsmgr.core.ui.theme.DsmgrTheme
import com.iky.dsmgr.core.ui.theme.LocalFloatingBarBottomPadding
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.feature.auth.AuthScreen
import com.iky.dsmgr.feature.controlpanel.ControlPanelScreen
import com.iky.dsmgr.feature.dashboard.DashboardScreen
import com.iky.dsmgr.feature.docker.DockerScreen
import com.iky.dsmgr.feature.files.FilesScreen
import com.iky.dsmgr.feature.photos.PhotosScreen
import com.iky.dsmgr.feature.settings.SettingsScreen

@Composable
private fun DsmgrPreviewShell(
    darkTheme: Boolean = false,
    isCompact: Boolean = true,
    content: @Composable () -> Unit,
) {
    val overlayState = remember { FullScreenOverlayState() }
    CompositionLocalProvider(
        LocalStrings provides StringsZhHans,
        LocalIsCompactScreen provides isCompact,
        LocalFloatingBarBottomPadding provides if (isCompact) 96.dp else 16.dp,
        LocalFullScreenOverlay provides overlayState,
    ) {
        DsmgrTheme(darkTheme = darkTheme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    content()
                    overlayState.content?.invoke()
                }
            }
        }
    }
}

@Preview(name = "登录页 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun AuthScreenLightPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        AuthScreen(
            authRepository = remember { PreviewAuthRepository(loggedIn = false) },
            preferencesRepository = remember { PreviewPreferencesRepository() },
        )
    }
}

@Preview(name = "登录页 - 深色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun AuthScreenDarkPreview() {
    DsmgrPreviewShell(darkTheme = true) {
        AuthScreen(
            authRepository = remember { PreviewAuthRepository(loggedIn = false) },
            preferencesRepository = remember { PreviewPreferencesRepository() },
        )
    }
}

@Preview(name = "首页概览 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DashboardScreenLightPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        DashboardScreen(
            onOpenQuickTool = {},
            authRepository = remember { PreviewAuthRepository() },
            dashboardRepository = remember { PreviewDashboardRepository() },
        )
    }
}

@Preview(name = "首页概览 - 深色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DashboardScreenDarkPreview() {
    DsmgrPreviewShell(darkTheme = true) {
        DashboardScreen(
            onOpenQuickTool = {},
            authRepository = remember { PreviewAuthRepository() },
            dashboardRepository = remember { PreviewDashboardRepository() },
        )
    }
}

@Preview(name = "首页概览 - 桌面宽屏", showBackground = true, widthDp = 1100, heightDp = 760)
@Composable
fun DashboardDesktopPreview() {
    DsmgrPreviewShell(darkTheme = false, isCompact = false) {
        DashboardScreen(
            onOpenQuickTool = {},
            authRepository = remember { PreviewAuthRepository() },
            dashboardRepository = remember { PreviewDashboardRepository() },
        )
    }
}

@Preview(name = "文件管理 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun FilesScreenPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        FilesScreen(
            fileStationRepository = remember { PreviewFileStationRepository() },
            transferRepository = remember { PreviewTransferRepository() },
        )
    }
}

@Preview(name = "Synology Photos - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PhotosScreenLightPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        PhotosScreen(
            photosRepository = remember { PreviewPhotosRepository() },
            preferencesRepository = remember { PreviewPreferencesRepository() },
        )
    }
}

@Preview(name = "Synology Photos - 深色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PhotosScreenDarkPreview() {
    DsmgrPreviewShell(darkTheme = true) {
        PhotosScreen(
            photosRepository = remember { PreviewPhotosRepository() },
            preferencesRepository = remember { PreviewPreferencesRepository() },
        )
    }
}

@Preview(name = "Docker 容器管理 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DockerScreenLightPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        DockerScreen(
            containerRepository = remember { PreviewContainerRepository() },
        )
    }
}

@Preview(name = "Docker 容器管理 - 深色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DockerScreenDarkPreview() {
    DsmgrPreviewShell(darkTheme = true) {
        DockerScreen(
            containerRepository = remember { PreviewContainerRepository() },
        )
    }
}

@Preview(name = "控制面板 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ControlPanelScreenPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        ControlPanelScreen(
            repository = remember { PreviewControlPanelRepository() },
        )
    }
}

@Preview(name = "运维中心 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OpsHubScreenPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        OpsHubScreen(
            onOpenTool = {},
            authRepository = remember { PreviewAuthRepository() },
        )
    }
}

@Preview(name = "设置页 - 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SettingsScreenPreview() {
    DsmgrPreviewShell(darkTheme = false) {
        SettingsScreen(
            authRepository = remember { PreviewAuthRepository() },
            dashboardRepository = remember { PreviewDashboardRepository() },
            preferencesRepository = remember { PreviewPreferencesRepository() },
            updateRepository = remember { PreviewUpdateRepository() },
        )
    }
}
