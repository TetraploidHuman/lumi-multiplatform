package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import org.tetraploid.lumimultiplatform.resources.Res
import org.tetraploid.lumimultiplatform.resources.noto_sans_sc_regular

/**
 * Web 端拿不到浏览器的系统字体：CanvasKit 在 wasm 里渲染，
 * 通用字族 `SansSerif` 里没有任何汉字，中文会整片变成方框。
 *
 * 因此这里只给随包分发的 Noto Sans SC 子集。它同时含 Latin 与 GB2312 汉字，
 * 所以英文界面也不会退化成别的字形。
 */
@Composable
actual fun rememberPlatformUiFontFamily(): FontFamily = FontFamily(
    Font(Res.font.noto_sans_sc_regular, FontWeight.Normal, FontStyle.Normal),
)
