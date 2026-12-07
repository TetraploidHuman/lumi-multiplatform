package org.tetraploid.lumimultiplatform

/**
 * Web：读浏览器的首选语言。
 *
 * Kotlin/Wasm 要求 `js(...)` 直接放在属性初始化表达式里，
 * 因此这里用一个属性取值，再在 Kotlin 侧做判断。
 */
private val preferredLanguage: String =
    js("(navigator.languages && navigator.languages[0]) || navigator.language || ''")

/** Web 的系统语言判断：浏览器给什么就看什么，取第一个。 */
actual fun systemPrefersChinese(): Boolean = preferredLanguage.lowercase().startsWith("zh")
