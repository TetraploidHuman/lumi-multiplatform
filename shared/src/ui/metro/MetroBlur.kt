package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/**
 * 亚克力 tint 色带：参考图实测壁纸透过率 0.2。
 *
 * 深浅两套都要有。此前只写了深色那一对，Web / Android 上**浅色主题**的面板
 * 也套深色染色，于是整块侧栏发黑发脏——桌面端看不出来，因为 Windows
 * 用的是系统合成器的亚克力，根本不走这段代码。
 */
val MetroAcrylicTintTop = Color(0xFF201F1E)
val MetroAcrylicTintBottom = Color(0xFF2B2726)

/** 浅色主题的染色：接近白的中性灰，仍带一点点暖，避免面板发蓝。 */
val MetroAcrylicTintTopLight = Color(0xFFF2F2F2)
val MetroAcrylicTintBottomLight = Color(0xFFE9E9E9)

const val MetroAcrylicWallpaperAlpha = 0.2f

/**
 * 跨平台毛玻璃工具。
 *
 * Compose 的 `Modifier.blur` 在桌面 / Web 上无效，因此这里用
 * “整张位图降采样到小尺寸 → 双线性放大回原尺寸”来近似高斯模糊。
 * 关键点：模糊的对象是**真实壁纸图片**，所以面板后能透出照片的明暗与结构，
 * 而不是代码里写死的渐变。
 */
object MetroBlur {

    /** 降采样倍数：越大越糊。桌面 / Web 上 8~14 比较接近 Windows 亚克力。 */
    const val DEFAULT_DOWNSCALE = 10

    /**
     * 把 [src] 的一块矩形区域绘制到 [target] 的整个范围。
     *
     * 三个公开函数都只是「取一部分源图、铺满目标位图」的不同参数组合，
     * 因此共用这一次 `drawImage` 调用。
     */
    private fun scaleInto(
        target: ImageBitmap,
        src: ImageBitmap,
        srcOffset: IntOffset = IntOffset.Zero,
        srcSize: IntSize = IntSize(src.width, src.height),
    ) = drawInto(target) {
        drawImage(
            image = src,
            srcOffset = srcOffset,
            srcSize = srcSize,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(target.width, target.height),
            filterQuality = FilterQuality.Low,
        )
    }

    /** 把 [src] 完整缩放绘制到 [target] 位图里。 */
    fun blitImage(target: ImageBitmap, src: ImageBitmap) = scaleInto(target, src)

    /** [src] 缩小 [downscale] 倍后的位图；放大回来就是廉价模糊。 */
    fun downsample(src: ImageBitmap, downscale: Int): ImageBitmap {
        if (downscale <= 1) return src
        val target = ImageBitmap(
            width = (src.width / downscale).coerceAtLeast(2),
            height = (src.height / downscale).coerceAtLeast(2),
        )
        return scaleInto(target, src).let { target }
    }

    /**
     * [src] 的居中 cover 裁切，缩放到 [width] x [height]。
     *
     * 与 `ContentScale.Crop` 的可见结果一致，亚克力采样才能和背后的照片对齐。
     */
    fun coverCrop(src: ImageBitmap, width: Int, height: Int): ImageBitmap {
        val srcAspect = src.width.toFloat() / src.height
        val dstAspect = width.toFloat() / height

        // 源图更宽就裁两侧，更高就裁上下——两种情况下裁出的区域都保持目标宽高比。
        val croppedWidth = if (srcAspect > dstAspect) (src.height * dstAspect).toInt() else src.width
        val croppedHeight = if (srcAspect > dstAspect) src.height else (src.width / dstAspect).toInt()

        val offset = IntOffset(
            (src.width - croppedWidth.coerceAtLeast(2)) / 2,
            (src.height - croppedHeight.coerceAtLeast(2)) / 2,
        )
        val target = ImageBitmap(width, height)
        return scaleInto(
            target = target,
            src = src,
            srcOffset = offset,
            srcSize = IntSize(croppedWidth.coerceAtLeast(2), croppedHeight.coerceAtLeast(2)),
        ).let { target }
    }

    /**
     * 在 [rect] 范围内绘制亚克力面板：
     * 1) 模糊后的壁纸图片
     * 2) 半透明 tint
     *
     * @param wallpaper 已经解码并裁成与屏幕同宽高比的壁纸位图
     * @param wallpaperAlpha 壁纸透过率（参考图实测 0.2）
     */
    fun DrawScope.drawAcrylic(
        rect: Rect,
        wallpaper: ImageBitmap,
        tintTop: Color = MetroAcrylicTintTop,
        tintBottom: Color = MetroAcrylicTintBottom,
        wallpaperAlpha: Float = MetroAcrylicWallpaperAlpha,
        downscale: Int = DEFAULT_DOWNSCALE,
    ) {
        if (rect.width <= 0f || rect.height <= 0f) return
        val alpha = wallpaperAlpha.coerceIn(0f, 1f)
        val blurred = downsample(wallpaper, downscale)

        clipRect(rect.left, rect.top, rect.right, rect.bottom) {
            // 1) 模糊壁纸
            drawImage(
                image = blurred,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(blurred.width, blurred.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
            // 2) 亚克力 tint
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(tintTop, tintBottom),
                    startY = rect.top,
                    endY = rect.bottom,
                ),
                topLeft = rect.topLeft,
                size = rect.size,
                alpha = 1f - alpha,
            )
        }
    }

    private inline fun drawInto(target: ImageBitmap, block: DrawScope.() -> Unit) {
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(target),
            size = Size(target.width.toFloat(), target.height.toFloat()),
            block = block,
        )
    }
}
