package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** What a Start tile opens. */
sealed interface MetroStartAction {
    /** Opens the file browser, optionally at a specific sidebar entry. */
    data class OpenFiles(val navLabel: String? = null) : MetroStartAction

    /** Placeholder for apps that are not implemented yet. */
    data class Launch(val appName: String) : MetroStartAction
}

/**
 * A Start tile's appearance.
 *
 * The span is deliberately *not* here: it belongs to the layout, where the tile is
 * placed as `MetroStartCell(tile, unit, cols = 2, rows = 2)`. Keeping the size out of
 * the data means the same tile description can be dropped anywhere.
 */
data class MetroStartTile(
    val label: String,
    val accent: Color,
    val action: MetroStartAction = MetroStartAction.Launch(label),
    val icon: ImageVector? = null,
    val image: String? = null,
    val caption: String? = null,
    val mosaic: List<String> = emptyList(),
)

object MetroStartData {

    // Palette from the reference. Blue carries the screen, a few tiles keep a brand
    // colour. Flat fills only.
    val AccentBlue = Color(0xFF7FC5FF)
    val MidBlue = Color(0xFF4A9BD8)
    val DeepBlue = Color(0xFF0078D7)
    val MutedBlue = Color(0xFF5C8FBF)
    val ExcelGreen = Color(0xFF39825A)
    val PptOrange = Color(0xFFDC6141)
    val NvidiaGreen = Color(0xFF76B900)
    val BilibiliPink = Color(0xFFD76789)
    val TwitterBlue = Color(0xFF1DA1F2)

    /** Bottom-anchored rail entries, mirroring the reference order. */
    val railItems: List<Pair<String, ImageVector>> = listOf(
        "All apps" to MetroIcons.Document,
        "Mail" to MetroIcons.Mail,
        "Photos" to MetroIcons.Photos,
        "Settings" to MetroIcons.Settings,
        "Power" to MetroIcons.Power,
    )

    // ---- tiles -----------------------------------------------------------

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

    val photo = MetroStartTile(
        label = "照片", accent = AccentBlue,
        action = MetroStartAction.Launch("Photos"), image = "thumb_08", caption = "照片",
    )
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
