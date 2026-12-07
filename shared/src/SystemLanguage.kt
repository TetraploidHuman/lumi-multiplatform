package org.tetraploid.lumimultiplatform

/**
 * 系统语言。
 *
 * 只回答一个问题：用户的系统是不是中文。界面只有中英两种，
 * 因此不需要完整的 locale 字符串——多一层映射只会多一处可能出错的地方。
 *
 * 各平台的实现方式不同（JVM 读 `Locale`、Android 读 `Resources`、
 * Web 读 `navigator.language`），这正适合 `expect`/`actual`：
 * 同一时刻只会有一种「系统语言」，不存在需要同时存在多份实现的情形。
 */
expect fun systemPrefersChinese(): Boolean
