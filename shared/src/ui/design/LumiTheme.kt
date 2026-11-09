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

/**
 * 主题模式：跟随系统，或强制深/浅。
 */
enum class LumiThemeMode {
    System,
    Light,
    Dark,
}

/**
 * Metro 外壳：下发颜色、字体、度量三套 Local，并同步 Material3 的
 * ColorScheme/Shapes，避免混用 Material 组件时样式跑偏。
 */
@Composable
fun LumiTheme(
    themeMode: LumiThemeMode = LumiThemeMode.System,
    accent: Color? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        LumiThemeMode.System -> isSystemInDarkTheme()
        LumiThemeMode.Dark -> true
        LumiThemeMode.Light -> false
    }

    val colors = remember(dark, accent) {
        val base = if (dark) LumiColors.dark() else LumiColors.light()
        if (accent == null) base else base.withAccent(accent)
    }
    val typography = remember { LumiTypography.default() }
    val dimens = remember { LumiDimens() }

    val selectionColors = remember(colors) {
        TextSelectionColors(
            handleColor = colors.accent,
            backgroundColor = colors.selection,
        )
    }

    val materialScheme = remember(colors) {
        if (colors.isDark) {
            darkColorScheme(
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
        } else {
            lightColorScheme(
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
    }

    val squareShapes = remember {
        Shapes(
            extraSmall = RoundedCornerShape(0.dp),
            small = RoundedCornerShape(0.dp),
            medium = RoundedCornerShape(0.dp),
            large = RoundedCornerShape(0.dp),
            extraLarge = RoundedCornerShape(0.dp),
        )
    }

    CompositionLocalProvider(
        LocalLumiColors provides colors,
        LocalLumiTypography provides typography,
        LocalLumiDimens provides dimens,
        LocalTextSelectionColors provides selectionColors,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            shapes = squareShapes,
            content = content,
        )
    }
}
