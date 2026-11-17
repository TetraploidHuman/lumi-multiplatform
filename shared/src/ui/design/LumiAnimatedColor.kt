package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/**
 * 颜色的插值表示：预乘 alpha 的四个分量。
 *
 * 不用 Compose 自带的 `lerp(Color, Color, t)`，因为它在 **Oklab** 感知空间里插值。
 * 感知空间适合「两端都实心、只换色相」的场合，但界面底色几乎总有一端是半透明，
 * 于是 RGB 与 alpha 的进度不同步，合成到背景上就会出差：
 *
 * - 蓝 → 透明：末段压到背景色以下，看起来是闪黑；
 * - 悬停白 → 蓝：中段红色分量比两端都亮，看起来是闪白。
 *
 * 预乘之后再逐分量线性插值才是物理正确的：alpha 已经乘进 RGB，两者一起走，
 * 合成到任何底色上都恰好等于「两端外观的直线过渡」。
 */
private object PremultipliedColorConverter : TwoWayConverter<Color, AnimationVector4D> {
    override val convertToVector: (Color) -> AnimationVector4D = { color ->
        AnimationVector4D(
            color.red * color.alpha,
            color.green * color.alpha,
            color.blue * color.alpha,
            color.alpha,
        )
    }

    override val convertFromVector: (AnimationVector4D) -> Color = { vector ->
        val alpha = vector.v4
        if (alpha <= 0f) {
            Color.Transparent
        } else {
            Color(vector.v1 / alpha, vector.v2 / alpha, vector.v3 / alpha, alpha)
        }
    }
}

/**
 * 把颜色换成预乘 alpha 形式，供测试与手动换算使用。
 *
 * 动画本身走 [PremultipliedColorConverter]，这里只是同一套换算的纯函数版本。
 */
internal fun Color.premultiplied(): Color =
    if (alpha >= 1f) this else Color(red * alpha, green * alpha, blue * alpha, alpha)

/** [premultiplied] 的逆运算：还原成可直接绘制的直通颜色。 */
internal fun Color.fromPremultiplied(): Color =
    if (alpha <= 0f) Color.Transparent else Color(red / alpha, green / alpha, blue / alpha, alpha)

/**
 * 在两色之间按预乘 alpha 线性取值，与动画系统每帧算出的结果完全一致。
 *
 * 抽成纯函数是为了让测试能直接验证路径，而不必启动动画。
 */internal fun lerpPremultiplied(from: Color, to: Color, fraction: Float): Color {
    val start = PremultipliedColorConverter.convertToVector(from)
    val stop = PremultipliedColorConverter.convertToVector(to)
    fun at(a: Float, b: Float) = a + (b - a) * fraction
    return PremultipliedColorConverter.convertFromVector(
        AnimationVector4D(
            at(start.v1, stop.v1),
            at(start.v2, stop.v2),
            at(start.v3, stop.v3),
            at(start.v4, stop.v4),
        ),
    )
}

/**
 * 按预乘 alpha 线性插值的颜色过渡。
 *
 * 换算成本很低，但把「两端色相不同、透明度也不同」这条最容易出错的路径收在一处：
 * 调用方给出普通颜色，拿到的也是普通颜色。
 *
 * 透明端点不再需要外部锚定：alpha=0 在预乘空间就是 (0,0,0)，与 `Color.Transparent` 等价。
 */
@Composable
fun animateLumiColorAsState(
    targetValue: Color,
    animationSpec: AnimationSpec<Color> = tween(durationMillis = 120),
    label: String = "lumiColor",
): State<Color> {
    val animatable = remember {
        Animatable(targetValue, PremultipliedColorConverter, label = label)
    }
    LaunchedEffect(animatable, targetValue, animationSpec) {
        animatable.animateTo(targetValue, animationSpec)
    }
    return animatable.asState()
}
