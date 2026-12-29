package dev.jimmnext.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Чистый набор минималистичных векторных иконок (Telegram × ICQ New), 0 внешних зависимостей.
 * Работает побитово одинаково на Android, Desktop и iOS и чётко масштабируется под любой DPI.
 */
object JimmIcons {
    private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.stroke(
        width: Float = 1.9f,
        cap: StrokeCap = StrokeCap.Round,
        join: StrokeJoin = StrokeJoin.Round,
        pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = cap,
            strokeLineJoin = join,
            pathBuilder = pathData,
        )
    }

    private fun ImageVector.Builder.fill(
        pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            fill = SolidColor(Color.Black),
            stroke = null,
            pathBuilder = pathData,
        )
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            stroke { moveTo(19f, 12f); lineTo(5f, 12f) }
            stroke { moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            stroke { moveTo(6f, 6f); lineTo(18f, 18f) }
            stroke { moveTo(18f, 6f); lineTo(6f, 18f) }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            stroke { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            stroke {
                moveTo(11f, 4f)
                arcTo(7f, 7f, 0f, isMoreThanHalf = true, isPositiveArc = false, 11f, 18f)
                arcTo(7f, 7f, 0f, isMoreThanHalf = true, isPositiveArc = false, 11f, 4f)
                close()
            }
            stroke { moveTo(16.2f, 16.2f); lineTo(20f, 20f) }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            stroke(1.85f) {
                moveTo(15.1f, 12f)
                arcTo(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 8.9f, 12f)
                arcTo(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 15.1f, 12f)
                close()
            }
            // Математически идеально симметричная 8-зубая шестерёнка
            stroke(1.75f) {
                val cx = 12f
                val cy = 12f
                val innerR = 6.9f
                val outerR = 9.5f
                val teeth = 8
                for (k in 0 until teeth) {
                    val base = k * (360f / teeth)
                    val angles = floatArrayOf(base - 15.5f, base - 8.5f, base + 8.5f, base + 15.5f)
                    val radii = floatArrayOf(innerR, outerR, outerR, innerR)
                    for (j in 0 until 4) {
                        val rad = angles[j] * PI / 180.0
                        val x = cx + (radii[j] * cos(rad)).toFloat()
                        val y = cy + (radii[j] * sin(rad)).toFloat()
                        if (k == 0 && j == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                close()
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            stroke { moveTo(12f, 5f); lineTo(12f, 19f) }
            stroke { moveTo(5f, 12f); lineTo(19f, 12f) }
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            stroke(2.1f) { moveTo(12f, 19f); lineTo(12f, 5f) }
            stroke(2.1f) { moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f) }
        }
    }

    val Smile: ImageVector by lazy {
        strokeIcon("Smile") {
            stroke {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, false, 12f, 21f)
                arcTo(9f, 9f, 0f, true, false, 12f, 3f)
                close()
            }
            fill {
                moveTo(9f, 9.2f)
                arcTo(1.1f, 1.1f, 0f, true, false, 9f, 11.4f)
                arcTo(1.1f, 1.1f, 0f, true, false, 9f, 9.2f)
                close()
                moveTo(15f, 9.2f)
                arcTo(1.1f, 1.1f, 0f, true, false, 15f, 11.4f)
                arcTo(1.1f, 1.1f, 0f, true, false, 15f, 9.2f)
                close()
            }
            stroke(1.7f) {
                moveTo(8.5f, 14.3f)
                quadTo(12f, 17.6f, 15.5f, 14.3f)
            }
        }
    }

    val User: ImageVector by lazy {
        strokeIcon("User") {
            stroke {
                moveTo(12f, 4.5f)
                arcTo(3.5f, 3.5f, 0f, true, false, 12f, 11.5f)
                arcTo(3.5f, 3.5f, 0f, true, false, 12f, 4.5f)
                close()
            }
            stroke {
                moveTo(5f, 19.5f)
                curveTo(5f, 15.8f, 8.1f, 14f, 12f, 14f)
                curveTo(15.9f, 14f, 19f, 15.8f, 19f, 19.5f)
            }
        }
    }

    val Key: ImageVector by lazy {
        strokeIcon("Key") {
            stroke {
                moveTo(8.5f, 10f)
                arcTo(4f, 4f, 0f, true, false, 8.5f, 18f)
                arcTo(4f, 4f, 0f, true, false, 8.5f, 10f)
                close()
            }
            stroke { moveTo(11.6f, 11.4f); lineTo(20f, 4f) }
            stroke { moveTo(16.5f, 7.2f); lineTo(19.2f, 9.8f) }
        }
    }

    val Palette: ImageVector by lazy {
        strokeIcon("Palette") {
            stroke {
                moveTo(12f, 3f)
                curveTo(7f, 3f, 3f, 7f, 3f, 12f)
                curveTo(3f, 17f, 7f, 21f, 12f, 21f)
                curveTo(13.8f, 21f, 14.8f, 19.8f, 14.8f, 18.4f)
                curveTo(14.8f, 17.5f, 14.4f, 16.9f, 14.4f, 16.2f)
                curveTo(14.4f, 15.1f, 15.3f, 14.4f, 16.5f, 14.4f)
                lineTo(18.2f, 14.4f)
                curveTo(19.9f, 14.4f, 21f, 13.1f, 21f, 11.4f)
                curveTo(21f, 6.7f, 17f, 3f, 12f, 3f)
                close()
            }
            fill {
                moveTo(8f, 9.2f); arcTo(1.2f, 1.2f, 0f, true, false, 8f, 11.6f); arcTo(1.2f, 1.2f, 0f, true, false, 8f, 9.2f); close()
                moveTo(11.5f, 6.8f); arcTo(1.2f, 1.2f, 0f, true, false, 11.5f, 9.2f); arcTo(1.2f, 1.2f, 0f, true, false, 11.5f, 6.8f); close()
                moveTo(15.6f, 8.2f); arcTo(1.2f, 1.2f, 0f, true, false, 15.6f, 10.6f); arcTo(1.2f, 1.2f, 0f, true, false, 15.6f, 8.2f); close()
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            stroke {
                moveTo(6f, 16f)
                lineTo(6f, 10.5f)
                curveTo(6f, 7.2f, 8.7f, 4.5f, 12f, 4.5f)
                curveTo(15.3f, 4.5f, 18f, 7.2f, 18f, 10.5f)
                lineTo(18f, 16f)
                lineTo(20f, 18f)
                lineTo(4f, 18f)
                close()
            }
            stroke { moveTo(10f, 20.5f); curveTo(10.8f, 21.5f, 13.2f, 21.5f, 14f, 20.5f) }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            stroke {
                moveTo(12f, 3f)
                lineTo(19f, 6f)
                lineTo(19f, 11.5f)
                curveTo(19f, 16f, 15.8f, 19.6f, 12f, 21f)
                curveTo(8.2f, 19.6f, 5f, 16f, 5f, 11.5f)
                lineTo(5f, 6f)
                close()
            }
        }
    }

    val Folder: ImageVector by lazy {
        strokeIcon("Folder") {
            stroke {
                moveTo(3f, 7f)
                curveTo(3f, 5.9f, 3.9f, 5f, 5f, 5f)
                lineTo(9.2f, 5f)
                lineTo(11f, 7f)
                lineTo(19f, 7f)
                curveTo(20.1f, 7f, 21f, 7.9f, 21f, 9f)
                lineTo(21f, 17f)
                curveTo(21f, 18.1f, 20.1f, 19f, 19f, 19f)
                lineTo(5f, 19f)
                curveTo(3.9f, 19f, 3f, 18.1f, 3f, 17f)
                close()
            }
        }
    }

    val Terminal: ImageVector by lazy {
        strokeIcon("Terminal") {
            stroke { moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close() }
            stroke { moveTo(7.5f, 10f); lineTo(10.5f, 12.2f); lineTo(7.5f, 14.4f) }
            stroke { moveTo(12.5f, 14.4f); lineTo(16.5f, 14.4f) }
        }
    }

    val Camera: ImageVector by lazy {
        strokeIcon("Camera") {
            stroke {
                moveTo(4f, 8f); lineTo(7.5f, 8f); lineTo(9f, 5.5f); lineTo(15f, 5.5f); lineTo(16.5f, 8f); lineTo(20f, 8f)
                lineTo(20f, 18.5f); lineTo(4f, 18.5f); close()
            }
            stroke {
                moveTo(12f, 10.2f)
                arcTo(3.1f, 3.1f, 0f, true, false, 12f, 16.4f)
                arcTo(3.1f, 3.1f, 0f, true, false, 12f, 10.2f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            stroke { moveTo(4f, 7f); lineTo(20f, 7f) }
            stroke { moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f) }
            stroke { moveTo(6.5f, 7f); lineTo(7.5f, 19.5f); lineTo(16.5f, 19.5f); lineTo(17.5f, 7f) }
            stroke { moveTo(10.5f, 11f); lineTo(10.5f, 16f) }
            stroke { moveTo(13.5f, 11f); lineTo(13.5f, 16f) }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            fill {
                moveTo(7.5f, 5.5f); lineTo(19f, 12f); lineTo(7.5f, 18.5f); close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            stroke(2.1f) { moveTo(5f, 12.5f); lineTo(9.8f, 17f); lineTo(19f, 7.5f) }
        }
    }

    val Flower: ImageVector by lazy {
        strokeIcon("Flower") {
            fill {
                moveTo(12f, 3.5f); curveTo(13.6f, 3.5f, 14.4f, 5.6f, 13.7f, 7.8f); curveTo(13.2f, 9.2f, 12.6f, 9.6f, 12f, 9.6f); curveTo(11.4f, 9.6f, 10.8f, 9.2f, 10.3f, 7.8f); curveTo(9.6f, 5.6f, 10.4f, 3.5f, 12f, 3.5f); close()
                moveTo(12f, 20.5f); curveTo(10.4f, 20.5f, 9.6f, 18.4f, 10.3f, 16.2f); curveTo(10.8f, 14.8f, 11.4f, 14.4f, 12f, 14.4f); curveTo(12.6f, 14.4f, 13.2f, 14.8f, 13.7f, 16.2f); curveTo(14.4f, 18.4f, 13.6f, 20.5f, 12f, 20.5f); close()
                moveTo(3.5f, 12f); curveTo(3.5f, 10.4f, 5.6f, 9.6f, 7.8f, 10.3f); curveTo(9.2f, 10.8f, 9.6f, 11.4f, 9.6f, 12f); curveTo(9.6f, 12.6f, 9.2f, 13.2f, 7.8f, 13.7f); curveTo(5.6f, 14.4f, 3.5f, 13.6f, 3.5f, 12f); close()
                moveTo(20.5f, 12f); curveTo(20.5f, 13.6f, 18.4f, 14.4f, 16.2f, 13.7f); curveTo(14.8f, 13.2f, 14.4f, 12.6f, 14.4f, 12f); curveTo(14.4f, 11.4f, 14.8f, 10.8f, 16.2f, 10.3f); curveTo(18.4f, 9.6f, 20.5f, 10.4f, 20.5f, 12f); close()
                moveTo(6f, 6f); curveTo(7.1f, 4.9f, 9.1f, 5.7f, 10.2f, 7.8f); curveTo(10.8f, 9.1f, 10.7f, 9.7f, 10.2f, 10.2f); curveTo(9.7f, 10.7f, 9.1f, 10.8f, 7.8f, 10.2f); curveTo(5.7f, 9.1f, 4.9f, 7.1f, 6f, 6f); close()
                moveTo(18f, 18f); curveTo(16.9f, 19.1f, 14.9f, 18.3f, 13.8f, 16.2f); curveTo(13.2f, 14.9f, 13.3f, 14.3f, 13.8f, 13.8f); curveTo(14.3f, 13.3f, 14.9f, 13.2f, 16.2f, 13.8f); curveTo(18.3f, 14.9f, 19.1f, 16.9f, 18f, 18f); close()
                moveTo(18f, 6f); curveTo(19.1f, 7.1f, 18.3f, 9.1f, 16.2f, 10.2f); curveTo(14.9f, 10.8f, 14.3f, 10.7f, 13.8f, 10.2f); curveTo(13.3f, 9.7f, 13.2f, 9.1f, 13.8f, 7.8f); curveTo(14.9f, 5.7f, 16.9f, 4.9f, 18f, 6f); close()
                moveTo(6f, 18f); curveTo(4.9f, 16.9f, 5.7f, 14.9f, 7.8f, 13.8f); curveTo(9.1f, 13.2f, 9.7f, 13.3f, 10.2f, 13.8f); curveTo(10.7f, 14.3f, 10.8f, 14.9f, 10.2f, 16.2f); curveTo(9.1f, 18.3f, 7.1f, 19.1f, 6f, 18f); close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            stroke { moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close() }
            stroke { moveTo(8.5f, 11f); lineTo(8.5f, 8f); curveTo(8.5f, 5.8f, 10f, 4.2f, 12f, 4.2f); curveTo(14f, 4.2f, 15.5f, 5.8f, 15.5f, 8f); lineTo(15.5f, 11f) }
        }
    }

    val CloudOff: ImageVector by lazy {
        strokeIcon("CloudOff") {
            stroke {
                moveTo(7f, 18f)
                lineTo(17.5f, 18f)
                curveTo(19.4f, 18f, 21f, 16.5f, 21f, 14.6f)
                curveTo(21f, 12.9f, 19.8f, 11.5f, 18.2f, 11.2f)
                curveTo(17.7f, 8.2f, 15.2f, 6f, 12f, 6f)
                curveTo(10.5f, 6f, 9.2f, 6.5f, 8.2f, 7.4f)
            }
            stroke {
                moveTo(5.6f, 10.2f)
                curveTo(4.1f, 10.8f, 3f, 12.2f, 3f, 14f)
                curveTo(3f, 16.2f, 4.8f, 18f, 7f, 18f)
            }
            stroke { moveTo(4f, 4f); lineTo(20f, 20f) }
        }
    }

    val Pin: ImageVector by lazy {
        strokeIcon("Pin") {
            stroke { moveTo(12f, 14.5f); lineTo(12f, 21f) }
            stroke { moveTo(8.5f, 4.5f); lineTo(15.5f, 4.5f); lineTo(14.5f, 10f); lineTo(17f, 12.8f); lineTo(7f, 12.8f); lineTo(9.5f, 10f); close() }
        }
    }

    val Mute: ImageVector by lazy {
        strokeIcon("Mute") {
            stroke { moveTo(5f, 9.5f); lineTo(9f, 9.5f); lineTo(13.5f, 5.5f); lineTo(13.5f, 18.5f); lineTo(9f, 14.5f); lineTo(5f, 14.5f); close() }
            stroke { moveTo(16.5f, 9.5f); lineTo(20.5f, 14.5f) }
            stroke { moveTo(20.5f, 9.5f); lineTo(16.5f, 14.5f) }
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            stroke {
                moveTo(2.5f, 12f)
                curveTo(5f, 7.5f, 8.3f, 5.5f, 12f, 5.5f)
                curveTo(15.7f, 5.5f, 19f, 7.5f, 21.5f, 12f)
                curveTo(19f, 16.5f, 15.7f, 18.5f, 12f, 18.5f)
                curveTo(8.3f, 18.5f, 5f, 16.5f, 2.5f, 12f)
                close()
            }
            stroke {
                moveTo(12f, 9.5f)
                arcTo(2.5f, 2.5f, 0f, true, false, 12f, 14.5f)
                arcTo(2.5f, 2.5f, 0f, true, false, 12f, 9.5f)
                close()
            }
        }
    }

    val Ban: ImageVector by lazy {
        strokeIcon("Ban") {
            stroke {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, false, 12f, 20.5f)
                arcTo(8.5f, 8.5f, 0f, true, false, 12f, 3.5f)
                close()
            }
            stroke { moveTo(6.2f, 6.2f); lineTo(17.8f, 17.8f) }
        }
    }

    val Bookmark: ImageVector by lazy {
        strokeIcon("Bookmark") {
            stroke {
                moveTo(6.5f, 4f)
                lineTo(17.5f, 4f)
                lineTo(17.5f, 20f)
                lineTo(12f, 16f)
                lineTo(6.5f, 20f)
                close()
            }
        }
    }

    val Users: ImageVector by lazy {
        strokeIcon("Users") {
            stroke {
                moveTo(9f, 5.5f)
                arcTo(3f, 3f, 0f, true, false, 9f, 11.5f)
                arcTo(3f, 3f, 0f, true, false, 9f, 5.5f)
                close()
            }
            stroke {
                moveTo(3.5f, 19f)
                curveTo(3.5f, 15.8f, 6f, 14f, 9f, 14f)
                curveTo(12f, 14f, 14.5f, 15.8f, 14.5f, 19f)
            }
            stroke {
                moveTo(16f, 6.2f)
                arcTo(2.4f, 2.4f, 0f, true, true, 16f, 11f)
            }
            stroke {
                moveTo(16.8f, 14.4f)
                curveTo(19f, 14.8f, 20.5f, 16.4f, 20.5f, 19f)
            }
        }
    }

    val Megaphone: ImageVector by lazy {
        strokeIcon("Megaphone") {
            stroke {
                moveTo(4f, 10f)
                lineTo(8f, 10f)
                lineTo(17f, 5.5f)
                lineTo(17f, 18.5f)
                lineTo(8f, 14f)
                lineTo(4f, 14f)
                close()
            }
            stroke { moveTo(8f, 14f); lineTo(9.5f, 19.5f) }
            stroke { moveTo(19.5f, 9.5f); curveTo(20.6f, 11f, 20.6f, 13f, 19.5f, 14.5f) }
        }
    }

    val Reply: ImageVector by lazy {
        strokeIcon("Reply") {
            stroke { moveTo(9f, 8f); lineTo(4f, 12.5f); lineTo(9f, 17f) }
            stroke {
                moveTo(4.5f, 12.5f)
                lineTo(14.5f, 12.5f)
                curveTo(17.8f, 12.5f, 20f, 14.6f, 20f, 18f)
            }
        }
    }

    val Archive: ImageVector by lazy {
        strokeIcon("Archive") {
            stroke { moveTo(3.5f, 5f); lineTo(20.5f, 5f); lineTo(20.5f, 9f); lineTo(3.5f, 9f); close() }
            stroke { moveTo(5f, 9f); lineTo(5f, 19f); lineTo(19f, 19f); lineTo(19f, 9f) }
            stroke { moveTo(10f, 13f); lineTo(14f, 13f) }
        }
    }

    val Sort: ImageVector by lazy {
        strokeIcon("Sort") {
            stroke { moveTo(4f, 7f); lineTo(16f, 7f) }
            stroke { moveTo(4f, 12f); lineTo(12f, 12f) }
            stroke { moveTo(4f, 17f); lineTo(8f, 17f) }
            stroke { moveTo(18f, 10f); lineTo(18f, 19f) }
            stroke { moveTo(15.5f, 16.5f); lineTo(18f, 19f); lineTo(20.5f, 16.5f) }
        }
    }

    val MusicNote: ImageVector by lazy {
        strokeIcon("MusicNote") {
            stroke { moveTo(9f, 18f); lineTo(9f, 6f); lineTo(19f, 4.5f); lineTo(19f, 16.5f) }
            stroke {
                moveTo(9f, 18f)
                arcTo(2.3f, 2f, 0f, true, false, 4.4f, 18f)
                arcTo(2.3f, 2f, 0f, true, false, 9f, 18f)
                close()
            }
            stroke {
                moveTo(19f, 16.5f)
                arcTo(2.3f, 2f, 0f, true, false, 14.4f, 16.5f)
                arcTo(2.3f, 2f, 0f, true, false, 19f, 16.5f)
                close()
            }
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info") {
            stroke {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, false, 12f, 20.5f)
                arcTo(8.5f, 8.5f, 0f, true, false, 12f, 3.5f)
                close()
            }
            stroke { moveTo(12f, 11f); lineTo(12f, 16.2f) }
            fill {
                moveTo(12f, 7.2f)
                arcTo(1.1f, 1.1f, 0f, true, false, 12f, 9.4f)
                arcTo(1.1f, 1.1f, 0f, true, false, 12f, 7.2f)
                close()
            }
        }
    }

    val Paperclip: ImageVector by lazy {
        strokeIcon("Paperclip") {
            stroke {
                moveTo(20.5f, 11.2f)
                lineTo(11.3f, 20.4f)
                curveTo(9f, 22.7f, 5.2f, 22.7f, 2.9f, 20.4f)
                curveTo(0.6f, 18.1f, 0.6f, 14.3f, 2.9f, 12f)
                lineTo(12.6f, 2.3f)
                curveTo(14.1f, 0.8f, 16.6f, 0.8f, 18.1f, 2.3f)
                curveTo(19.6f, 3.8f, 19.6f, 6.3f, 18.1f, 7.8f)
                lineTo(8.5f, 17.4f)
                curveTo(7.7f, 18.2f, 6.4f, 18.2f, 5.6f, 17.4f)
                curveTo(4.8f, 16.6f, 4.8f, 15.3f, 5.6f, 14.5f)
                lineTo(14f, 6.1f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("Mic") {
            stroke {
                moveTo(12f, 3f)
                curveTo(13.7f, 3f, 15f, 4.3f, 15f, 6f)
                lineTo(15f, 11f)
                curveTo(15f, 12.7f, 13.7f, 14f, 12f, 14f)
                curveTo(10.3f, 14f, 9f, 12.7f, 9f, 11f)
                lineTo(9f, 6f)
                curveTo(9f, 4.3f, 10.3f, 3f, 12f, 3f)
                close()
            }
            stroke {
                moveTo(5.5f, 11f)
                curveTo(5.5f, 14.6f, 8.4f, 17.5f, 12f, 17.5f)
                curveTo(15.6f, 17.5f, 18.5f, 14.6f, 18.5f, 11f)
            }
            stroke { moveTo(12f, 17.5f); lineTo(12f, 21f) }
            stroke { moveTo(8.5f, 21f); lineTo(15.5f, 21f) }
        }
    }

    val VideoCamera: ImageVector by lazy {
        strokeIcon("VideoCamera") {
            stroke {
                moveTo(3f, 7f)
                curveTo(3f, 5.9f, 3.9f, 5f, 5f, 5f)
                lineTo(13f, 5f)
                curveTo(14.1f, 5f, 15f, 5.9f, 15f, 7f)
                lineTo(15f, 17f)
                curveTo(15f, 18.1f, 14.1f, 19f, 13f, 19f)
                lineTo(5f, 19f)
                curveTo(3.9f, 19f, 3f, 18.1f, 3f, 17f)
                close()
            }
            stroke { moveTo(15f, 10f); lineTo(21f, 6.5f); lineTo(21f, 17.5f); lineTo(15f, 14f) }
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("Pause") {
            fill {
                moveTo(6.5f, 5f); lineTo(10.5f, 5f); lineTo(10.5f, 19f); lineTo(6.5f, 19f); close()
                moveTo(13.5f, 5f); lineTo(17.5f, 5f); lineTo(17.5f, 19f); lineTo(13.5f, 19f); close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        strokeIcon("Stop") {
            fill {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(6.5f, 17.5f); close()
            }
        }
    }

    val Forward: ImageVector by lazy {
        strokeIcon("Forward") {
            stroke { moveTo(15f, 8f); lineTo(20f, 12.5f); lineTo(15f, 17f) }
            stroke {
                moveTo(19.5f, 12.5f)
                lineTo(9.5f, 12.5f)
                curveTo(6.2f, 12.5f, 4f, 14.6f, 4f, 18f)
            }
        }
    }
}
