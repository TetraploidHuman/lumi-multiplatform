package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/**
 * 前景色与背景色的对比度计算，按 WCAG 2.1 的定义。
 *
 * 为什么需要它：强调色是用户可选的，深浅两个主题又各有一套色值，
 * 想在配色表里手写一个「压在强调色上的文字色」是不可能的——
 * 同一个白色压在浅蓝上只有 3.3:1，压在深蓝上有 5.6:1。
 * 因此这个颜色必须**算**出来，而不是挑出来。
 *
 * 参考的是两项已经成熟的成果：
 * - WCAG 2.1 的对比度公式与阈值（正文 4.5:1，大字与图形 3:1）；
 * - Material Design 3 的 `onPrimary` 概念：压在强调色上的前景色由强调色自身推导。
 */
object LumiContrast {

    /** 正文的最小对比度（WCAG AA，普通字号）。 */
    const val AA_TEXT = 4.5

    /** 大字与图形元素的最小对比度（WCAG AA）。 */
    const val AA_LARGE = 3.0

    /**
     * 相对亮度。
     *
     * 先把每个通道从 sRGB 的 gamma 编码还原成线性光强，再按人眼敏感度加权。
     * 直接用 sRGB 值加权会低估深色之间的差异。
     */
    fun luminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) +
            0.7152 * linear(color.green) +
            0.0722 * linear(color.blue)
    }

    /** 两色之间的对比度，范围 1.0（相同）到 21.0（纯黑对纯白）。 */
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /**
     * 压在该背景色上的文字应该用白还是黑。
     *
     * 关键在于「不要只比对比度」。纯白与纯黑两条曲线在亮度 0.179 处相交，
     * 交点附近两者都是 4.5 上下，此时按最大值挑选等于抛硬币——
     * 深蓝 #0078D7 就会被判给黑字，虽然数字上高 0.17，观感却很差。
     *
     * 因此规则是：**先满足可读性，再谈观感**。
     * 两个候选都达标时用白色（深色界面的惯例，也更容易与彩色底和谐），
     * 只有白色不达标才退到黑色。
     */
    fun onColor(background: Color): Color =
        if (ratio(Color.White, background) >= AA_TEXT - PREFERENCE_SLACK) Color.White else Color.Black

    /**
     * 判定「达标」时留的余量。
     *
     * #0078D7 的白字对比度是 4.4999…，理论上正好落在 4.5 上。
     * 若严格用 `>= 4.5` 判定，这种「刚好达标」的经典蓝会被判给黑字，
     * 观感明显更差。留一个极小的余量让这类边界值走白色这一侧。
     */
    private const val PREFERENCE_SLACK = 0.01

    /**
     * 文字压在某个底色上时的弱化版本，用于标题 / 正文 / 元信息的三级层次。
     *
     * 直接 `lerp(前景, 底色, t)` 会让对比度随 t 线性下滑，很容易跌出 AA。
     * 这里在保持层次感的前提下限制弱化量：只要还能达标就允许弱化，
     * 一旦不达标就停止加深。
     *
     * @param foreground 主文字色（通常是 [onColor] 的结果）
     * @param background 底色
     * @param amount 期望的弱化量，0 表示不弱化
     * @param floor 允许的最低对比度
     */
    fun faded(
        foreground: Color,
        background: Color,
        amount: Float,
        floor: Double = AA_TEXT,
    ): Color {
        val exact = lerp(foreground, background, amount)
        if (ratio(exact, background) >= floor) return exact
        // 二分回退到刚好达标的位置。
        var low = 0f
        var high = amount
        repeat(8) {
            val mid = (low + high) / 2f
            if (ratio(lerp(foreground, background, mid), background) >= floor) {
                low = mid
            } else {
                high = mid
            }
        }
        return lerp(foreground, background, low)
    }

    /** 该背景是否属于「深色」，据此决定用浅色还是深色前景。 */
    fun isDark(background: Color): Boolean = luminance(background) < 0.5
}
