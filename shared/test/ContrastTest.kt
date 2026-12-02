package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 对比度工具本身的正确性，以及界面里几条必须成立的可读性底线。
 *
 * 配色策略（哪些角色取哪个 tone）由 [LumiToneTest] 对着 MD3 规范核对；
 * 这里只管「工具算得对」和「兜底规则不会漏」。
 */
class ContrastTest {

    private val dark = LumiColors.dark()
    private val light = LumiColors.light()

    @Test
    fun luminanceMatchesTheKnownEndpoints() {
        // 纯黑 0、纯白 1：公式抄错时这两个值最先崩。
        assertEquals(0.0, LumiContrast.luminance(Color.Black), 1e-6)
        assertEquals(1.0, LumiContrast.luminance(Color.White), 1e-6)
        // 黑白 21:1，是 WCAG 定义的上限。
        assertEquals(21.0, LumiContrast.ratio(Color.Black, Color.White), 1e-6)
    }

    @Test
    fun pickingWhiteOrBlackIsAlwaysSafeWhateverTheBackground() {
        // 白黑两条曲线在亮度 0.179 处相交，交点上是 4.58:1。
        // 因此「按底色选白或黑」这条兜底规则在任何底色下都不会失手，
        // 品牌色那种无法预先固定 tone 的场合就靠它。
        val crossing = 0.179f
        val dimmest = LumiContrast.ratio(Color.White, Color(crossing, crossing, crossing))
        assertTrue(dimmest >= LumiContrast.AA_TEXT)
    }

    @Test
    fun onColorPrefersWhiteWhenItIsReadable() {
        // 边界情形：可达标时绝不选黑，否则深蓝这类颜色会被判给黑字。
        assertEquals(Color.White, LumiContrast.onColor(Color(0xFF0078D7)))
        assertEquals(Color.Black, LumiContrast.onColor(Color(0xFF7FC5FF)))
    }

    @Test
    fun fadingTextNeverBreaksTheContrastFloor() {
        // 三级文字靠弱化拉开层次，弱化不能把可读性吃掉。
        for (bucket in LumiAccents.All) {
            for (isDark in listOf(true, false)) {
                val colors = LumiColors.of(isDark).withAccent(bucket)
                val fill = colors.metro.navSelected
                val onFill = colors.metro.onAccent
                for (amount in listOf(0.06f, 0.10f, 0.3f, 0.5f)) {
                    val faded = LumiContrast.faded(onFill, fill, amount)
                    assertTrue(
                        LumiContrast.ratio(faded, fill) >= LumiContrast.AA_TEXT,
                        "$bucket isDark=$isDark: fading by $amount broke readability",
                    )
                }
            }
        }
    }

    @Test
    fun primaryTextMeetsAaOnTheContentSurface() {
        for (colors in listOf(dark, light)) {
            val ratio = LumiContrast.ratio(colors.metro.textPrimary, colors.metro.content)
            assertTrue(
                ratio >= LumiContrast.AA_TEXT,
                "textPrimary is only ${ratio.toString().take(4)}:1 on content",
            )
        }
    }

    @Test
    fun mutedTextIsReadableButWeakerThanPrimary() {
        for (colors in listOf(dark, light)) {
            val primary = LumiContrast.ratio(colors.metro.textPrimary, colors.metro.content)
            val secondary = LumiContrast.ratio(colors.metro.textSecondary, colors.metro.content)
            assertTrue(secondary >= LumiContrast.AA_TEXT)
            assertTrue(secondary < primary, "secondary text should be weaker than primary")
        }
    }

    @Test
    fun 细线强调色在浅底上看得见() {
        // 输入框下划线与「加粗」的输入框光标都用 accentStrong：
        // 它是一根几像素宽的线，按 WCAG 对非文本 UI 元素的 3:1 要求验。
        for (colors in listOf(dark, light)) {
            val onChrome = LumiContrast.ratio(colors.accentStrong, colors.metro.chrome)
            assertTrue(
                onChrome >= LumiContrast.AA_LARGE,
                "accentStrong is only ${onChrome.toString().take(4)}:1 on the dialog surface",
            )
            val onEditor = LumiContrast.ratio(colors.accentStrong, colors.editorBackground)
            assertTrue(
                onEditor >= LumiContrast.AA_LARGE,
                "accentStrong is only ${onEditor.toString().take(4)}:1 on the editor background",
            )
        }
    }

    @Test
    fun 强调色比细线强调色更浅() {
        // 容器色是给大块底色用的，细线强调色必须比它更极端——
        // 否则「线」和「块」的区别就只剩面积了。
        for (colors in listOf(dark, light)) {
            val strong = LumiContrast.luminance(colors.accentStrong)
            val container = LumiContrast.luminance(colors.accent)
            if (colors.isDark) {
                assertTrue(strong > container, "dark theme: accentStrong should be brighter")
            } else {
                assertTrue(strong < container, "light theme: accentStrong should be darker")
            }
        }
    }

    @Test
    fun goldPairIsReachableInBothThemes() {
        // 端到端确认：主题色块上的文字（MD3 容器角色）在 8 个色位 × 2 个主题下
        // 全部达标。这条是前面所有讨论最终要守住的东西。
        for (bucket in LumiAccents.All) {
            for (isDark in listOf(true, false)) {
                val colors = LumiColors.of(isDark).withAccent(bucket)
                val ratio = LumiContrast.ratio(colors.metro.onAccent, colors.metro.navSelected)
                assertTrue(
                    ratio >= LumiContrast.AA_TEXT,
                    "$bucket isDark=$isDark: ${ratio.toString().take(4)}:1",
                )
            }
        }
    }
}
