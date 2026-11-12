package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.Image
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

/** 全屏壁纸（真实图片，按 cover 方式铺满）。 */
@Composable
fun MetroWallpaperBackground(wallpaper: MetroWallpaper, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(wallpaper.resource),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize().clipToBounds(),
    )
}
