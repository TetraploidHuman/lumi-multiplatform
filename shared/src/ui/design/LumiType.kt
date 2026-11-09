package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Metro 的字号梯度：对比来自字号而不是字重，小号一律放大字距。
 */
@Immutable
data class LumiTypography(
    val display: TextStyle,
    val title: TextStyle,
    val subtitle: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val caption: TextStyle,
    val captionStrong: TextStyle,
    val button: TextStyle,
    val mono: TextStyle,
    val monoSmall: TextStyle,
) {
    companion object {
        private val ui = FontFamily.SansSerif
        private val monoFamily = FontFamily.Monospace

        fun default(): LumiTypography = LumiTypography(
            display = TextStyle(
                fontFamily = ui,
                fontSize = 46.sp,
                lineHeight = 52.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.01).em,
            ),
            title = TextStyle(
                fontFamily = ui,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Light,
            ),
            subtitle = TextStyle(
                fontFamily = ui,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            body = TextStyle(
                fontFamily = ui,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
            ),
            bodyStrong = TextStyle(
                fontFamily = ui,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            caption = TextStyle(
                fontFamily = ui,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.04.em,
            ),
            captionStrong = TextStyle(
                fontFamily = ui,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.08.em,
            ),
            button = TextStyle(
                fontFamily = ui,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            mono = TextStyle(
                fontFamily = monoFamily,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Normal,
            ),
            monoSmall = TextStyle(
                fontFamily = monoFamily,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
            ),
        )
    }
}

/**
 * 度量令牌：4dp 栅格、直角、Metro 允许的最小点击区域。
 */
@Immutable
data class LumiDimens(
    val grid: Int = 4,
    val commandBarHeight: Int = 48,
    val pivotHeight: Int = 40,
    val navPaneWidth: Int = 280,
    val navRailWidth: Int = 48,
    val statusBarHeight: Int = 24,
    val touchTarget: Int = 40,
    val gutterWidth: Int = 52,
    val hairline: Int = 1,
    val accentStripe: Int = 4,
)

val LocalLumiTypography = staticCompositionLocalOf { LumiTypography.default() }
val LocalLumiDimens = staticCompositionLocalOf { LumiDimens() }
