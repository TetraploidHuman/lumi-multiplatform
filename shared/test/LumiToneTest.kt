package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 配色是否落在 Material Design 3 的规范上。
 *
 * 这一层测试的价值在于：配色不再是"看起来还行"，而是可以对着规范核对。
 * 之前反复出问题的根源就是没有基准——每次只针对眼前那个色位手调，
 * 换个强调色或换个主题又要重来，而且永远不知道"应该"是多少。
 */
class LumiToneTest {

    private val dark = LumiColors.dark()
    private val light = LumiColors.light()

    @Test
    fun toneMatchesTheLabDefinition() {
        // tone 就是 CIELAB 的 L*：纯黑 0、纯白 100。
        assertEquals(0.0, LumiTone.toneOf(Color.Black), 0.5)
        assertEquals(100.0, LumiTone.toneOf(Color.White), 0.5)
    }

    @Test
    fun convertingToAToneKeepsTheHue() {
        // 只改亮度，色相方向不能翻。红转蓝这种事一旦发生，整屏颜色都会跑偏。
        val seed = Color(0xFF5B92C0)
        val low = LumiTone.atTone(seed, 30.0)
        val high = LumiTone.atTone(seed, 80.0)

        assertTrue(low.blue > low.red, "tone 30 of a blue seed should stay blue")
        assertTrue(high.blue > high.red, "tone 80 of a blue seed should stay blue")
        assertTrue(LumiTone.toneOf(low) < LumiTone.toneOf(high))
    }

    @Test
    fun everySeedLandsOnTheRequestedTone() {
        // 高 tone 时彩度多半超出色域，需要按比例收缩；无论怎么收缩，
        // 最终亮度都必须落在目标附近，否则规范给的对比度就不成立了。
        //
        // tone 100 是纯白，任何带彩度的颜色都到不了 —— 那是端点本身的性质，
        // 不是换算误差，因此从这一项里排除。
        for (bucket in LumiAccents.All) {
            for (tone in listOf(10.0, 20.0, 30.0, 40.0, 80.0, 90.0)) {
                val converted = LumiTone.atTone(bucket.seed, tone)
                val actual = LumiTone.toneOf(converted)
                assertTrue(
                    abs(actual - tone) <= 2.0,
                    "${bucket.seed} reached tone $actual instead of $tone",
                )
            }
        }
    }

    @Test
    fun shellAccentFollowsTheMdd3ContainerRoles() {
        // 界面里的色块面积大，按 MD3 的容器角色取：
        // 深色 tone 30 + 文字 tone 90，浅色 tone 90 + 文字 tone 10。
        for (bucket in LumiAccents.All) {
            val darkColors = LumiColors.dark().withAccent(bucket)
            val lightColors = LumiColors.light().withAccent(bucket)

            assertEquals(30.0, LumiTone.toneOf(darkColors.metro.navSelected), 2.0)
            assertEquals(90.0, LumiTone.toneOf(darkColors.metro.onAccent), 2.0)
            assertEquals(90.0, LumiTone.toneOf(lightColors.metro.navSelected), 2.0)
            assertEquals(10.0, LumiTone.toneOf(lightColors.metro.onAccent), 2.0)
        }
    }

    @Test
    fun theAccentPickerPreviewsTheColourTheUiActuallyUses() {
        // 选择器里的色块必须等于界面里色块实际用的颜色。
        // 曾经这里漏了 forContainer，取到 primary 角色（浅色主题 tone 40 偏深），
        // 而界面用的是容器角色（tone 90 很浅）——看上去就像「颜色搞反了」。
        for (bucket in LumiAccents.All) {
            for (isDark in listOf(true, false)) {
                val applied = LumiColors.of(isDark).withAccent(bucket).metro.navSelected
                val preview = bucket.of(isDark, forContainer = true)
                assertEquals(
                    applied,
                    preview,
                    "$bucket isDark=$isDark: picker preview differs from the applied colour",
                )
            }
        }
    }

    @Test
    fun textOnTheAccentIsReadableForEverySeedInBothThemes() {
        // 规范给出的 tone 组合必须真的达标——这是照搬规范的最终目的。
        for (bucket in LumiAccents.All) {
            for (isDark in listOf(true, false)) {
                val colors = LumiColors.of(isDark).withAccent(bucket)
                val ratio = LumiContrast.ratio(colors.metro.onAccent, colors.metro.navSelected)
                assertTrue(
                    ratio >= LumiContrast.AA_TEXT,
                    "$bucket isDark=$isDark: only ${ratio.toString().take(4)}:1",
                )
            }
        }
    }

    @Test
    fun darkModeUsesDarkTextOnABrightAccentAsMdd3Specifies() {
        // MD3 的深色主题给 onPrimary 用 tone 20，也就是**深色文字**。
        // 这点反直觉，但正是它让强调色在深色底上依旧醒目：
        // 色块 tone 30（暗）配文字 tone 90（亮），比把色块压暗去迁就白字更清楚。
        val colors = dark.withAccent(LumiAccents.Default)
        assertTrue(
            LumiTone.toneOf(colors.metro.navSelected) < 40.0,
            "dark mode container should be a low tone",
        )
        assertTrue(
            LumiTone.toneOf(colors.metro.onAccent) > 80.0,
            "dark mode container text should be a high tone",
        )
    }

    @Test
    fun lightModeInvertsTheRoles() {
        val colors = light.withAccent(LumiAccents.Default)
        assertTrue(LumiTone.toneOf(colors.metro.navSelected) > 80.0)
        assertTrue(LumiTone.toneOf(colors.metro.onAccent) < 20.0)
    }

    @Test
    fun changingTheAccentRepaintsEverythingDerivedFromIt() {
        val before = dark
        val after = dark.withAccent(LumiAccents.Teal)

        assertTrue(before.metro.navSelected != after.metro.navSelected)
        assertTrue(before.metro.barSelected != after.metro.barSelected)
        assertTrue(before.metro.tileSelected != after.metro.tileSelected)
        assertTrue(before.metro.folderTint != after.metro.folderTint)
    }

    @Test
    fun accentNamesSurviveTheRoundTripThroughStorage() {
        for (bucket in LumiAccents.All) {
            val name = LumiAccents.nameOf(bucket)
            assertEquals(bucket, LumiAccents.byName(name), "name '$name' did not round-trip")
        }
        assertEquals(LumiAccents.Default, LumiAccents.All.first())
    }

    @Test
    fun shellMatchesTheSampleItCameFrom() {
        // 深色版的 Shell 就是参考图的取样值 #5B92C0，tone 约 58。
        assertEquals(58.0, LumiTone.toneOf(LumiAccents.Shell.seed), 2.0)
        assertTrue(abs(LumiTone.toneOf(dark.metro.textPrimary) - 100.0) < 1.0)
    }
}
