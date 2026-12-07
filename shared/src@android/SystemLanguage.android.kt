package org.tetraploid.lumimultiplatform

import java.util.Locale

/** Android：与桌面端同源，`Locale.getDefault()` 已经是应用生效的语言。 */
actual fun systemPrefersChinese(): Boolean =
    Locale.getDefault().language.startsWith("zh")
