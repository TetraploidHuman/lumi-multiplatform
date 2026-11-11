package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import org.tetraploid.lumimultiplatform.resources.Res
import org.tetraploid.lumimultiplatform.resources.wallpaper_aurora
import org.tetraploid.lumimultiplatform.resources.wallpaper_canyon
import org.tetraploid.lumimultiplatform.resources.wallpaper_forest
import org.tetraploid.lumimultiplatform.resources.wallpaper_night
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource

/**
 * 可选的桌面壁纸。都是真实图片资源（不是代码里的渐变），
 * 导航栏的亚克力会直接对这张图片做模糊采样。
 */
enum class MetroWallpaper(val label: String, val resource: DrawableResource) {
    Canyon("Canyon", Res.drawable.wallpaper_canyon),
    Aurora("Aurora", Res.drawable.wallpaper_aurora),
    Forest("Forest", Res.drawable.wallpaper_forest),
    Night("Night", Res.drawable.wallpaper_night),
    ;

    companion object {
        val default = Canyon
    }
}

/**
 * Full-screen backdrop behind the whole UI.
 *
 * On a platform whose compositor blurs the desktop (see [systemBackdropSupported]) the
 * window itself is transparent and the system already draws the blurred backdrop, so
 * painting a wallpaper here would cover it up. Everywhere else the wallpaper image is
 * drawn normally, and the acrylic panel blurs a sample of that same image.
 */
@Composable
fun MetroWallpaperBackground(wallpaper: MetroWallpaper, modifier: Modifier = Modifier) {
    if (systemBackdropSupported) return
    Image(
        painter = painterResource(wallpaper.resource),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize().clipToBounds(),
    )
}

/**
 * 把壁纸图片绘制到给定范围，供亚克力模糊层复用。
 * [image] 是已经解码好的位图，避免每帧重新解码。
 */
fun DrawScope.drawWallpaperImage(
    image: ImageBitmap,
    alpha: Float = 1f,
    blurDownscale: Int = 1,
) {
    if (blurDownscale <= 1) {
        drawImage(
            image = image,
            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
            srcSize = androidx.compose.ui.unit.IntSize(image.width, image.height),
            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
        return
    }
    // 先画到低分辨率位图再放大 = 廉价模糊
    val lowW = (size.width / blurDownscale).toInt().coerceAtLeast(2)
    val lowH = (size.height / blurDownscale).toInt().coerceAtLeast(2)
    val low = ImageBitmap(lowW, lowH)
    MetroBlur.blitImage(low, image)
    drawImage(
        image = low,
        srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
        srcSize = androidx.compose.ui.unit.IntSize(lowW, lowH),
        dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
        dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

/** 亚克力 tint 色带：参考图实测壁纸透过率 0.2。 */
val MetroAcrylicTintTop = Color(0xFF201F1E)
val MetroAcrylicTintBottom = Color(0xFF2B2726)
const val MetroAcrylicWallpaperAlpha = 0.2f
