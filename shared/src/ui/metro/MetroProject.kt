package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.Color
import org.tetraploid.lumimultiplatform.currentTimeMillis
import org.tetraploid.lumimultiplatform.localDateLabel

/**
 * 一个项目。
 *
 * 项目只有**一层**：它直接持有一组文件，没有子目录。
 * 因此这里用 `files` 而不是文件树，编辑器把全部文件排成标签页展示。
 *
 * [files] 是可观察的列表：新建文件后标签条要立即多出一个标签，
 * 因此不能是构造后就不再变化的 `List`。
 *
 * 名字、说明、语言与强调色都是 `val`：需要改名时用「构造一个新项目、
 * 搬进原文件列表」的方式替换（见 `MetroState.confirmRenameProject`），
 * 这样存储里的 key 与卡片上的名字不会出现半新半旧的状态。
 *
 * [updatedAt] 是最近改动的时间戳（毫秒）。卡片上显示的「2 小时前」
 * 由它算出来，因此重启之后不会永远停在写死的那句话上。
 */
class MetroProject(
    val name: String,
    /** 一句话说明，卡片上最多显示两行。 */
    val summary: String,
    /** 使用的语言，例如 `Kotlin、Gradle`；只列名字，不写占比。 */
    val languages: String,
    /** 最近改动时间戳（毫秒）；新建与导入时取当前时间。可变是因为编辑内容要推进它。 */
    var updatedAt: Long,
    /** 卡片顶部色带与首字标记的颜色。 */
    val accent: Color,
    files: List<MetroProjectFile> = emptyList(),
) {
    /** 项目里的文件，顺序即标签页顺序。 */
    val files: SnapshotStateList<MetroProjectFile> = mutableStateListOf<MetroProjectFile>().apply {
        addAll(files)
    }

    /** 卡片上没有图标时，用名字首字作为标记。 */
    val initial: String get() = name.take(1).uppercase()

    /** 文件数，卡片右下角显示。 */
    val fileCount: Int get() = files.size

    /** 卡片上显示的时间：「刚刚」「3 小时前」「昨天」… */
    fun updatedLabel(s: LumiStrings): String = relativeTimeLabel(updatedAt, s)
}

/**
 * `Color` 的 ARGB 值，供落盘使用。
 *
 * 组合式 API 的 `Color.red/green/blue/alpha` 是 0f..1f 的浮点数，
 * 而存储与导入导出需要的是一串整数，因此统一转成 32 位有符号整数。
 * `toArgbLong` 与 `fromArgbLong` 必须成对使用，否则颜色会整体偏掉。
 */
fun Color.toArgbLong(): Long {
    val a = (alpha * 255f).toInt().coerceIn(0, 255).toLong()
    val r = (red * 255f).toInt().coerceIn(0, 255).toLong()
    val g = (green * 255f).toInt().coerceIn(0, 255).toLong()
    val b = (blue * 255f).toInt().coerceIn(0, 255).toLong()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/** [toArgbLong] 的逆运算；越界值会被夹到合法范围。 */
fun colorFromArgbLong(value: Long): Color {
    val a = ((value shr 24) and 0xFF).toInt()
    val r = ((value shr 16) and 0xFF).toInt()
    val g = ((value shr 8) and 0xFF).toInt()
    val b = (value and 0xFF).toInt()
    return Color(red = r, green = g, blue = b, alpha = a)
}

/**
 * 把时间戳换成卡片上的一行短文案。
 *
 * 只做「最近多久」这一档就够了：项目卡片不是提交历史，
 * 用户只需要一个大致的新旧感。超过一周直接给日期，避免「12 天前」这种没人算得清的说法。
 */
fun relativeTimeLabel(
    updatedAt: Long,
    s: LumiStrings,
    now: Long = currentTimeMillis(),
): String {
    val elapsed = (now - updatedAt).coerceAtLeast(0)
    val minutes = (elapsed / 60_000).toInt()
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> s.justNow
        minutes < 60 -> s.minutesAgo(minutes)
        hours < 24 -> s.hoursAgo(hours)
        days == 1 -> s.yesterday
        days < 7 -> s.daysAgo(days)
        else -> {
            val date = localDateLabel(updatedAt)
            date ?: s.daysAgo(days)
        }
    }
}

/**
 * 项目里的一个文件。
 *
 * 项目只有一层，因此 [name] 就是标签页上显示的全部信息，不需要目录。
 * [source] 是可变状态：编辑器直接在它上面输入，因此文件本身是「活」的，
 * 而不是每次编辑都重建整棵树。
 */
class MetroProjectFile(
    val name: String,
    initialSource: String = "",
) {
    var source by mutableStateOf(initialSource)

    /** 最后一次保存时的内容，用来判断是否有未保存改动。 */
    private var savedSource by mutableStateOf(initialSource)

    /** 是否有未保存的改动。 */
    val isDirty: Boolean get() = source != savedSource

    fun markSaved() {
        savedSource = source
    }

    /** 扩展名，状态栏用它显示文件类型。 */
    val extension: String get() = name.substringAfterLast('.', missingDelimiterValue = "")
}
