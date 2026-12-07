package org.tetraploid.lumimultiplatform

import java.util.Locale

/** 桌面端：直接读默认的 [Locale]。 */
actual fun systemPrefersChinese(): Boolean =
    Locale.getDefault().language.startsWith("zh")
