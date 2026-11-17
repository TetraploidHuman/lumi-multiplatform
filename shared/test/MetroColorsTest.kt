package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 外壳配色。
 *
 * 两条约束：
 * 1. 深色主题的取值必须与重构前那批写死的常量一致，否则改造会悄悄改变外观；
 * 2. 换强调色时所有由它派生的项都要跟着走，不能留下上一套的残留。
 */
class MetroColorsTest {

    private val dark = LumiColors.dark()
    private val light = LumiColors.light()

    @Test
    fun darkShellMatchesTheValuesThePagesWereDesignedAgainst() {
        // 这些是重构前 Metro 对象里的字面量，改一个数字都会让画面偏移。
        assertEquals(Color(0xFF1F1F1F), dark.metro.content)
        assertEquals(Color(0xFF262626), dark.metro.chrome)
        assertEquals(Color(0xFFFFFFFF), dark.metro.textPrimary)
        assertEquals(Color(0xFFCCCCCC), dark.metro.textSecondary)
        assertEquals(Color(0xFFECECEA), dark.metro.textNav)
        assertEquals(Color(0xFF989896), dark.metro.textMuted)
        assertEquals(Color(0xFFE06C75), dark.metro.errorText)
        assertEquals(Color(0xFF787878), dark.metro.divider)
        assertEquals(Color(0xFF262626), dark.metro.iconSelected)
        assertEquals(Color(0xFF2A2A2A), dark.metro.glyphSurface)
        assertEquals(Color(0x14FFFFFF), dark.metro.hoverWash)
        assertEquals(Color(0x1FFFFFFF), dark.metro.navHover)
        assertEquals(Color(0x14FFFFFF), dark.metro.tileHover)
    }

    @Test
    fun lightShellUsesDarkTextOnALightSurface() {
        // 浅色主题的可读性前提：底浅、字深。
        val white = Color(0xFFFFFFFF)
        assertTrue(
            luminance(light.metro.content) > luminance(light.metro.textPrimary),
            "light content ${light.metro.content} should be lighter than its text ${light.metro.textPrimary}",
        )
        assertNotEquals(white, light.metro.textPrimary)
        assertTrue(luminance(light.metro.chrome) > 0.8f, "light chrome should stay bright")
    }

    @Test
    fun darkAndLightDifferOnEverySurface() {
        // 两个主题不能共用同一批底色，否则「切换没有效果」这类问题会一直藏着。
        assertNotEquals(dark.metro.content, light.metro.content)
        assertNotEquals(dark.metro.chrome, light.metro.chrome)
        assertNotEquals(dark.metro.hoverWash, light.metro.hoverWash)
    }

    @Test
    fun changingTheAccentRepaintsEverythingDerivedFromIt() {
        val teal = LumiAccents.Teal
        val themed = dark.withAccent(teal)

        assertEquals(teal, themed.metro.navSelected)
        // 这几个都是从强调色算出来的，漏掉任何一个都会在界面上留下蓝色残影。
        assertNotEquals(dark.metro.barSelected, themed.metro.barSelected)
        assertNotEquals(dark.metro.tileSelected, themed.metro.tileSelected)
        assertNotEquals(dark.metro.accentSub, themed.metro.accentSub)
        assertNotEquals(dark.metro.folderTint, themed.metro.folderTint)
    }

    @Test
    fun defaultAccentKeepsTheShellIdenticalToTheUnthemedPalette() {
        // 默认强调色不该改变任何东西：启动画面必须和从前一样。
        val rebuilt = LumiColors.of(isDark = true, accent = LumiAccents.Default)
        assertEquals(dark.metro, rebuilt.metro)
    }

    private fun luminance(color: Color): Float =
        color.red * 0.3f + color.green * 0.59f + color.blue * 0.11f
}
