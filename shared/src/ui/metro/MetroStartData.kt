package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** 一个开始图块会打开什么。 */
sealed interface MetroStartAction {
    /** 打开文件浏览器，可指定侧栏条目。 */
    data class OpenFiles(val navLabel: String? = null) : MetroStartAction

    /** 尚未实现的应用占位。 */
    data class Launch(val appName: String) : MetroStartAction
}

/**
 * 一个开始图块的外观。
 *
 * 跨度刻意**不**放在这里：它属于布局，写在该图块被摆放的地方，例如
 * `MetroStartCell(tile, unit, cols = 2, rows = 2)`。把尺寸排除在数据之外，
 * 同一份图块描述就能放到任意位置。
 *
 * [accent] 为 null 表示「中性磁贴」：跟随当前主题的强调色，
 * 主题一换整屏的颜色一起走。品牌磁贴（Excel、Edge、NVIDIA、B站…）则给出具体颜色，
 * 那是应用自身的标识，不该被主题改掉。
 */
data class MetroStartTile(
    val label: String,
    val accent: Color? = null,
    val action: MetroStartAction = MetroStartAction.Launch(label),
    val icon: ImageVector? = null,
    val caption: String? = null,
    val mosaic: List<String> = emptyList(),
)

object MetroStartData {

    // 品牌色：取自各自的官方标识，不随主题变化。
    // 其余磁贴留空 accent，跟随主题强调色。

    val DeepBlue = Color(0xFF0078D7)
    val ExcelGreen = Color(0xFF39825A)
    val PptOrange = Color(0xFFDC6141)
    val NvidiaGreen = Color(0xFF76B900)
    val BilibiliPink = Color(0xFFD76789)

    // ---- 图块 -----------------------------------------------------------

    val mail = MetroStartTile(
        label = "邮件",
        action = MetroStartAction.Launch("Mail"), icon = MetroIcons.Mail, caption = "邮件",
    )
    val edge = MetroStartTile(
        label = "Microsoft Edge", accent = DeepBlue, caption = "Microsoft Edge",
    )
    val nvidia = MetroStartTile(
        label = "NVIDIA", accent = NvidiaGreen,
        action = MetroStartAction.Launch("NVIDIA Control Panel"), caption = "NVIDIA Control",
    )
    val intel = MetroStartTile(
        label = "Intel",
        action = MetroStartAction.Launch("Intel Graphics"), caption = "英特尔",
    )

    val word = MetroStartTile(label = "Word")
    val excel = MetroStartTile(label = "Excel", accent = ExcelGreen)
    val powerpoint = MetroStartTile(label = "PowerPoint", accent = PptOrange)
    val store = MetroStartTile(label = "Store")

    val twitter = MetroStartTile(label = "Twitter")
    val bilibili = MetroStartTile(
        label = "哔哩哔哩动画", accent = BilibiliPink, caption = "哔哩哔哩动画",
    )
    val anime = MetroStartTile(
        label = "番剧", caption = "相册",
    )
    val files = MetroStartTile(
        label = "文件资源管理器",
        action = MetroStartAction.OpenFiles(), icon = MetroIcons.Folder, caption = "文件",
    )
}
