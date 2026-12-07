package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/** Android 同样自带中文字形，用系统字族即可。 */
@Composable
actual fun rememberPlatformUiFontFamily(): FontFamily = FontFamily.SansSerif
