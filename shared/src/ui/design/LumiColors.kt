package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Metro 风格的语法高亮配色，与冷色强调色不冲突。
 */
@Immutable
data class LumiSyntaxColors(
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val function: Color,
    val type: Color,
    val operator: Color,
    val annotation: Color,
    val plain: Color,
)

/**
 * 设计令牌：只描述语义，不出现具体控件名。
 * 通过 [LocalLumiColors] 下发，强调色可运行时替换（Win10 允许用户自选强调色）。
 */
@Immutable
data class LumiColors(
    val isDark: Boolean,
    val base: Color,
    val surface: Color,
    val layer: Color,
    val layerAlt: Color,
    val divider: Color,
    val hover: Color,
    val pressed: Color,
    val accent: Color,
    val accentPressed: Color,
    val accentSubtle: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val error: Color,
    val warning: Color,
    val success: Color,
    val editorBackground: Color,
    val gutterBackground: Color,
    val currentLine: Color,
    val selection: Color,
    val caret: Color,
    val syntax: LumiSyntaxColors,
) {
    fun withAccent(accent: Color): LumiColors = copy(
        accent = accent,
        accentPressed = lerp(accent, Color.Black, 0.25f),
        accentSubtle = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
        selection = accent.copy(alpha = if (isDark) 0.35f else 0.26f),
        caret = accent,
    )

    companion object {
        fun dark(accent: Color = LumiAccents.Default): LumiColors = LumiColors(
            isDark = true,
            base = Color(0xFF000000),
            surface = Color(0xFF1F1F1F),
            layer = Color(0xFF272727),
            layerAlt = Color(0xFF303030),
            divider = Color(0x14FFFFFF),
            hover = Color(0x0FFFFFFF),
            pressed = Color(0x1FFFFFFF),
            accent = accent,
            accentPressed = lerp(accent, Color.Black, 0.25f),
            accentSubtle = accent.copy(alpha = 0.22f),
            onAccent = Color(0xFFFFFFFF),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0x99FFFFFF),
            textTertiary = Color(0x61FFFFFF),
            error = Color(0xFFE81123),
            warning = Color(0xFFFFB900),
            success = Color(0xFF107C10),
            editorBackground = Color(0xFF1B1B1B),
            gutterBackground = Color(0xFF1B1B1B),
            currentLine = Color(0x0FFFFFFF),
            selection = accent.copy(alpha = 0.35f),
            caret = accent,
            syntax = LumiSyntaxColors(
                keyword = Color(0xFF569CD6),
                string = Color(0xFFCE9178),
                number = Color(0xFFB5CEA8),
                comment = Color(0xFF6A9955),
                function = Color(0xFFDCDCAA),
                type = Color(0xFF4EC9B0),
                operator = Color(0xFFD4D4D4),
                annotation = Color(0xFFC586C0),
                plain = Color(0xFFD4D4D4),
            ),
        )

        fun light(accent: Color = LumiAccents.Default): LumiColors = LumiColors(
            isDark = false,
            base = Color(0xFFFFFFFF),
            surface = Color(0xFFF2F2F2),
            layer = Color(0xFFFFFFFF),
            layerAlt = Color(0xFFE6E6E6),
            divider = Color(0x1A000000),
            hover = Color(0x0A000000),
            pressed = Color(0x14000000),
            accent = accent,
            accentPressed = lerp(accent, Color.Black, 0.25f),
            accentSubtle = accent.copy(alpha = 0.12f),
            onAccent = Color(0xFFFFFFFF),
            textPrimary = Color(0xFF000000),
            textSecondary = Color(0x99000000),
            textTertiary = Color(0x61000000),
            error = Color(0xFFC42B1C),
            warning = Color(0xFF9D5D00),
            success = Color(0xFF0F7B0F),
            editorBackground = Color(0xFFFFFFFF),
            gutterBackground = Color(0xFFF2F2F2),
            currentLine = Color(0x08000000),
            selection = accent.copy(alpha = 0.26f),
            caret = accent,
            syntax = LumiSyntaxColors(
                keyword = Color(0xFF0000FF),
                string = Color(0xFFA31515),
                number = Color(0xFF098658),
                comment = Color(0xFF008000),
                function = Color(0xFF795E26),
                type = Color(0xFF267F99),
                operator = Color(0xFF000000),
                annotation = Color(0xFFAF00DB),
                plain = Color(0xFF1F1F1F),
            ),
        )
    }
}

/**
 * Win10 调色板里的强调色，供“更多”菜单切换。
 */
object LumiAccents {
    val WindowsBlue = Color(0xFF0078D7)
    val Cobalt = Color(0xFF0050EF)
    val Teal = Color(0xFF00B7C3)
    val Green = Color(0xFF107C10)
    val Orange = Color(0xFFEA4300)
    val Red = Color(0xFFE81123)
    val Purple = Color(0xFF7160E8)

    val Default: Color = WindowsBlue

    val All: List<Color> = listOf(WindowsBlue, Cobalt, Teal, Green, Orange, Red, Purple)
}

val LocalLumiColors = staticCompositionLocalOf { LumiColors.dark() }
