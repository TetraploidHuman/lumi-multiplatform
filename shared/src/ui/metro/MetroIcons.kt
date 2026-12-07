package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.Dp
import org.tetraploid.lumimultiplatform.ui.icons.IconBuilder
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon
import org.tetraploid.lumimultiplatform.ui.icons.fill as solid
import org.tetraploid.lumimultiplatform.ui.icons.stroke

/**
 * Metroversal 界面里出现的全部线形图标，按参考图手绘。
 * 统一 24x24 视口，图形尽量铺满视口；调用方按实测墨迹尺寸给出 size。
 */
object MetroIcons {

    private fun icon(name: String, build: ImageVector.Builder.() -> Unit): ImageVector =
        IconBuilder.paths(name, build)

    /** 把一串坐标连成折线；画完就断开，后续指令另起一笔。 */
    private fun PathBuilder.poly(vararg pts: Float) {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
            lineTo(pts[i], pts[i + 1])
            i += 2
        }
    }

    /**
     * 文档外形：一笔画完轮廓，再单独补折角。
     *
     * 轮廓必须一笔画完再 `close()`。此前分成四条独立的 `poly`，
     * `close()` 只闭合了最后那条退化的子路径，整条左边根本没画出来，
     * 于是所有「文件」类图标看上去都缺一条边。
     */
    private fun PathBuilder.docOutline() {
        moveTo(5f, 2.4f)
        lineTo(14.2f, 2.4f)
        lineTo(19f, 7.2f)
        lineTo(19f, 21.6f)
        lineTo(5f, 21.6f)
        close()
        poly(14.2f, 2.4f, 14.2f, 7.2f, 19f, 7.2f)
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, true, true, cx - r, cy)
        arcTo(r, r, 0f, true, true, cx + r, cy)
        close()
    }

    private fun PathBuilder.rect(x0: Float, y0: Float, x1: Float, y1: Float) {
        moveTo(x0, y0)
        lineTo(x1, y0)
        lineTo(x1, y1)
        lineTo(x0, y1)
        close()
    }

    private fun PathBuilder.dot(cx: Float, cy: Float, r: Float = 1.5f) = circle(cx, cy, r)

    /** 汉堡菜单：3 条线，墨迹约 12x9。 */
    val Menu: ImageVector = icon("Menu") {
        stroke(1.6f) {
            poly(4f, 7.6f, 20f, 7.6f)
            poly(4f, 12f, 20f, 12f)
            poly(4f, 16.4f, 20f, 16.4f)
        }
    }

    val Back: ImageVector = icon("Back") {
        stroke(1.9f) {
            poly(19f, 12f, 5f, 12f)
            poly(12f, 5f, 5f, 12f, 12f, 19f)
        }
    }

    val Forward: ImageVector = icon("Forward") {
        stroke(1.9f) {
            poly(5f, 12f, 19f, 12f)
            poly(12f, 5f, 19f, 12f, 12f, 19f)
        }
    }

    val ChevronDown: ImageVector = icon("ChevronDown") {
        stroke(1.9f) { poly(5f, 7f, 12f, 16f, 19f, 7f) }
    }

    val ChevronUp: ImageVector = icon("ChevronUp") {
        stroke(1.9f) { poly(5f, 16f, 12f, 7f, 19f, 16f) }
    }

    /**
     * 面包屑分隔符。
     *
     * 调用点只给它 6dp，24 视口里 1.9 的描边缩到 0.5dp 就几乎看不见，
     * 因此这里把描边加粗，让它在这个极小尺寸下仍是一条清楚的细线。
     */
    val ChevronRight: ImageVector = icon("ChevronRight") {
        stroke(2.6f) { poly(9f, 4.5f, 16f, 12f, 9f, 19.5f) }
    }

    val ArrowUp: ImageVector = icon("ArrowUp") {
        stroke(1.9f) {
            poly(12f, 21.6f, 12f, 2.4f)
            poly(3.4f, 11f, 12f, 2.4f, 20.6f, 11f)
        }
    }

    val Lightning: ImageVector = icon("Lightning") {
        stroke(1.4f) {
            moveTo(14.6f, 2.4f)
            lineTo(4.4f, 14.4f)
            lineTo(11.4f, 14.4f)
            lineTo(9.4f, 21.6f)
            lineTo(19.6f, 9.6f)
            lineTo(12.6f, 9.6f)
            close()
        }
    }

    val Cloud: ImageVector = icon("Cloud") {
        stroke(1.4f) {
            moveTo(7.6f, 19.4f)
            lineTo(17.6f, 19.4f)
            curveToRelative(2.4f, 0f, 4.2f, -1.9f, 4.2f, -4.2f)
            curveToRelative(0f, -2.3f, -1.8f, -4.2f, -4.1f, -4.3f)
            curveToRelative(-0.5f, -2.9f, -3f, -5f, -5.9f, -5f)
            curveToRelative(-3.3f, 0f, -5.9f, 2.6f, -5.9f, 5.9f)
            curveToRelative(-2f, 0.7f, -3.3f, 2.5f, -3.3f, 4.4f)
            curveToRelative(0f, 2f, 1.7f, 3.2f, 4.6f, 3.2f)
            close()
        }
    }

    val Monitor: ImageVector = icon("Monitor") {
        stroke(1.5f) {
            rect(1.6f, 3.4f, 22.4f, 16.6f)
            poly(7.4f, 22f, 16.6f, 22f)
            poly(12f, 16.6f, 12f, 22f)
        }
    }

    val DriveStack: ImageVector = icon("DriveStack") {
        stroke(1.5f) {
            rect(2.4f, 2.2f, 13.6f, 9.4f)
            rect(2.4f, 12.6f, 21.6f, 21.4f)
            poly(5.6f, 17f, 10.4f, 17f)
        }
    }

    val DriveFlat: ImageVector = icon("DriveFlat") {
        stroke(1.5f) {
            rect(1.6f, 6.6f, 22.4f, 17.4f)
            poly(4.4f, 12f, 9.2f, 12f)
        }
    }

    val DriveDisc: ImageVector = icon("DriveDisc") {
        stroke(1.4f) {
            circle(11.6f, 5.8f, 4.2f)
            rect(1.6f, 12.4f, 22.4f, 20.6f)
            poly(4.4f, 16.5f, 9.2f, 16.5f)
        }
    }

    val Network: ImageVector = icon("Network") {
        stroke(1.4f) {
            circle(9.6f, 8.8f, 7.4f)
            poly(1.6f, 22.4f, 1.6f, 15.6f)
            poly(1.6f, 22.4f, 22.4f, 22.4f)
            poly(22.4f, 22.4f, 22.4f, 15.6f)
            poly(18.4f, 10.4f, 22.4f, 22.4f)
            poly(9.6f, 1.4f, 9.6f, 8.8f)
        }
    }

    /** 面包屑最左侧的“电脑/此电脑”图标。 */
    val Computer: ImageVector = icon("Computer") {
        stroke(1.5f) {
            rect(1.4f, 3.2f, 19.4f, 15.4f)
            poly(6.2f, 20.8f, 14.6f, 20.8f)
            poly(10.4f, 15.4f, 10.4f, 20.8f)
        }
    }

    /**
     * 齿轮：侧栏的「设置」。
     *
     * 用一条闭合的齿形轮廓，而不是「圆 + 四根短线」——后者在 16dp 下
     * 看着就是准星。六颗齿的尖角用圆角连起来，小尺寸下仍读得出齿轮。
     */
    val Settings: ImageVector = icon("Settings") {
        stroke(1.6f) {
            moveTo(18.182f, 10.344f)
            lineTo(21.903f, 10.608f)
            lineTo(21.903f, 13.392f)
            lineTo(18.182f, 13.656f)
            lineTo(16.525f, 16.525f)
            lineTo(18.157f, 19.880f)
            lineTo(15.746f, 21.272f)
            lineTo(13.656f, 18.182f)
            lineTo(10.344f, 18.182f)
            lineTo(8.254f, 21.272f)
            lineTo(5.843f, 19.880f)
            lineTo(7.475f, 16.525f)
            lineTo(5.818f, 13.656f)
            lineTo(2.097f, 13.392f)
            lineTo(2.097f, 10.608f)
            lineTo(5.818f, 10.344f)
            lineTo(7.475f, 7.475f)
            lineTo(5.843f, 4.120f)
            lineTo(8.254f, 2.728f)
            lineTo(10.344f, 5.818f)
            lineTo(13.656f, 5.818f)
            lineTo(15.746f, 2.728f)
            lineTo(18.157f, 4.120f)
            lineTo(16.525f, 7.475f)
            close()
            circle(12f, 12f, 3f)
        }
    }

    val Refresh: ImageVector = icon("Refresh") {
        stroke(1.6f) { moveTo(21f, 12.8f); arcTo(8.2f, 8.2f, 0f, true, true, 16.8f, 5f) }
        stroke(1.6f) { poly(12f, 1.2f, 17.2f, 5.2f, 12.4f, 9.4f) }
    }

    val Plus: ImageVector = icon("Plus") {
        stroke(1.9f) {
            poly(12f, 2f, 12f, 22f)
            poly(2f, 12f, 22f, 12f)
        }
    }

    val Sort: ImageVector = icon("Sort") {
        stroke(1.6f) {
            poly(1.4f, 3.6f, 5.2f, 8.2f, 9f, 3.6f)
            poly(1.4f, 10.2f, 5.2f, 14.8f, 9f, 10.2f)
            poly(12f, 5.4f, 22.6f, 5.4f)
            poly(12f, 12f, 22.6f, 12f)
            poly(12f, 18.6f, 22.6f, 18.6f)
        }
    }

    val Search: ImageVector = icon("Search") {
        stroke(1.6f) {
            circle(10f, 10f, 8.2f)
            poly(16.2f, 16.2f, 22.6f, 22.6f)
        }
    }

    val More: ImageVector = icon("More") {
        solid { dot(2.2f, 12f) }
        solid { dot(12f, 12f) }
        solid { dot(21.8f, 12f) }
    }

    val Minimize: ImageVector = icon("Minimize") {
        stroke(1.5f) { poly(5f, 12f, 19f, 12f) }
    }

    val Maximize: ImageVector = icon("Maximize") {
        stroke(1.5f) { rect(4.6f, 4.6f, 19.4f, 19.4f) }
    }

    /** 还原：与「最大化」同一墨迹范围的两个错位方框。 */
    val Restore: ImageVector = icon("Restore") {
        stroke(1.5f) {
            rect(3.4f, 8f, 15.4f, 20f)
            poly(7.4f, 8f, 7.4f, 4f, 20.6f, 4f, 20.6f, 17.2f, 15.4f, 17.2f)
        }
    }

    val Close: ImageVector = icon("Close") {
        stroke(1.5f) {
            poly(5f, 5f, 19f, 19f)
            poly(19f, 5f, 5f, 19f)
        }
    }

    val ListView: ImageVector = icon("ListView") {
        solid { dot(1.8f, 4.2f, 1.6f) }
        solid { dot(1.8f, 12f, 1.6f) }
        solid { dot(1.8f, 19.8f, 1.6f) }
        stroke(1.8f) {
            poly(7f, 4.2f, 22.6f, 4.2f)
            poly(7f, 12f, 22.6f, 12f)
            poly(7f, 19.8f, 22.6f, 19.8f)
        }
    }

    /** 文件夹：带页签的轮廓，页签压在框线上而不是悬空的一条短横。 */
    val Folder: ImageVector = icon("Folder") {
        stroke(1.5f) {
            moveTo(2.4f, 6.4f)
            lineTo(9.2f, 6.4f)
            lineTo(11.4f, 9f)
            lineTo(21.6f, 9f)
            lineTo(21.6f, 19.4f)
            lineTo(2.4f, 19.4f)
            close()
        }
    }

    /** 纯文本文档。 */
    val FileText: ImageVector = icon("FileText") {
        stroke(1.5f) {
            docOutline()
            poly(8f, 11.6f, 16f, 11.6f)
            poly(8f, 15.2f, 16f, 15.2f)
            poly(8f, 18.6f, 13f, 18.6f)
        }
    }

    /** 源码文件：带尖括号的文档。 */
    val FileCode: ImageVector = icon("FileCode") {
        stroke(1.5f) {
            docOutline()
            poly(10.4f, 12f, 8f, 15.2f, 10.4f, 18.4f)
            poly(13.6f, 12f, 16f, 15.2f, 13.6f, 18.4f)
        }
    }

    /** 压缩包 / zip。 */
    val FileArchive: ImageVector = icon("FileArchive") {
        stroke(1.5f) {
            docOutline()
            poly(9.4f, 7.6f, 11.4f, 7.6f)
            poly(9.4f, 11.2f, 11.4f, 11.2f)
            poly(9.4f, 14.8f, 11.4f, 14.8f)
            poly(8.8f, 18.4f, 12f, 18.4f)
        }
        solid {
            poly(9.4f, 4f, 11.4f, 4f)
            poly(11.4f, 4f, 11.4f, 6f)
            poly(11.4f, 6f, 9.4f, 6f)
            close()
        }
    }

    /** 音频轨道。 */
    val FileAudio: ImageVector = icon("FileAudio") {
        stroke(1.5f) {
            docOutline()
            poly(14.6f, 12f, 14.6f, 17.4f)
            circle(12.6f, 17.6f, 2.1f)
        }
    }

    /** 视频片段。 */
    val FileVideo: ImageVector = icon("FileVideo") {
        stroke(1.5f) {
            docOutline()
            poly(9.4f, 11.6f, 15.4f, 15.4f, 9.4f, 19.2f)
            close()
        }
    }

    /** 可执行文件 / 二进制。 */
    val FileBinary: ImageVector = icon("FileBinary") {
        stroke(1.5f) { docOutline() }
        solid {
            poly(8f, 12.4f, 10.2f, 12.4f)
            poly(10.2f, 12.4f, 10.2f, 18.2f)
            poly(10.2f, 18.2f, 8f, 18.2f)
            close()
            poly(13.2f, 12.4f, 15.4f, 12.4f)
            poly(15.4f, 12.4f, 15.4f, 18.2f)
            poly(15.4f, 18.2f, 13.2f, 18.2f)
            close()
        }
    }

    /** 配置文件：文档里一个齿轮。 */
    val FileConfig: ImageVector = icon("FileConfig") {
        stroke(1.5f) {
            docOutline()
            circle(12f, 15f, 2.6f)
        }
        stroke(1.5f) {
            poly(12f, 10.4f, 12f, 12.4f)
            poly(12f, 17.6f, 12f, 19.6f)
        }
    }

    val ImageView: ImageVector = icon("ImageView") {
        stroke(1.5f) {
            rect(1.8f, 2.6f, 22.2f, 21.4f)
            poly(1.8f, 17.4f, 8.6f, 10.6f, 14.4f, 17.4f)
            poly(13.2f, 16f, 16.6f, 12.2f, 22.2f, 17.8f)
        }
        solid { circle(17.4f, 7.8f, 1.8f) }
    }

    // ------------------------------------------------------------ 开始屏幕

    /** 信封，邮件图块。 */
    val Mail: ImageVector = icon("Mail") {
        stroke(1.6f) {
            rect(2f, 5f, 22f, 19f)
            poly(2f, 5f, 12f, 13.4f, 22f, 5f)
        }
    }

    // ------------------------------------------------------------ 项目操作

    /** 铅笔：重命名。 */
    val Edit: ImageVector = icon("Edit") {
        stroke(1.6f) {
            poly(3f, 21f, 4.6f, 16.2f, 16.4f, 4.4f, 19.6f, 7.6f, 7.8f, 19.4f)
            close()
            poly(14.8f, 6f, 18f, 9.2f)
        }
    }

    /** 垃圾桶：删除。 */
    val Delete: ImageVector = icon("Delete") {
        stroke(1.6f) {
            poly(3.4f, 6f, 20.6f, 6f)
            poly(9.4f, 6f, 9.4f, 3.2f, 14.6f, 3.2f, 14.6f, 6f)
            poly(5.6f, 6f, 6.8f, 21.2f, 17.2f, 21.2f, 18.4f, 6f)
            poly(10f, 10f, 10f, 17.4f)
            poly(14f, 10f, 14f, 17.4f)
        }
    }

    /** 向外指的箭头 + 托盘：导出。 */
    val Export: ImageVector = icon("Export") {
        stroke(1.6f) {
            poly(12f, 2.6f, 12f, 14.2f)
            poly(7.6f, 7f, 12f, 2.6f, 16.4f, 7f)
            poly(3.4f, 13f, 3.4f, 21.4f, 20.6f, 21.4f, 20.6f, 13f)
        }
    }

    /** 向内指的箭头 + 托盘：导入。 */
    val Import: ImageVector = icon("Import") {
        stroke(1.6f) {
            poly(12f, 2.6f, 12f, 14.2f)
            poly(7.6f, 9.8f, 12f, 14.2f, 16.4f, 9.8f)
            poly(3.4f, 13f, 3.4f, 21.4f, 20.6f, 21.4f, 20.6f, 13f)
        }
    }
}

/** 图标渲染入口：与编辑器共用同一套尺寸与着色实现。 */
@Composable
fun MetroIcon(
    icon: ImageVector,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    LumiIcon(
        icon = icon,
        contentDescription = null,
        modifier = modifier,
        tint = tint,
        size = size,
    )
}
