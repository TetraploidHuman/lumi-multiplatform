package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow

/**
 * 色调（tone）工具：把任意颜色换算到 Material Design 3 定义的某个 tone 上。
 *
 * MD3 的配色不是"挑几个好看的颜色"，而是一套**基于感知亮度**的机械映射：
 * 每个角色都对应一个固定的 tone，深浅两套主题只是同一批 tone 的不同分配。
 * tone 的定义就是 CIELAB 的 L*（0 为黑、100 为白）。
 *
 * 为什么直接用 tone 而不是逐个手调亮度：手调只能保证「这一刻这个色位」成立，
 * 换一个强调色或换一个主题就又要重算。写成 tone 之后，任何颜色都能落到
 * 规范给定的对比度上，不必再靠试。
 *
 * 参考 Material Color Utilities 中 `Hct.from(hue, chroma, tone)` 与
 * `scheme.ts` 里的角色表；这里用 CIELAB 的 LCh 做等价换算，
 * 保留原色相与彩度，只改亮度。
 */
object LumiTone {

    private val whiteX = 0.95047
    private val whiteY = 1.0
    private val whiteZ = 1.08883

    private fun linearize(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun delinearize(channel: Double): Double {
        val c = channel.coerceIn(0.0, 1.0)
        return if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1 / 2.4) - 0.055
    }

    /** sRGB → CIELAB。[Color] 的三个通道读出来本来就是 sRGB。 */
    private fun toLab(color: Color): Triple<Double, Double, Double> {
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)

        val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b

        fun f(value: Double): Double =
            if (value > 0.008856) cbrt(value) else 7.787 * value + 16.0 / 116.0

        val fx = f(x / whiteX)
        val fy = f(y / whiteY)
        val fz = f(z / whiteZ)

        return Triple(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    /** CIELAB → sRGB；超出色域的分量会被夹到边界。 */
    private fun fromLab(l: Double, a: Double, b: Double): Color {
        val fy = (l + 16) / 116.0
        val fx = fy + a / 500.0
        val fz = fy - b / 200.0

        fun finv(value: Double): Double {
            val cubed = value * value * value
            return if (cubed > 0.008856) cubed else (value - 16.0 / 116.0) / 7.787
        }

        val y = finv(fy) * whiteY
        val x = finv(fx) * whiteX
        val z = finv(fz) * whiteZ

        val r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val bb = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z

        return Color(
            delinearize(r).toFloat(),
            delinearize(g).toFloat(),
            delinearize(bb).toFloat(),
            1f,
        )
    }

    /** 颜色当前的 tone（= L*）。 */
    fun toneOf(color: Color): Double = toLab(color).first

    /**
     * 把 [color] 换算到指定 [tone]，保留色相；彩度按色域上限自适应。
     *
     * 直接沿用原彩度会出问题：tone 90 这种接近白的位置放不下高彩度，
     * 夹色后色相会偏，整块变成淡白（蓝色种子会得到 RGB(179,232,255)，
     * 几乎看不出是蓝的）。
     *
     * 做法分两步：先在 LAB 里按比例收缩彩度找到色域内的解，
     * 再用一次数值校正把亮度精确压回目标 tone——
     * 收缩彩度会顺带改变 L*，不校正的话 tone 会漂到 32 甚至 22。
     */
    fun atTone(color: Color, tone: Double): Color {
        val (_, a, b) = toLab(color)
        val target = tone.coerceIn(0.0, 100.0)

        var scale = 1.0
        var candidate = fromLab(target, a, b)
        repeat(16) {
            if (isInGamut(candidate) && !hueDrifted(a, b, candidate)) return correctTone(candidate, target)
            scale *= 0.82
            candidate = fromLab(target, a * scale, b * scale)
        }
        return correctTone(candidate, target)
    }

    /**
     * 把亮度数值校正到 [target]。
     *
     * 在 L* 上加一个增量再换算回去：`fromLab` 的 L 通道与最终 L* 是单调的，
     * 因此迭代几次就能收敛到目标，无需解析求逆。
     */
    private fun correctTone(color: Color, target: Double): Color {
        val (l, a, b) = toLab(color)
        var current = color
        var offset = 0.0
        repeat(6) {
            val deviation = target - toneOf(current)
            if (abs(deviation) < 0.4) return current
            offset += deviation
            current = fromLab((l + offset).coerceIn(0.0, 100.0), a, b)
        }
        return current
    }

    /** 三个通道都落在 [0,1] 内才算没有夹色。 */
    private fun isInGamut(color: Color): Boolean =
        color.red in 0f..1f && color.green in 0f..1f && color.blue in 0f..1f

    /** 换算回来后色相是否明显偏离原始方向。 */
    private fun hueDrifted(a: Double, b: Double, converted: Color): Boolean {
        val (_, a2, b2) = toLab(converted)
        // 彩度极低的颜色没有可辨色相，不必苛求。
        if (hypot(a2, b2) < 2.0) return false
        val originalHue = atan2(b, a)
        val newHue = atan2(b2, a2)
        var diff = abs(originalHue - newHue)
        if (diff > PI) diff = 2 * PI - diff
        return diff > 0.20
    }
}
