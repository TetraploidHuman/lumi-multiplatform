package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/** 桌面端系统自带中文字形，直接用系统字族，外观与之前一致。 */
@Composable
actual fun rememberPlatformUiFontFamily(): FontFamily = FontFamily.SansSerif
