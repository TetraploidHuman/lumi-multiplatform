package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import org.tetraploid.lumimultiplatform.resources.Res
import org.tetraploid.lumimultiplatform.resources.jetbrains_mono_bold
import org.tetraploid.lumimultiplatform.resources.jetbrains_mono_bold_italic
import org.tetraploid.lumimultiplatform.resources.jetbrains_mono_italic
import org.tetraploid.lumimultiplatform.resources.jetbrains_mono_regular

/**
 * 代码字体：随包分发的 JetBrains Mono。
 *
 * 不用 `FontFamily.Monospace` 有两个原因：
 *
 * 1. 系统等宽字体在三端各不相同（Windows 是 Consolas，macOS 是 Menlo，
 *    Web 上没有时回落到浏览器默认），同一份代码在不同平台的字宽和行高都不一样。
 * 2. Web 端 `FontFamily.Monospace` 也可能触发运行时字体下载，首屏会跳一下。
 *
 * 字形文件放在 `composeResources/font`，由 Compose Resources 打包进各平台产物，
 * 因此三端渲染完全一致。
 */
@Composable
fun rememberLumiCodeFontFamily(): FontFamily = FontFamily(
    Font(Res.font.jetbrains_mono_regular, FontWeight.Normal, FontStyle.Normal),
    Font(Res.font.jetbrains_mono_bold, FontWeight.Bold, FontStyle.Normal),
    Font(Res.font.jetbrains_mono_italic, FontWeight.Normal, FontStyle.Italic),
    Font(Res.font.jetbrains_mono_bold_italic, FontWeight.Bold, FontStyle.Italic),
)
