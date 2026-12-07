package org.tetraploid.lumimultiplatform.ui.design

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 当前语言的文案。
 *
 * 用 CompositionLocal 下发而不是逐层传参：文案几乎每个界面都要用，
 * 作为参数一路递下去会让每个中间层都被迫携带一个与它无关的东西。
 *
 * 默认值是英文，预览与单独渲染某个组件时不需要额外搭架子。
 */
val LocalLumiStrings = staticCompositionLocalOf<LumiStrings> { EnglishStrings }
