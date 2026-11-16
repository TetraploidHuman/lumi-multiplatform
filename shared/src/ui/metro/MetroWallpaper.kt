package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import org.tetraploid.lumimultiplatform.resources.Res
import org.tetraploid.lumimultiplatform.resources.wallpaper_aurora
import org.tetraploid.lumimultiplatform.resources.wallpaper_canyon
import org.tetraploid.lumimultiplatform.resources.wallpaper_forest
import org.tetraploid.lumimultiplatform.resources.wallpaper_night
import org.jetbrains.compose.resources.DrawableResource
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

/** 切换顺序里的下一张壁纸，循环取用。 */
fun MetroWallpaper.next(): MetroWallpaper {
    val all = MetroWallpaper.entries
    return all[(all.indexOf(this) + 1) % all.size]
}

/**
 * 全屏壁纸（真实图片，按 cover 方式铺满）。
 *
 * 系统能模糊窗口后面的桌面时（见 [systemBackdropSupported]），窗口本身是半透明的，
 * 背景已经由合成器画好，这里再铺一张图会把它整个盖住。除了不画图，还要垫一层
 * alpha 1 的底：分层窗口里完全透明的像素会点击穿透，桌面图标会抢走鼠标。
 * 其余平台照常画壁纸，亚克力面板再对这张图做模糊。
 */
@Composable
fun MetroWallpaperBackground(wallpaper: MetroWallpaper, modifier: Modifier = Modifier) {
    if (systemBackdropSupported) {
        Box(modifier.fillMaxSize().acrylicBackdrop())
        return
    }
    Image(
        painter = painterResource(wallpaper.resource),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize().clipToBounds(),
    )
}
