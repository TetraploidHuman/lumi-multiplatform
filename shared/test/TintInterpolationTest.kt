package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 交互底色的插值路径。
 *
 * 界面底色几乎总有一端是半透明，而 Compose 的 `lerp(Color, Color, t)` 在 Oklab
 * 感知空间里插值，RGB 与 alpha 的进度对不上，合成到背景上就会出现：
 *
 * - 蓝 → 透明：末段压到背景以下（闪黑）；
 * - 悬停白 → 蓝：中段比两端都亮（闪白）。
 *
 * [lerpPremultiplied] 先预乘再逐分量线性取值，合成结果恰好等于两端外观的直线过渡。
 * 下面的用例都断言「叠在底色上实际看到的颜色」，因为那才是用户看到的东西。
 */
class TintInterpolationTest {

    private val themeBlue = Color(0xFF5B92C0)
    private val hoverWhite = Color(0x1FFFFFFF)
    private val darkBackground = Color(0xFF2A2A2A)

    /** 8 位量化带来的误差，留两个量化步长。 */
    private val tolerance = 2f / 255f

    private fun channelsOf(color: Color): List<Float> = listOf(color.red, color.green, color.blue)

    /** 把颜色叠到不透明底色上，得到实际看到的 RGB。 */
    private fun Color.over(background: Color = darkBackground): Color = Color(
        red * alpha + background.red * (1f - alpha),
        green * alpha + background.green * (1f - alpha),
        blue * alpha + background.blue * (1f - alpha),
    )

    private fun channelDistance(a: Color, b: Color): Float =
        channelsOf(a).zip(channelsOf(b)).maxOf { (x, y) -> abs(x - y) }

    /** 手写的 sRGB 逐分量直线混合，作为「物理正确」的基准。 */
    private fun blend(from: Color, to: Color, fraction: Float): Color = Color(
        from.red + (to.red - from.red) * fraction,
        from.green + (to.green - from.green) * fraction,
        from.blue + (to.blue - from.blue) * fraction,
    )

    @Test
    fun premultipliedRoundTripsToTheOriginalColor() {
        val colors = listOf(themeBlue, hoverWhite, Color.Transparent, Color(0x80FF8800))
        for (color in colors) {
            val roundTripped = color.premultiplied().fromPremultiplied()
            assertTrue(
                channelDistance(color, roundTripped) <= tolerance,
                "round-trip changed $color into $roundTripped",
            )
            assertEquals(color.alpha, roundTripped.alpha, tolerance)
        }
    }

    @Test
    fun premultipliedPathIsAStraightBlendOfBothAppearances() {
        // 这是核心性质：中间帧的外观必须落在两端外观的连线上。
        val pairs = listOf(
            themeBlue to Color.Transparent,
            hoverWhite to themeBlue,
            themeBlue to hoverWhite,
        )
        for ((from, to) in pairs) {
            val startAppearance = from.over()
            val endAppearance = to.over()
            for (step in 0..10) {
                val t = step / 10f
                val frame = lerpPremultiplied(from, to, t).over()
                val expected = blend(startAppearance, endAppearance, t)
                assertTrue(
                    channelDistance(frame, expected) <= tolerance,
                    "from $from to $to at t=$t gave $frame, a straight blend is $expected",
                )
            }
        }
    }

    @Test
    fun naiveOklabLerpDarkensTheTailOfAFadeOut() {
        // 反证：Oklab 插值淡出到透明时，末段会压到背景色以下——用户看到的闪黑。
        val background = darkBackground
        val naiveFrames = (0..10).map { step ->
            lerp(themeBlue, Color.Transparent, step / 10f).over(background)
        }
        val darkest = naiveFrames.maxOf { frame ->
            // 相对背景的最大下沉量。
            maxOf(
                background.red - frame.red,
                background.green - frame.green,
                background.blue - frame.blue,
            )
        }

        assertTrue(
            darkest > 5f / 255f,
            "expected the Oklab fade-out to dip below the background, dip was $darkest",
        )
    }

    @Test
    fun premultipliedFadeOutNeverDipsBelowTheBackground() {
        // 同样的淡出，预乘路径永远停在背景色之上。
        for (step in 0..10) {
            val frame = lerpPremultiplied(themeBlue, Color.Transparent, step / 10f).over()
            val dip = maxOf(
                darkBackground.red - frame.red,
                darkBackground.green - frame.green,
                darkBackground.blue - frame.blue,
            )
            assertTrue(dip <= tolerance, "frame at t=${step / 10f} dipped below the background: $frame")
        }
    }

    @Test
    fun naiveOklabLerpOvershootsWhenFadingInFromHoverWhite() {
        // 反证：点击未选中项走的是「悬停白 → 主题蓝」，Oklab 中间某帧比两端都亮。
        val ceiling = channelsOf(hoverWhite.over()).zip(channelsOf(themeBlue.over())).map { (a, b) ->
            maxOf(a, b)
        }
        val overshot = (0..10).any { step ->
            val frame = lerp(hoverWhite, themeBlue, step / 10f).over()
            channelsOf(frame).zip(ceiling).any { (value, limit) -> value > limit + 5f / 255f }
        }

        assertTrue(overshot, "expected the Oklab fade-in to overshoot on some channel")
    }

    @Test
    fun premultipliedFadeInNeverExceedsTheEndpoints() {
        val ceiling = channelsOf(hoverWhite.over()).zip(channelsOf(themeBlue.over())).map { (a, b) ->
            maxOf(a, b) + tolerance
        }
        for (step in 0..10) {
            val frame = lerpPremultiplied(hoverWhite, themeBlue, step / 10f).over()
            channelsOf(frame).zip(ceiling).forEach { (value, limit) ->
                assertTrue(value <= limit, "frame at t=${step / 10f} overshot: $frame")
            }
        }
    }
}
