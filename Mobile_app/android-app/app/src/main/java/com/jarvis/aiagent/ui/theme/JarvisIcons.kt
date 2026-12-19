package com.jarvis.aiagent.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object JarvisIcons {

    private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()

    val Home: ImageVector by lazy {
        strokeIcon("JarvisHome") {
            moveTo(3f, 10.5f)
            lineTo(12f, 3f)
            lineTo(21f, 10.5f)
            moveTo(5.5f, 9.5f)
            lineTo(5.5f, 20f)
            lineTo(18.5f, 20f)
            lineTo(18.5f, 9.5f)
            moveTo(9.5f, 20f)
            lineTo(9.5f, 14f)
            lineTo(14.5f, 14f)
            lineTo(14.5f, 20f)
        }
    }

    val Chat: ImageVector by lazy {
        strokeIcon("JarvisChat") {
            moveTo(4f, 5f)
            lineTo(20f, 5f)
            lineTo(20f, 16f)
            lineTo(9.5f, 16f)
            lineTo(4.5f, 20f)
            lineTo(4.5f, 16f)
            lineTo(4f, 16f)
            close()
            moveTo(8f, 9.5f)
            lineTo(16f, 9.5f)
            moveTo(8f, 12.5f)
            lineTo(13f, 12.5f)
        }
    }

    val Voice: ImageVector by lazy {
        strokeIcon("JarvisVoice") {
            // Mic capsule
            moveTo(12f, 3f)
            curveTo(10.3f, 3f, 9f, 4.3f, 9f, 6f)
            lineTo(9f, 11.5f)
            curveTo(9f, 13.2f, 10.3f, 14.5f, 12f, 14.5f)
            curveTo(13.7f, 14.5f, 15f, 13.2f, 15f, 11.5f)
            lineTo(15f, 6f)
            curveTo(15f, 4.3f, 13.7f, 3f, 12f, 3f)
            close()
            // Cradle arc
            moveTo(6f, 11.5f)
            curveTo(6f, 14.8f, 8.7f, 17.5f, 12f, 17.5f)
            curveTo(15.3f, 17.5f, 18f, 14.8f, 18f, 11.5f)
            // Stand
            moveTo(12f, 17.5f)
            lineTo(12f, 21f)
            moveTo(8.5f, 21f)
            lineTo(15.5f, 21f)
        }
    }

    val MicOff: ImageVector by lazy {
        strokeIcon("JarvisMicOff") {
            moveTo(3f, 3f)
            lineTo(21f, 21f)
            moveTo(9f, 9f)
            lineTo(9f, 11.5f)
            curveTo(9f, 13.2f, 10.3f, 14.5f, 12f, 14.5f)
            moveTo(15f, 11f)
            lineTo(15f, 6f)
            curveTo(15f, 4.3f, 13.7f, 3f, 12f, 3f)
            curveTo(10.8f, 3f, 9.7f, 3.7f, 9.3f, 4.8f)
            moveTo(6f, 11.5f)
            curveTo(6f, 14.8f, 8.7f, 17.5f, 12f, 17.5f)
            curveTo(13.5f, 17.5f, 14.8f, 17f, 15.8f, 16.1f)
            moveTo(12f, 17.5f)
            lineTo(12f, 21f)
            moveTo(8.5f, 21f)
            lineTo(15.5f, 21f)
        }
    }

    val Agents: ImageVector by lazy {
        strokeIcon("JarvisAgents") {
            // CPU / Autonomous core grid
            moveTo(7f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 17f)
            lineTo(7f, 17f)
            close()
            moveTo(10f, 10f)
            lineTo(14f, 10f)
            lineTo(14f, 14f)
            lineTo(10f, 14f)
            close()
            moveTo(9.5f, 3.5f); lineTo(9.5f, 7f)
            moveTo(14.5f, 3.5f); lineTo(14.5f, 7f)
            moveTo(9.5f, 17f); lineTo(9.5f, 20.5f)
            moveTo(14.5f, 17f); lineTo(14.5f, 20.5f)
            moveTo(3.5f, 9.5f); lineTo(7f, 9.5f)
            moveTo(3.5f, 14.5f); lineTo(7f, 14.5f)
            moveTo(17f, 9.5f); lineTo(20.5f, 9.5f)
            moveTo(17f, 14.5f); lineTo(20.5f, 14.5f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("JarvisSettings") {
            moveTo(12f, 9f)
            curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f)
            curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f)
            curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
            curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f)
            close()
            moveTo(12f, 3f); lineTo(12f, 5.5f)
            moveTo(12f, 18.5f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5.5f, 12f)
            moveTo(18.5f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7.4f, 7.4f)
            moveTo(16.6f, 16.6f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(16.6f, 7.4f)
            moveTo(7.4f, 16.6f); lineTo(5.6f, 18.4f)
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("JarvisSend") {
            moveTo(21f, 3f)
            lineTo(10f, 14f)
            moveTo(21f, 3f)
            lineTo(14f, 21f)
            lineTo(10f, 14f)
            lineTo(3f, 10f)
            close()
        }
    }

    val Stop: ImageVector by lazy {
        strokeIcon("JarvisStop") {
            moveTo(6.5f, 6.5f)
            lineTo(17.5f, 6.5f)
            lineTo(17.5f, 17.5f)
            lineTo(6.5f, 17.5f)
            close()
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("JarvisCopy") {
            moveTo(9f, 9f)
            lineTo(19f, 9f)
            lineTo(19f, 20f)
            lineTo(9f, 20f)
            close()
            moveTo(5f, 15f)
            lineTo(5f, 4f)
            lineTo(15f, 4f)
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("JarvisRefresh") {
            moveTo(20f, 12f)
            curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f)
            curveTo(8.5f, 20f, 5.5f, 17.7f, 4.4f, 14.5f)
            moveTo(4f, 12f)
            curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f)
            curveTo(15f, 4f, 17.6f, 5.7f, 19f, 8.2f)
            moveTo(19f, 4.5f); lineTo(19f, 8.2f); lineTo(15.2f, 8.2f)
        }
    }

    val Attach: ImageVector by lazy {
        strokeIcon("JarvisAttach") {
            moveTo(19.5f, 11.5f)
            lineTo(11.5f, 19.5f)
            curveTo(9.3f, 21.7f, 5.7f, 21.7f, 3.5f, 19.5f)
            curveTo(1.3f, 17.3f, 1.3f, 13.7f, 3.5f, 11.5f)
            lineTo(12f, 3f)
            curveTo(13.5f, 1.5f, 16f, 1.5f, 17.5f, 3f)
            curveTo(19f, 4.5f, 19f, 7f, 17.5f, 8.5f)
            lineTo(9f, 17f)
            curveTo(8.2f, 17.8f, 6.8f, 17.8f, 6f, 17f)
            curveTo(5.2f, 16.2f, 5.2f, 14.8f, 6f, 14f)
            lineTo(14f, 6f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("JarvisPlus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("JarvisTrash") {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            moveTo(9f, 6.5f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 6.5f)
            moveTo(6.5f, 6.5f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 6.5f)
            moveTo(10.5f, 11f); lineTo(10.5f, 16f)
            moveTo(13.5f, 11f); lineTo(13.5f, 16f)
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("JarvisEdit") {
            moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19f, 8.5f); lineTo(15.5f, 5f); lineTo(5f, 15.5f); close()
            moveTo(13.5f, 7f); lineTo(17f, 10.5f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("JarvisCheck") {
            moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("JarvisClose") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("JarvisBack") {
            moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("JarvisChevronRight") {
            moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("JarvisShield") {
            moveTo(12f, 3f)
            lineTo(19.5f, 6f)
            lineTo(19.5f, 12f)
            curveTo(19.5f, 16.5f, 16.2f, 19.6f, 12f, 21f)
            curveTo(7.8f, 19.6f, 4.5f, 16.5f, 4.5f, 12f)
            lineTo(4.5f, 6f)
            close()
            moveTo(9f, 12f); lineTo(11.2f, 14.2f); lineTo(15.2f, 10f)
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("JarvisLayers") {
            moveTo(12f, 3f); lineTo(21f, 8f); lineTo(12f, 13f); lineTo(3f, 8f); close()
            moveTo(3f, 12.5f); lineTo(12f, 17.5f); lineTo(21f, 12.5f)
            moveTo(3f, 16.5f); lineTo(12f, 21.5f); lineTo(21f, 16.5f)
        }
    }

    val MapPin: ImageVector by lazy {
        strokeIcon("JarvisMapPin") {
            moveTo(12f, 21f)
            curveTo(12f, 21f, 18.5f, 15.2f, 18.5f, 10f)
            curveTo(18.5f, 6.4f, 15.6f, 3.5f, 12f, 3.5f)
            curveTo(8.4f, 3.5f, 5.5f, 6.4f, 5.5f, 10f)
            curveTo(5.5f, 15.2f, 12f, 21f, 12f, 21f)
            close()
            moveTo(12f, 7.8f)
            curveTo(13.2f, 7.8f, 14.2f, 8.8f, 14.2f, 10f)
            curveTo(14.2f, 11.2f, 13.2f, 12.2f, 12f, 12.2f)
            curveTo(10.8f, 12.2f, 9.8f, 11.2f, 9.8f, 10f)
            curveTo(9.8f, 8.8f, 10.8f, 7.8f, 12f, 7.8f)
            close()
        }
    }

    val Mail: ImageVector by lazy {
        strokeIcon("JarvisMail") {
            moveTo(3.5f, 5.5f); lineTo(20.5f, 5.5f); lineTo(20.5f, 18.5f); lineTo(3.5f, 18.5f); close()
            moveTo(3.5f, 6.5f); lineTo(12f, 13f); lineTo(20.5f, 6.5f)
        }
    }

    val Grid: ImageVector by lazy {
        strokeIcon("JarvisGrid") {
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
            moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
        }
    }

    val Scan: ImageVector by lazy {
        strokeIcon("JarvisScan") {
            moveTo(4f, 8f); lineTo(4f, 4.5f); lineTo(8f, 4.5f)
            moveTo(16f, 4.5f); lineTo(20f, 4.5f); lineTo(20f, 8f)
            moveTo(4f, 16f); lineTo(4f, 19.5f); lineTo(8f, 19.5f)
            moveTo(16f, 19.5f); lineTo(20f, 19.5f); lineTo(20f, 16f)
            moveTo(6f, 12f); lineTo(18f, 12f)
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("JarvisBolt") {
            moveTo(13f, 2.5f)
            lineTo(5f, 13.5f)
            lineTo(11.5f, 13.5f)
            lineTo(10.5f, 21.5f)
            lineTo(19f, 10.5f)
            lineTo(12.5f, 10.5f)
            close()
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("JarvisInfo") {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            close()
            moveTo(12f, 11f); lineTo(12f, 16.5f)
            moveTo(12f, 7.6f); lineTo(12f, 8f)
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("JarvisWarning") {
            moveTo(12f, 3.5f)
            lineTo(21f, 19.5f)
            lineTo(3f, 19.5f)
            close()
            moveTo(12f, 9.5f); lineTo(12f, 14f)
            moveTo(12f, 16.6f); lineTo(12f, 17f)
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("JarvisGlobe") {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            close()
            moveTo(3.5f, 12f); lineTo(20.5f, 12f)
            moveTo(12f, 3f)
            curveTo(15f, 6.5f, 15f, 17.5f, 12f, 21f)
            moveTo(12f, 3f)
            curveTo(9f, 6.5f, 9f, 17.5f, 12f, 21f)
        }
    }

    val Terminal: ImageVector by lazy {
        strokeIcon("JarvisTerminal") {
            moveTo(3.5f, 5f); lineTo(20.5f, 5f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
            moveTo(7.5f, 9.5f); lineTo(11f, 12f); lineTo(7.5f, 14.5f)
            moveTo(12.5f, 14.5f); lineTo(16.5f, 14.5f)
        }
    }

    val Database: ImageVector by lazy {
        strokeIcon("JarvisDatabase") {
            moveTo(5f, 6.5f)
            curveTo(5f, 4.8f, 8.1f, 3.5f, 12f, 3.5f)
            curveTo(15.9f, 3.5f, 19f, 4.8f, 19f, 6.5f)
            curveTo(19f, 8.2f, 15.9f, 9.5f, 12f, 9.5f)
            curveTo(8.1f, 9.5f, 5f, 8.2f, 5f, 6.5f)
            close()
            moveTo(5f, 6.5f); lineTo(5f, 17.5f)
            curveTo(5f, 19.2f, 8.1f, 20.5f, 12f, 20.5f)
            curveTo(15.9f, 20.5f, 19f, 19.2f, 19f, 17.5f)
            lineTo(19f, 6.5f)
            moveTo(5f, 12f)
            curveTo(5f, 13.7f, 8.1f, 15f, 12f, 15f)
            curveTo(15.9f, 15f, 19f, 13.7f, 19f, 12f)
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("JarvisEye") {
            moveTo(2.5f, 12f)
            curveTo(5f, 7f, 8.3f, 5f, 12f, 5f)
            curveTo(15.7f, 5f, 19f, 7f, 21.5f, 12f)
            curveTo(19f, 17f, 15.7f, 19f, 12f, 19f)
            curveTo(8.3f, 19f, 5f, 17f, 2.5f, 12f)
            close()
            moveTo(12f, 9.2f)
            curveTo(13.5f, 9.2f, 14.8f, 10.5f, 14.8f, 12f)
            curveTo(14.8f, 13.5f, 13.5f, 14.8f, 12f, 14.8f)
            curveTo(10.5f, 14.8f, 9.2f, 13.5f, 9.2f, 12f)
            curveTo(9.2f, 10.5f, 10.5f, 9.2f, 12f, 9.2f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("JarvisLock") {
            moveTo(5.5f, 10.5f); lineTo(18.5f, 10.5f); lineTo(18.5f, 20f); lineTo(5.5f, 20f); close()
            moveTo(8f, 10.5f)
            lineTo(8f, 7.5f)
            curveTo(8f, 5.3f, 9.8f, 3.5f, 12f, 3.5f)
            curveTo(14.2f, 3.5f, 16f, 5.3f, 16f, 7.5f)
            lineTo(16f, 10.5f)
            moveTo(12f, 14f); lineTo(12f, 16.5f)
        }
    }

    val Sparkle: ImageVector by lazy {
        strokeIcon("JarvisSparkle") {
            moveTo(12f, 3f)
            lineTo(14.2f, 9.8f)
            lineTo(21f, 12f)
            lineTo(14.2f, 14.2f)
            lineTo(12f, 21f)
            lineTo(9.8f, 14.2f)
            lineTo(3f, 12f)
            lineTo(9.8f, 9.8f)
            close()
        }
    }

    val VolumeOn: ImageVector by lazy {
        strokeIcon("JarvisVolumeOn") {
            moveTo(4f, 9.5f); lineTo(8f, 9.5f); lineTo(13f, 5f); lineTo(13f, 19f); lineTo(8f, 14.5f); lineTo(4f, 14.5f); close()
            moveTo(16.2f, 8.8f); curveTo(17.7f, 10.4f, 17.7f, 13.6f, 16.2f, 15.2f)
            moveTo(18.8f, 6.5f); curveTo(21.4f, 9.4f, 21.4f, 14.6f, 18.8f, 17.5f)
        }
    }

    val VolumeOff: ImageVector by lazy {
        strokeIcon("JarvisVolumeOff") {
            moveTo(4f, 9.5f); lineTo(8f, 9.5f); lineTo(13f, 5f); lineTo(13f, 19f); lineTo(8f, 14.5f); lineTo(4f, 14.5f); close()
            moveTo(16f, 9.5f); lineTo(20.5f, 14.5f)
            moveTo(20.5f, 9.5f); lineTo(16f, 14.5f)
        }
    }
}
