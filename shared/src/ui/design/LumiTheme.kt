package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.systemPrefersChinese

/**
 * 主题模式：跟随系统，或强制深/浅。
 *
 * 显示名由 [LumiStrings] 提供，而不是挂在这个枚举上：
 * 枚举属于设计层，不该知道界面当前用哪种语言。
 */
enum class LumiThemeMode {
    System,
    Light,
    Dark,
}

/** 某个主题模式在当前界面语言下的显示名。 */
fun LumiThemeMode.label(s: LumiStrings): String = when (this) {
    LumiThemeMode.System -> s.themeSystem
    LumiThemeMode.Light -> s.themeLight
    LumiThemeMode.Dark -> s.themeDark
}

/**
 * Metro 外壳：下发颜色、字体、度量三套 Local，并同步 Material3 的
 * ColorScheme/Shapes，避免混用 Material 组件时样式跑偏。
 */
@Composable
fun LumiTheme(
    themeMode: LumiThemeMode = LumiThemeMode.System,
    accent: LumiAccents.Bucket = LumiAccents.Default,
    /** 编辑器偏好：缩进宽度与是否自动折行。 */
    editor: LumiEditorMetrics = LumiEditorMetrics(),
    /** 界面语言；`System` 会按平台给出的系统语言解析。 */
    language: LumiLanguage = LumiLanguage.System,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        LumiThemeMode.System -> isSystemInDarkTheme()
        LumiThemeMode.Dark -> true
        LumiThemeMode.Light -> false
    }

    // 主题与色位都没变时复用同一批令牌缓存。
    val colors = remember(dark, accent) {
        LumiColors.of(dark).withAccent(accent)
    }
    // 代码字体随包分发，三端渲染一致。
    // UI 字体按平台给：桌面/Android 用系统字族，Web 用随包的中文字体。
    val codeFamily = rememberLumiCodeFontFamily()
    val uiFamily = rememberPlatformUiFontFamily()
    val typography = remember(codeFamily, uiFamily, editor) {
        LumiTypography.default(code = codeFamily, metrics = editor, ui = uiFamily)
    }
    val dimens = remember { LumiDimens() }

    val selectionColors = remember(colors) {
        TextSelectionColors(
            handleColor = colors.accent,
            backgroundColor = colors.selection,
        )
    }

    val materialScheme = remember(colors) {
        // 深浅两套 ColorScheme 的字段完全相同，所以先取默认的一版，
        // 再把本项目的令牌覆盖进去，字段因此只写一遍。
        val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.surface,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.layer,
            onSurfaceVariant = colors.textSecondary,
            error = colors.error,
        )
    }

    val squareShapes = remember { rightAngledShapes() }

    CompositionLocalProvider(
        LocalLumiColors provides colors,
        LocalLumiTypography provides typography,
        LocalLumiDimens provides dimens,
        LocalLumiEditorMetrics provides editor,
        LocalLumiStrings provides stringsFor(language.resolve(systemPrefersChinese())),
        LocalTextSelectionColors provides selectionColors,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            shapes = squareShapes,
            content = content,
        )
    }
}

/** Metro 只用直角，因此五档圆角全部为 0。 */
private fun rightAngledShapes(): Shapes {
    val square = RoundedCornerShape(0.dp)
    return Shapes(
        extraSmall = square,
        small = square,
        medium = square,
        large = square,
        extraLarge = square,
    )
}
