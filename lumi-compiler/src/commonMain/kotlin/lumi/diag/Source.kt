package lumi.diag

/**
 * 一份被编译的源码。
 *
 * 编译器的所有定位信息都以「文件 + 字符偏移」表示（[Span]），行号列号在这里按需换算，
 * 这样词法/语法/语义各层都不必各自维护行号表。
 */
class SourceFile(
    /** 展示用名字，通常是相对路径。 */
    val name: String,
    /** 完整源码文本。 */
    val text: String,
) {
    /** 每一行起始处的字符偏移。第 0 行从偏移 0 开始。 */
    private val lineStarts: IntArray = run {
        val starts = ArrayList<Int>(64)
        starts.add(0)
        for (i in text.indices) {
            if (text[i] == '\n') starts.add(i + 1)
        }
        starts.toIntArray()
    }

    /** 返回 0 基的行号；对越界偏移做钳制，保证错误渲染永不再抛异常。 */
    fun lineOf(offset: Int): Int {
        val at = offset.coerceIn(0, text.length)
        var lo = 0
        var hi = lineStarts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (lineStarts[mid] <= at) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** 返回 0 基的列号（按 UTF-16 码元计，与编辑器一致）。 */
    fun columnOf(offset: Int): Int {
        val at = offset.coerceIn(0, text.length)
        return at - lineStarts[lineOf(at)]
    }

    /** 返回指定行的文本，不含行尾换行符。 */
    fun lineText(line: Int): String {
        if (line < 0 || line >= lineStarts.size) return ""
        val from = lineStarts[line]
        val to = if (line + 1 < lineStarts.size) lineStarts[line + 1] else text.length
        return text.substring(from, to).trimEnd('\n', '\r')
    }
}

/**
 * 源码区间，闭开区间 `[start, end)`。
 *
 * 跨度只知道自己的文件与偏移，行列信息通过 [SourceFile] 现算。
 */
class Span(val source: SourceFile, val start: Int, val end: Int) {
    val line: Int get() = source.lineOf(start)
    val column: Int get() = source.columnOf(start)

    /** 与另一个跨度合并（用于「整个表达式」的跨度）。 */
    fun to(other: Span): Span =
        if (other.source !== source) this else Span(source, minOf(start, other.start), maxOf(end, other.end))

    override fun equals(other: Any?): Boolean =
        other is Span && other.source === source && other.start == start && other.end == end

    override fun hashCode(): Int = 31 * (31 * start + end) + source.name.hashCode()

    override fun toString(): String = "${source.name}:${line + 1}:${column + 1}"
}
