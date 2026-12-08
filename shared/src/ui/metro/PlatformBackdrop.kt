package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import org.tetraploid.lumimultiplatform.ui.metro.MetroBlur.drawAcrylic

/**
 * 宿主能不能在窗口后面画一层真正模糊的桌面。
 *
 * 为真时窗口本身是半透明的，系统合成器会画出亚克力背景，应用因此把想透出模糊的
 * 区域画成透明的；为假时没有这样的合成器，应用画自己的壁纸再对壁纸做模糊。
 */
expect val systemBackdropSupported: Boolean

/**
 * 告诉平台当前界面是深色还是浅色。
 *
 * Windows 的亚克力染色是一次性写进窗口的，不会自己跟随界面：
 * 深色主题用暖炭色，浅色主题换成半透明浅灰，否则明亮界面上的面板会发脏。
 * 没有原生合成的平台忽略这个调用。
 */
expect fun updateBackdropTheme(isDark: Boolean)

/**
 * 占住一块亚克力区域。
 *
 * 系统合成器接管模糊时，这块区域不画任何可见内容。但**不能真的什么都不画**：
 * 分层窗口里 alpha 为 0 的像素会点击穿透，鼠标根本到不了应用（实测如此）。
 * 垫一层 alpha 极低的底就能拦住穿透——肉眼仍是模糊，命中测试却落在窗口上。
 * alpha 取 1/255，是能拦住穿透的最小值。
 */
fun Modifier.acrylicBackdrop(): Modifier =
    if (systemBackdropSupported) background(Color(0x01000000)) else this

/**
 * 让出一块亚克力区域：有系统合成器时只占住命中测试，否则对壁纸采样后自己模糊。
 *
 * @param wallpaper 壁纸采样，仅在无系统合成器时使用
 * @param tintTop 亚克力染色（上端），应随主题深浅变化
 * @param tintBottom 亚克力染色（下端），应随主题深浅变化
 */
fun Modifier.acrylicSurface(
    wallpaper: ImageBitmap,
    tintTop: Color,
    tintBottom: Color,
): Modifier =
    if (systemBackdropSupported) {
        background(Color(0x01000000))
    } else {
        drawBehind {
            drawAcrylic(
                rect = Rect(0f, 0f, size.width, size.height),
                wallpaper = wallpaper,
                tintTop = tintTop,
                tintBottom = tintBottom,
            )
        }
    }