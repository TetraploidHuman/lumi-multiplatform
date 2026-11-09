package org.tetraploid.lumimultiplatform.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 鑷粯鐨?1.5px 绾垮浘鏍囷紝椋庢牸瀵归綈 Segoe MDL2 鐨勫嚑浣曡瑷€銆?
 * 浣跨敤鎻忚竟鑰岄潪瀛椾綋鍥炬爣锛岄伩鍏嶅瓧浣撴巿鏉冧笌骞冲彴缂哄瓧闂銆?
 */
object LumiIcons {
    private const val Viewport = 24f
    private const val Stroke = 1.5f

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = Viewport,
            viewportHeight = Viewport,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = Stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    val Menu: ImageVector = icon("Menu") {
        moveTo(4f, 7f); horizontalLineTo(20f)
        moveTo(4f, 12f); horizontalLineTo(20f)
        moveTo(4f, 17f); horizontalLineTo(20f)
    }

    val Back: ImageVector = icon("Back") {
        moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
    }

    val Forward: ImageVector = icon("Forward") {
        moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
    }

    val Run: ImageVector = icon("Run") {
        moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
    }

    val Stop: ImageVector = icon("Stop") {
        moveTo(7f, 7f); horizontalLineTo(17f)
        verticalLineTo(17f)
        horizontalLineTo(7f)
        close()
    }

    val Play: ImageVector = icon("Play") {
        moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
    }

    val Save: ImageVector = icon("Save") {
        moveTo(5f, 4f); horizontalLineTo(16f); lineTo(20f, 8f)
        verticalLineTo(20f)
        horizontalLineTo(5f)
        close()
        moveTo(8f, 4f); verticalLineTo(9f); horizontalLineTo(15f); verticalLineTo(4f)
        moveTo(8f, 20f); verticalLineTo(13f); horizontalLineTo(16f); verticalLineTo(20f)
    }

    val Build: ImageVector = icon("Build") {
        moveTo(4f, 19f); lineTo(20f, 19f)
        moveTo(6f, 19f); verticalLineTo(9f)
        moveTo(11f, 19f); verticalLineTo(5f)
        moveTo(16f, 19f); verticalLineTo(12f)
        moveTo(19f, 19f); verticalLineTo(8f)
    }

    val More: ImageVector = icon("More") {
        moveTo(6f, 12f); horizontalLineTo(6.01f)
        moveTo(12f, 12f); horizontalLineTo(12.01f)
        moveTo(18f, 12f); horizontalLineTo(18.01f)
    }

    val Folder: ImageVector = icon("Folder") {
        moveTo(3f, 6f); horizontalLineTo(9f); lineTo(11f, 9f)
        horizontalLineTo(21f)
        verticalLineTo(19f)
        horizontalLineTo(3f)
        close()
    }

    val File: ImageVector = icon("File") {
        moveTo(6f, 3f); horizontalLineTo(14f); lineTo(19f, 8f)
        verticalLineTo(21f)
        horizontalLineTo(6f)
        close()
        moveTo(14f, 3f); verticalLineTo(8f); horizontalLineTo(19f)
    }

    val Close: ImageVector = icon("Close") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }

    val Add: ImageVector = icon("Add") {
        moveTo(12f, 5f); verticalLineTo(19f)
        moveTo(5f, 12f); horizontalLineTo(19f)
    }

    val ChevronDown: ImageVector = icon("ChevronDown") {
        moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
    }

    val ChevronRight: ImageVector = icon("ChevronRight") {
        moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
    }

    val Console: ImageVector = icon("Console") {
        moveTo(4f, 5f); horizontalLineTo(20f); verticalLineTo(19f); horizontalLineTo(4f); close()
        moveTo(7f, 10f); lineTo(10f, 13f); lineTo(7f, 16f)
        moveTo(12f, 16f); horizontalLineTo(17f)
    }

    val Warning: ImageVector = icon("Warning") {
        moveTo(12f, 3f); lineTo(21f, 20f); lineTo(3f, 20f); close()
        moveTo(12f, 9f); verticalLineTo(14f)
        moveTo(12f, 17f); horizontalLineTo(12.01f)
    }

    val Error: ImageVector = icon("Error") {
        moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 21f)
        arcTo(9f, 9f, 0f, true, true, 3f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 3f)
        close()
        moveTo(12f, 7f); verticalLineTo(13f)
        moveTo(12f, 16.5f); horizontalLineTo(12.01f)
    }

    val Info: ImageVector = icon("Info") {
        moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 21f)
        arcTo(9f, 9f, 0f, true, true, 3f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 3f)
        close()
        moveTo(12f, 11f); verticalLineTo(17f)
        moveTo(12f, 7.5f); horizontalLineTo(12.01f)
    }

    val Star: ImageVector = icon("Star") {
        moveTo(12f, 4f); lineTo(14.4f, 9.2f); lineTo(20f, 10f)
        lineTo(16f, 14f); lineTo(17f, 20f); lineTo(12f, 17f); lineTo(7f, 20f)
        lineTo(8f, 14f); lineTo(4f, 10f); lineTo(9.6f, 9.2f)
        close()
    }

    val Settings: ImageVector = icon("Settings") {
        moveTo(4f, 7f); horizontalLineTo(20f)
        moveTo(4f, 12f); horizontalLineTo(20f)
        moveTo(4f, 17f); horizontalLineTo(20f)
        // 涓変釜婊戝潡锛氱敤鐭珫绾挎爣璁?
        moveTo(8f, 5f); verticalLineTo(9f)
        moveTo(15f, 10f); verticalLineTo(14f)
        moveTo(10f, 15f); verticalLineTo(19f)
    }

    val Palette: ImageVector = icon("Palette") {
        moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 21f)
        arcTo(9f, 9f, 0f, true, true, 3f, 12f)
        arcTo(9f, 9f, 0f, true, true, 12f, 3f)
        close()
        moveTo(9f, 9f); horizontalLineTo(9.01f)
        moveTo(15f, 9f); horizontalLineTo(15.01f)
        moveTo(9f, 15f); horizontalLineTo(9.01f)
    }

    val Refresh: ImageVector = icon("Refresh") {
        moveTo(19f, 12f); arcTo(7f, 7f, 0f, false, true, 5f, 12f)
        moveTo(5f, 7f); verticalLineTo(12f); horizontalLineTo(10f)
    }

    val Robot: ImageVector = icon("Robot") {
        moveTo(5f, 8f); horizontalLineTo(19f); verticalLineTo(18f); horizontalLineTo(5f); close()
        moveTo(12f, 4f); verticalLineTo(8f)
        moveTo(9f, 12f); horizontalLineTo(9.01f)
        moveTo(15f, 12f); horizontalLineTo(15.01f)
        moveTo(9f, 15f); horizontalLineTo(15f)
    }

    val Document: ImageVector = icon("Document") {
        moveTo(5f, 4f); horizontalLineTo(14f); lineTo(19f, 9f)
        verticalLineTo(20f)
        horizontalLineTo(5f)
        close()
        moveTo(9f, 12f); horizontalLineTo(15f)
        moveTo(9f, 16f); horizontalLineTo(15f)
    }
}
