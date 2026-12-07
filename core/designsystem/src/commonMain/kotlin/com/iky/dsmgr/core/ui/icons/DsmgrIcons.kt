package com.iky.dsmgr.core.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object DsmgrIcons {
    val Dashboard: ImageVector by lazy {
        icon("Dashboard") {
            moveTo(3f, 13f); horizontalLineToRelative(8f); verticalLineTo(3f); horizontalLineTo(3f); close()
            moveTo(3f, 21f); horizontalLineToRelative(8f); verticalLineToRelative(-6f); horizontalLineTo(3f); close()
            moveTo(13f, 21f); horizontalLineToRelative(8f); verticalLineTo(11f); horizontalLineToRelative(-8f); close()
            moveTo(13f, 3f); verticalLineToRelative(6f); horizontalLineToRelative(8f); verticalLineTo(3f); close()
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            moveTo(10f, 4f); horizontalLineTo(4f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineToRelative(-8f); lineToRelative(-2f, -2f); close()
        }
    }

    val CreateNewFolder: ImageVector by lazy {
        icon("CreateNewFolder") {
            moveTo(20f, 6f); horizontalLineToRelative(-8f); lineToRelative(-2f, -2f); horizontalLineTo(4f)
            curveToRelative(-1.11f, 0f, -1.99f, 0.89f, -1.99f, 2f); lineTo(2f, 18f)
            curveToRelative(0f, 1.11f, 0.89f, 2f, 2f, 2f); horizontalLineToRelative(16f)
            curveToRelative(1.11f, 0f, 2f, -0.89f, 2f, -2f); verticalLineTo(8f)
            curveToRelative(0f, -1.11f, -0.89f, -2f, -2f, -2f); close()
            moveTo(19f, 14f); horizontalLineToRelative(-3f); verticalLineToRelative(3f); horizontalLineToRelative(-2f)
            verticalLineToRelative(-3f); horizontalLineToRelative(-3f); verticalLineToRelative(-2f)
            horizontalLineToRelative(3f); verticalLineTo(9f); horizontalLineToRelative(2f)
            verticalLineToRelative(3f); horizontalLineToRelative(3f); close()
        }
    }

    val Storage: ImageVector by lazy {
        icon("Storage") {
            moveTo(2f, 20f); horizontalLineToRelative(20f); verticalLineToRelative(-4f); horizontalLineTo(2f); close()
            moveTo(4f, 17f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineTo(4f); close()
            moveTo(2f, 4f); verticalLineToRelative(4f); horizontalLineToRelative(20f); verticalLineTo(4f); close()
            moveTo(6f, 7f); horizontalLineTo(4f); verticalLineTo(5f); horizontalLineToRelative(2f); close()
            moveTo(2f, 14f); horizontalLineToRelative(20f); verticalLineToRelative(-4f); horizontalLineTo(2f); close()
            moveTo(4f, 11f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineTo(4f); close()
        }
    }

    val Memory: ImageVector by lazy {
        icon("Memory") {
            moveTo(15f, 9f); horizontalLineTo(9f); verticalLineToRelative(6f); horizontalLineToRelative(6f); close()
            moveTo(13f, 13f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); close()
            moveTo(21f, 11f); verticalLineTo(9f); horizontalLineToRelative(-2f); verticalLineTo(7f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); horizontalLineToRelative(-2f); verticalLineTo(3f)
            horizontalLineToRelative(-2f); verticalLineToRelative(2f); horizontalLineToRelative(-2f); verticalLineTo(3f)
            horizontalLineTo(9f); verticalLineToRelative(2f); horizontalLineTo(7f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(2f); horizontalLineTo(3f)
            verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineTo(3f)
            verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineToRelative(2f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(2f); verticalLineToRelative(2f)
            horizontalLineToRelative(2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); verticalLineToRelative(2f)
            horizontalLineToRelative(2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f)
            verticalLineToRelative(-2f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); close()
            moveTo(17f, 17f); horizontalLineTo(7f); verticalLineTo(7f); horizontalLineToRelative(10f); close()
        }
    }

    val People: ImageVector by lazy {
        icon("People") {
            moveTo(16f, 11f); curveToRelative(1.66f, 0f, 2.99f, -1.34f, 2.99f, -3f)
            reflectiveCurveTo(17.66f, 5f, 16f, 5f); reflectiveCurveToRelative(-3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f); close()
            moveTo(8f, 11f); curveToRelative(1.66f, 0f, 2.99f, -1.34f, 2.99f, -3f)
            reflectiveCurveTo(9.66f, 5f, 8f, 5f); reflectiveCurveTo(5f, 6.34f, 5f, 8f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f); close()
            moveTo(8f, 13f); curveToRelative(-2.33f, 0f, -7f, 1.17f, -7f, 3.5f); verticalLineTo(19f)
            horizontalLineToRelative(14f); verticalLineToRelative(-2.5f)
            curveToRelative(0f, -2.33f, -4.67f, -3.5f, -7f, -3.5f); close()
            moveTo(16f, 13f); curveToRelative(-0.29f, 0f, -0.62f, 0.02f, -0.97f, 0.05f)
            curveToRelative(1.16f, 0.84f, 1.97f, 1.97f, 1.97f, 3.45f); verticalLineTo(19f)
            horizontalLineToRelative(6f); verticalLineToRelative(-2.5f)
            curveToRelative(0f, -2.33f, -4.67f, -3.5f, -7f, -3.5f); close()
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            moveTo(12f, 4.5f); curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
            curveToRelative(1.73f, 4.39f, 6f, 7.5f, 11f, 7.5f); reflectiveCurveToRelative(9.27f, -3.11f, 11f, -7.5f)
            curveToRelative(-1.73f, -4.39f, -6f, -7.5f, -11f, -7.5f); close()
            moveTo(12f, 17f); curveToRelative(-2.76f, 0f, -5f, -2.24f, -5f, -5f)
            reflectiveCurveToRelative(2.24f, -5f, 5f, -5f); reflectiveCurveToRelative(5f, 2.24f, 5f, 5f)
            reflectiveCurveToRelative(-2.24f, 5f, -5f, 5f); close()
            moveTo(12f, 9f); curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f); reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f); close()
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            moveTo(2f, 4.27f); lineTo(3.28f, 3f); lineTo(21f, 20.73f); lineTo(19.73f, 22f)
            lineToRelative(-3.06f, -3.06f); curveTo(15.2f, 19.62f, 13.64f, 20f, 12f, 20f)
            curveTo(7f, 20f, 2.73f, 16.89f, 1f, 12.5f); curveToRelative(0.76f, -1.94f, 2.04f, -3.6f, 3.66f, -4.83f)
            close()
            moveTo(12f, 6.5f); curveToRelative(2.76f, 0f, 5f, 2.24f, 5f, 5f)
            curveToRelative(0f, 0.65f, -0.13f, 1.26f, -0.36f, 1.83f); lineToRelative(2.92f, 2.92f)
            curveTo(21.08f, 15.05f, 22.27f, 13.43f, 23f, 11.5f)
            curveTo(21.27f, 7.11f, 17f, 4f, 12f, 4f); curveToRelative(-1.4f, 0f, -2.74f, 0.25f, -3.98f, 0.7f)
            lineToRelative(2.16f, 2.16f); curveTo(10.74f, 6.63f, 11.35f, 6.5f, 12f, 6.5f); close()
        }
    }

    val File: ImageVector by lazy {
        icon("File") {
            moveTo(6f, 2f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(16f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(8f); lineToRelative(-6f, -6f); close()
            moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); close()
        }
    }

    val Image: ImageVector by lazy {
        icon("Image") {
            moveTo(21f, 19f); verticalLineTo(5f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineTo(5f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); close()
            moveTo(8.5f, 13.5f); lineToRelative(2.5f, 3.01f); lineTo(14.5f, 12f)
            lineToRelative(4.5f, 6f); horizontalLineTo(5f); close()
        }
    }

    val Video: ImageVector by lazy {
        icon("Video") {
            moveTo(18f, 4f); lineToRelative(2f, 4f); horizontalLineToRelative(-3f); lineToRelative(-2f, -4f)
            horizontalLineToRelative(-2f); lineToRelative(2f, 4f); horizontalLineToRelative(-3f); lineToRelative(-2f, -4f)
            horizontalLineTo(8f); lineToRelative(2f, 4f); horizontalLineTo(7f); lineTo(5f, 4f); horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(4f); close()
        }
    }

    val Audio: ImageVector by lazy {
        icon("Audio") {
            moveTo(12f, 3f); verticalLineToRelative(10.55f)
            curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2f, -0.55f)
            curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f); reflectiveCurveToRelative(1.79f, 4f, 4f, 4f)
            reflectiveCurveToRelative(4f, -1.79f, 4f, -4f); verticalLineTo(7f); horizontalLineToRelative(4f)
            verticalLineTo(3f); close()
        }
    }

    val Archive: ImageVector by lazy {
        icon("Archive") {
            moveTo(20f, 6f); horizontalLineToRelative(-8f); lineToRelative(-2f, -2f); horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(8f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(16f, 16f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); close()
            moveTo(16f, 12f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); close()
        }
    }

    val Container: ImageVector by lazy {
        icon("Container") {
            moveTo(21f, 16.5f); curveToRelative(0f, 0.38f, -0.21f, 0.71f, -0.53f, 0.88f)
            lineToRelative(-7.9f, 4.44f); curveToRelative(-0.16f, 0.12f, -0.36f, 0.18f, -0.57f, 0.18f)
            reflectiveCurveToRelative(-0.41f, -0.06f, -0.57f, -0.18f); lineToRelative(-7.9f, -4.44f)
            curveTo(3.21f, 17.21f, 3f, 16.88f, 3f, 16.5f); verticalLineToRelative(-9f)
            curveToRelative(0f, -0.38f, 0.21f, -0.71f, 0.53f, -0.88f); lineToRelative(7.9f, -4.44f)
            curveToRelative(0.16f, -0.12f, 0.36f, -0.18f, 0.57f, -0.18f)
            reflectiveCurveToRelative(0.41f, 0.06f, 0.57f, 0.18f); lineToRelative(7.9f, 4.44f)
            curveToRelative(0.32f, 0.17f, 0.53f, 0.5f, 0.53f, 0.88f); close()
            moveTo(12f, 4.15f); lineTo(6.04f, 7.5f); lineTo(12f, 10.85f); lineToRelative(5.96f, -3.35f); close()
            moveTo(5f, 15.91f); lineToRelative(6f, 3.38f); verticalLineToRelative(-6.71f); lineTo(5f, 9.21f); close()
            moveTo(19f, 15.91f); verticalLineTo(9.21f); lineToRelative(-6f, 3.37f); verticalLineToRelative(6.71f); close()
        }
    }

    val Stop: ImageVector by lazy {
        icon("Stop") {
            moveTo(6f, 6f); horizontalLineToRelative(12f); verticalLineToRelative(12f); horizontalLineTo(6f); close()
        }
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal") {
            moveTo(20f, 4f); horizontalLineTo(4f); curveToRelative(-1.11f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f); curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(16f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(6f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(20f, 18f); horizontalLineTo(4f); verticalLineTo(8f); horizontalLineToRelative(16f); close()
            moveTo(18f, 17f); horizontalLineToRelative(-6f); verticalLineToRelative(-2f); horizontalLineToRelative(6f); close()
            moveTo(7.5f, 17f); lineToRelative(-1.41f, -1.41f); lineTo(8.67f, 13f); lineToRelative(-2.59f, -2.59f)
            lineTo(7.5f, 9f); lineToRelative(4f, 4f); close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            moveTo(19.14f, 12.94f); curveToRelative(0.04f, -0.3f, 0.06f, -0.61f, 0.06f, -0.94f)
            curveToRelative(0f, -0.32f, -0.02f, -0.64f, -0.07f, -0.94f); lineToRelative(2.03f, -1.58f)
            curveToRelative(0.18f, -0.14f, 0.23f, -0.41f, 0.12f, -0.61f); lineToRelative(-1.92f, -3.32f)
            curveToRelative(-0.12f, -0.22f, -0.37f, -0.29f, -0.59f, -0.22f); lineToRelative(-2.39f, 0.96f)
            curveToRelative(-0.5f, -0.38f, -1.03f, -0.7f, -1.62f, -0.94f); lineTo(14.4f, 2.81f)
            curveToRelative(-0.04f, -0.24f, -0.24f, -0.41f, -0.48f, -0.41f); horizontalLineToRelative(-3.84f)
            curveToRelative(-0.24f, 0f, -0.43f, 0.17f, -0.47f, 0.41f); lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f); lineTo(5.24f, 5.33f)
            curveToRelative(-0.22f, -0.08f, -0.47f, 0f, -0.59f, 0.22f); lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f); lineToRelative(2.03f, 1.58f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f); reflectiveCurveToRelative(0.02f, 0.64f, 0.07f, 0.94f)
            lineToRelative(-2.03f, 1.58f); curveToRelative(-0.18f, 0.14f, -0.23f, 0.41f, -0.12f, 0.61f)
            lineToRelative(1.92f, 3.32f); curveToRelative(0.12f, 0.22f, 0.37f, 0.29f, 0.59f, 0.22f)
            lineToRelative(2.39f, -0.96f); curveToRelative(0.5f, 0.38f, 1.03f, 0.7f, 1.62f, 0.94f)
            lineToRelative(0.36f, 2.54f); curveToRelative(0.05f, 0.24f, 0.24f, 0.41f, 0.48f, 0.41f)
            horizontalLineToRelative(3.84f); curveToRelative(0.24f, 0f, 0.44f, -0.17f, 0.47f, -0.41f)
            lineToRelative(0.36f, -2.54f); curveToRelative(0.59f, -0.24f, 1.13f, -0.56f, 1.62f, -0.94f)
            lineToRelative(2.39f, 0.96f); curveToRelative(0.22f, 0.08f, 0.47f, 0f, 0.59f, -0.22f)
            lineToRelative(1.92f, -3.32f); curveToRelative(0.12f, -0.22f, 0.07f, -0.47f, -0.12f, -0.61f)
            lineTo(19.14f, 12.94f); close()
            moveTo(12f, 15.6f); curveToRelative(-1.98f, 0f, -3.6f, -1.62f, -3.6f, -3.6f)
            reflectiveCurveToRelative(1.62f, -3.6f, 3.6f, -3.6f); reflectiveCurveToRelative(3.6f, 1.62f, 3.6f, 3.6f)
            reflectiveCurveTo(13.98f, 15.6f, 12f, 15.6f); close()
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            moveTo(18f, 8f); horizontalLineToRelative(-1f); verticalLineTo(6f)
            curveToRelative(0f, -2.76f, -2.24f, -5f, -5f, -5f); reflectiveCurveTo(7f, 3.24f, 7f, 6f)
            verticalLineToRelative(2f); horizontalLineTo(6f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(10f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(10f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
            moveTo(12f, 17f); curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
            reflectiveCurveToRelative(0.9f, -2f, 2f, -2f); reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2f, 2f); close()
            moveTo(15.1f, 8f); horizontalLineTo(8.9f); verticalLineTo(6f)
            curveToRelative(0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f); reflectiveCurveToRelative(3.1f, 1.39f, 3.1f, 3.1f)
            verticalLineTo(8f); close()
        }
    }

    val Person: ImageVector by lazy {
        icon("Person") {
            moveTo(12f, 12f); curveToRelative(2.21f, 0f, 4f, -1.79f, 4f, -4f)
            reflectiveCurveToRelative(-1.79f, -4f, -4f, -4f); reflectiveCurveToRelative(-4f, 1.79f, -4f, 4f)
            reflectiveCurveToRelative(1.79f, 4f, 4f, 4f); close()
            moveTo(12f, 14f); curveToRelative(-2.67f, 0f, -8f, 1.34f, -8f, 4f); verticalLineToRelative(2f)
            horizontalLineToRelative(16f); verticalLineToRelative(-2f)
            curveToRelative(0f, -2.66f, -5.33f, -4f, -8f, -4f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            moveTo(17.65f, 6.35f); curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            curveToRelative(-4.42f, 0f, -7.99f, 3.58f, -7.99f, 8f); reflectiveCurveToRelative(3.57f, 8f, 7.99f, 8f)
            curveToRelative(3.73f, 0f, 6.84f, -2.55f, 7.73f, -6f); horizontalLineToRelative(-2.08f)
            curveToRelative(-0.82f, 2.33f, -3.04f, 4f, -5.65f, 4f)
            curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f); reflectiveCurveToRelative(2.69f, -6f, 6f, -6f)
            curveToRelative(1.66f, 0f, 3.14f, 0.69f, 4.22f, 1.78f); lineTo(13f, 11f); horizontalLineToRelative(7f)
            verticalLineTo(4f); lineToRelative(-2.35f, 2.35f); close()
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(15.5f, 14f); horizontalLineToRelative(-0.79f); lineToRelative(-0.28f, -0.27f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f); curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            reflectiveCurveTo(3f, 5.91f, 3f, 9.5f); reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
            curveToRelative(1.61f, 0f, 3.09f, -0.59f, 4.23f, -1.57f); lineToRelative(0.27f, 0.28f)
            verticalLineToRelative(0.79f); lineToRelative(5f, 4.99f); lineTo(20.49f, 19f)
            lineToRelative(-4.99f, -5f); close()
            moveTo(9.5f, 14f); curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f); reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
            reflectiveCurveTo(14f, 7.01f, 14f, 9.5f); reflectiveCurveTo(11.99f, 14f, 9.5f, 14f); close()
        }
    }

    val MoreVert: ImageVector by lazy {
        icon("MoreVert") {
            moveTo(12f, 8f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
            reflectiveCurveToRelative(-2f, 0.9f, -2f, 2f); reflectiveCurveToRelative(0.9f, 2f, 2f, 2f); close()
            moveTo(12f, 10f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2f); reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f); close()
            moveTo(12f, 16f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2f); reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f); close()
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            moveTo(20f, 11f); horizontalLineTo(7.83f); lineToRelative(5.59f, -5.59f); lineTo(12f, 4f)
            lineToRelative(-8f, 8f); lineToRelative(8f, 8f); lineToRelative(1.41f, -1.41f); lineTo(7.83f, 13f)
            horizontalLineTo(20f); close()
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            moveTo(8f, 5f); verticalLineToRelative(14f); lineToRelative(11f, -7f); close()
        }
    }

    val Apps: ImageVector by lazy {
        icon("Apps") {
            moveTo(4f, 8f); horizontalLineToRelative(4f); verticalLineTo(4f); horizontalLineTo(4f); close()
            moveTo(10f, 20f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineToRelative(-4f); close()
            moveTo(4f, 20f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineTo(4f); close()
            moveTo(4f, 14f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineTo(4f); close()
            moveTo(10f, 14f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineToRelative(-4f); close()
            moveTo(16f, 4f); verticalLineToRelative(4f); horizontalLineToRelative(4f); verticalLineTo(4f); close()
            moveTo(10f, 8f); horizontalLineToRelative(4f); verticalLineTo(4f); horizontalLineToRelative(-4f); close()
            moveTo(16f, 14f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineToRelative(-4f); close()
            moveTo(16f, 20f); horizontalLineToRelative(4f); verticalLineToRelative(-4f); horizontalLineToRelative(-4f); close()
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            moveTo(5f, 20f); horizontalLineToRelative(14f); verticalLineToRelative(-2f); horizontalLineTo(5f); close()
            moveTo(19f, 9f); horizontalLineToRelative(-4f); verticalLineTo(3f); horizontalLineTo(9f); verticalLineToRelative(6f)
            horizontalLineTo(5f); lineToRelative(7f, 7f); lineToRelative(7f, -7f); close()
        }
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            moveTo(19f, 13f); horizontalLineToRelative(-6f); verticalLineToRelative(6f); horizontalLineToRelative(-2f)
            verticalLineToRelative(-6f); horizontalLineTo(5f); verticalLineToRelative(-2f); horizontalLineToRelative(6f)
            verticalLineTo(5f); horizontalLineToRelative(2f); verticalLineToRelative(6f); horizontalLineToRelative(6f); close()
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            moveTo(6f, 19f); horizontalLineToRelative(4f); verticalLineTo(5f); horizontalLineTo(6f); close()
            moveTo(14f, 5f); verticalLineToRelative(14f); horizontalLineToRelative(4f); verticalLineTo(5f); close()
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            moveTo(6f, 19f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(7f); horizontalLineTo(6f); close()
            moveTo(19f, 4f); horizontalLineToRelative(-3.5f); lineToRelative(-1f, -1f); horizontalLineToRelative(-5f)
            lineToRelative(-1f, 1f); horizontalLineTo(5f); verticalLineToRelative(2f); horizontalLineToRelative(14f); close()
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            moveTo(3f, 17f); verticalLineToRelative(2f); horizontalLineToRelative(6f); verticalLineToRelative(-2f); horizontalLineTo(3f); close()
            moveTo(3f, 5f); verticalLineToRelative(2f); horizontalLineToRelative(10f); verticalLineTo(5f); horizontalLineTo(3f); close()
            moveTo(13f, 21f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(-2f); horizontalLineToRelative(-8f); verticalLineToRelative(-2f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); horizontalLineToRelative(2f); close()
            moveTo(7f, 9f); verticalLineToRelative(2f); horizontalLineTo(3f); verticalLineToRelative(2f); horizontalLineToRelative(4f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineTo(9f); horizontalLineTo(7f); close()
            moveTo(21f, 13f); verticalLineToRelative(-2f); horizontalLineTo(11f); verticalLineToRelative(2f); horizontalLineToRelative(10f); close()
            moveTo(15f, 9f); horizontalLineToRelative(2f); verticalLineTo(7f); horizontalLineToRelative(4f); verticalLineTo(5f); horizontalLineToRelative(-4f); verticalLineTo(3f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); close()
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            moveTo(10f, 6f); lineTo(8.59f, 7.41f); lineTo(13.17f, 12f); lineToRelative(-4.58f, 4.59f)
            lineTo(10f, 18f); lineToRelative(6f, -6f); close()
        }
    }

    val SwapHoriz: ImageVector by lazy {
        icon("SwapHoriz") {
            moveTo(6.99f, 11f); lineTo(3f, 15f); lineToRelative(3.99f, 4f); verticalLineToRelative(-3f)
            horizontalLineTo(14f); verticalLineToRelative(-2f); horizontalLineTo(6.99f); verticalLineToRelative(-3f); close()
            moveTo(21f, 9f); lineToRelative(-3.99f, -4f); verticalLineToRelative(3f); horizontalLineTo(10f)
            verticalLineToRelative(2f); horizontalLineToRelative(7.01f); verticalLineToRelative(3f); lineTo(21f, 9f); close()
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("DarkMode") {
            moveTo(12f, 3f); curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f); reflectiveCurveToRelative(4.03f, 9f, 9f, 9f)
            reflectiveCurveToRelative(9f, -4.03f, 9f, -9f); curveToRelative(0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
            curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f); curveToRelative(-2.98f, 0f, -5.4f, -2.42f, -5.4f, -5.4f)
            curveToRelative(0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f); curveTo(12.92f, 3.04f, 12.46f, 3f, 12f, 3f); close()
        }
    }

    val LightMode: ImageVector by lazy {
        icon("LightMode") {
            moveTo(12f, 7f); curveToRelative(-2.76f, 0f, -5f, 2.24f, -5f, 5f); reflectiveCurveToRelative(2.24f, 5f, 5f, 5f)
            reflectiveCurveToRelative(5f, -2.24f, 5f, -5f); reflectiveCurveToRelative(-2.24f, -5f, -5f, -5f); close()
            moveTo(2f, 13f); horizontalLineToRelative(2f); verticalLineToRelative(-2f); horizontalLineTo(2f); close()
            moveTo(20f, 13f); horizontalLineToRelative(2f); verticalLineToRelative(-2f); horizontalLineToRelative(-2f); close()
            moveTo(11f, 2f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineTo(2f); close()
            moveTo(11f, 20f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineToRelative(-2f); close()
            moveTo(5.99f, 4.58f); lineToRelative(-1.41f, 1.41f); lineToRelative(1.41f, 1.41f); lineToRelative(1.41f, -1.41f); close()
            moveTo(18.01f, 16.59f); lineToRelative(-1.41f, 1.41f); lineToRelative(1.41f, 1.41f); lineToRelative(1.41f, -1.41f); close()
            moveTo(18.01f, 7.4f); lineToRelative(1.41f, -1.41f); lineToRelative(-1.41f, -1.41f); lineToRelative(-1.41f, 1.41f); close()
            moveTo(5.99f, 19.41f); lineToRelative(1.41f, -1.41f); lineToRelative(-1.41f, -1.41f); lineToRelative(-1.41f, 1.41f); close()
        }
    }

    val Contrast: ImageVector by lazy {
        icon("Contrast") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f); reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(12f, 20f); verticalLineTo(4f); curveToRelative(4.41f, 0f, 8f, 3.59f, 8f, 8f)
            reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f); close()
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            moveTo(11f, 21f); horizontalLineToRelative(-1f); lineToRelative(1f, -7f); horizontalLineTo(7.5f)
            curveToRelative(-0.58f, 0f, -0.57f, -0.32f, -0.38f, -0.66f); lineTo(12.97f, 3f); horizontalLineToRelative(1f)
            lineToRelative(-1f, 7f); horizontalLineToRelative(3.51f); curveToRelative(0.49f, 0f, 0.56f, 0.33f, 0.47f, 0.51f)
            lineTo(11f, 21f); close()
        }
    }

    val Security: ImageVector by lazy {
        icon("Security") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineToRelative(6f); curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f); verticalLineTo(5f); lineTo(12f, 1f); close()
            moveTo(12f, 11.99f); horizontalLineToRelative(7f); curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7f, 8.94f)
            verticalLineTo(12f); horizontalLineTo(5f); verticalLineTo(6.3f); lineToRelative(7f, -3.11f); verticalLineToRelative(8.8f); close()
        }
    }

    val Star: ImageVector by lazy {
        icon("Star") {
            moveTo(12f, 17.27f); lineTo(18.18f, 21f); lineToRelative(-1.64f, -7.03f); lineTo(22f, 9.24f)
            lineToRelative(-7.19f, -0.61f); lineTo(12f, 2f); lineTo(9.19f, 8.63f); lineTo(2f, 9.24f)
            lineToRelative(5.46f, 4.73f); lineTo(5.82f, 21f); close()
        }
    }

    val StarOutline: ImageVector by lazy {
        icon("StarOutline") {
            moveTo(22f, 9.24f); lineToRelative(-7.19f, -0.62f); lineTo(12f, 2f); lineTo(9.19f, 8.63f)
            lineTo(2f, 9.24f); lineToRelative(5.46f, 4.73f); lineTo(5.82f, 21f); lineTo(12f, 17.27f)
            lineTo(18.18f, 21f); lineToRelative(-1.63f, -7.03f); lineTo(22f, 9.24f); close()
            moveTo(12f, 15.4f); lineToRelative(-3.76f, 2.27f); lineToRelative(1f, -4.28f)
            lineToRelative(-3.32f, -2.88f); lineToRelative(4.38f, -0.38f); lineTo(12f, 6.1f)
            lineToRelative(1.71f, 4.04f); lineToRelative(4.38f, 0.38f); lineToRelative(-3.32f, 2.88f)
            lineToRelative(1f, 4.28f); lineTo(12f, 15.4f); close()
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(3f, 17.25f); verticalLineTo(21f); horizontalLineToRelative(3.75f); lineTo(17.81f, 9.94f)
            lineToRelative(-3.75f, -3.75f); lineTo(3f, 17.25f); close()
            moveTo(20.71f, 7.04f); curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            lineToRelative(-2.34f, -2.34f); curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            lineToRelative(-1.83f, 1.83f); lineToRelative(3.75f, 3.75f); lineToRelative(1.83f, -1.83f); close()
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f); reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(13f, 17f); horizontalLineToRelative(-2f); verticalLineToRelative(-6f); horizontalLineToRelative(2f); verticalLineToRelative(6f); close()
            moveTo(13f, 9f); horizontalLineToRelative(-2f); verticalLineTo(7f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f); lineTo(5f, 6.41f)
            lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f); lineTo(12f, 13.41f); lineTo(17.59f, 19f)
            lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
        }
    }

    val Copy: ImageVector by lazy {
        icon("Copy") {
            moveTo(16f, 1f); horizontalLineTo(4f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f); horizontalLineToRelative(2f); verticalLineTo(3f); horizontalLineToRelative(12f)
            verticalLineTo(1f); close()
            moveTo(19f, 5f); horizontalLineTo(8f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(11f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(7f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 21f); horizontalLineTo(8f); verticalLineTo(7f); horizontalLineToRelative(11f); verticalLineToRelative(14f); close()
        }
    }

    val Notifications: ImageVector by lazy {
        icon("Notifications") {
            moveTo(12f, 22f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); horizontalLineToRelative(-4f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f); close()
            moveTo(18f, 16f); verticalLineToRelative(-5f); curveToRelative(0f, -3.07f, -1.64f, -5.64f, -4.5f, -6.32f)
            verticalLineTo(4f); curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f); verticalLineToRelative(0.68f)
            curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f); verticalLineToRelative(5f); lineToRelative(-2f, 2f)
            verticalLineToRelative(1f); horizontalLineToRelative(16f); verticalLineToRelative(-1f); lineToRelative(-2f, -2f); close()
        }
    }

    val Sort: ImageVector by lazy {
        icon("Sort") {
            moveTo(3f, 18f); horizontalLineToRelative(6f); verticalLineToRelative(-2f); horizontalLineTo(3f); verticalLineToRelative(2f); close()
            moveTo(3f, 6f); verticalLineToRelative(2f); horizontalLineToRelative(18f); verticalLineTo(6f); horizontalLineTo(3f); close()
            moveTo(3f, 13f); horizontalLineToRelative(12f); verticalLineToRelative(-2f); horizontalLineTo(3f); verticalLineToRelative(2f); close()
        }
    }

    val Upload: ImageVector by lazy {
        icon("Upload") {
            moveTo(9f, 16f); horizontalLineToRelative(6f); verticalLineToRelative(-6f); horizontalLineToRelative(4f)
            lineToRelative(-7f, -7f); lineToRelative(-7f, 7f); horizontalLineToRelative(4f); close()
            moveTo(5f, 18f); horizontalLineToRelative(14f); verticalLineToRelative(2f); horizontalLineTo(5f); close()
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f); reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(10f, 17f); lineToRelative(-5f, -5f); lineToRelative(1.41f, -1.41f); lineTo(10f, 14.17f)
            lineToRelative(7.59f, -7.59f); lineTo(19f, 8f); lineToRelative(-9f, 9f); close()
        }
    }

    private fun icon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero,
            pathBuilder = block,
        )
    }.build()
}
