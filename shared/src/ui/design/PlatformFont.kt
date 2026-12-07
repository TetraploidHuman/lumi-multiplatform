package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/**
 * 界面的系统字体族。
 *
 * 桌面与 Android 直接使用 `FontFamily.SansSerif`——平台自带中文字形，
 * 外观与之前完全一致，也不会白白加载几 MB 的字体文件。
 *
 * Web（CanvasKit）是唯一例外：它跑在 wasm 里，拿不到浏览器的系统字体，
 * `FontFamily.SansSerif` 里一个汉字都没有，中文会整片变成方框。
 * 因此 Web 端改用随包分发的 Noto Sans SC 子集。
 *
 * 做成 `expect`/`actual` 而不是「系统字族 + 中文字体」的合成列表，
 * 是因为 `FontFamily(...)` 只接受资源字体，不接受通用字族；
 * 而 `FontFamily.System` 之类并不存在。与其绕路，不如让每个平台
 * 给出自己真正需要的那一份。
 */
@Composable
expect fun rememberPlatformUiFontFamily(): FontFamily
