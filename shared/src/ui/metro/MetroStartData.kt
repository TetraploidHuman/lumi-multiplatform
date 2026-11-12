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
 */
data class MetroStartTile(
    val label: String,
    val accent: Color,
    val action: MetroStartAction = MetroStartAction.Launch(label),
    val icon: ImageVector? = null,
    val caption: String? = null,
    val mosaic: List<String> = emptyList(),
)

object MetroStartData {

    // 取自参考图的配色：蓝色主导整个屏幕，少数图块保留品牌色。全部为纯色填充。

    val AccentBlue = Color(0xFF7FC5FF)
    val MidBlue = Color(0xFF4A9BD8)
    val DeepBlue = Color(0xFF0078D7)
    val MutedBlue = Color(0xFF5C8FBF)
    val ExcelGreen = Color(0xFF39825A)
    val PptOrange = Color(0xFFDC6141)
    val NvidiaGreen = Color(0xFF76B900)
    val BilibiliPink = Color(0xFFD76789)
    val TwitterBlue = Color(0xFF1DA1F2)

    // ---- 图块 -----------------------------------------------------------

    val mail = MetroStartTile(
        label = "邮件", accent = AccentBlue,
        action = MetroStartAction.Launch("Mail"), icon = MetroIcons.Mail, caption = "邮件",
    )
    val edge = MetroStartTile(
        label = "Microsoft Edge", accent = DeepBlue, caption = "Microsoft Edge",
    )
    val nvidia = MetroStartTile(
        label = "NVIDIA", accent = NvidiaGreen,
        action = MetroStartAction.Launch("NVIDIA Control Panel"), caption = "NVIDIA Control Pa...",
    )
    val intel = MetroStartTile(
        label = "Intel", accent = MutedBlue,
        action = MetroStartAction.Launch("Intel Graphics"), caption = "英特尔® 显卡控制...",
    )

    val word = MetroStartTile(label = "Word", accent = DeepBlue)
    val excel = MetroStartTile(label = "Excel", accent = ExcelGreen)
    val powerpoint = MetroStartTile(label = "PowerPoint", accent = PptOrange)
    val store = MetroStartTile(label = "Store", accent = MidBlue)

    val twitter = MetroStartTile(label = "Twitter", accent = TwitterBlue)
    val bilibili = MetroStartTile(
        label = "哔哩哔哩动画", accent = BilibiliPink, caption = "哔哩哔哩动画",
    )
    val anime = MetroStartTile(
        label = "番剧", accent = MutedBlue,
        mosaic = listOf("thumb_01", "thumb_04", "thumb_17", "thumb_07"),
    )
    val files = MetroStartTile(
        label = "文件资源管理器", accent = MidBlue,
        action = MetroStartAction.OpenFiles(), icon = MetroIcons.Folder, caption = "文件",
    )
}
