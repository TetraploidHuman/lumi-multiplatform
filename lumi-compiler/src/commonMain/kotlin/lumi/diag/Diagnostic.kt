package lumi.diag

enum class Severity { ERROR, WARNING, NOTE }

/**
 * 一条编译诊断。
 *
 * Lumi 的设计要求错误信息「用具体值与期望说话」，因此诊断文本由产生方直接写成
 * 面向用户的一句话，这里只负责排版。诊断是**值**：构造之后不再改动。
 */
class Diagnostic(
    val severity: Severity,
    val message: String,
    val span: Span? = null,
) {
    /** 渲染成多行文本：位置、源码行、插入符。 */
    fun render(): String {
        val tag = when (severity) {
            Severity.ERROR -> "error"
            Severity.WARNING -> "warning"
            Severity.NOTE -> "note"
        }
        if (span == null) return "$tag: $message"
        val sb = StringBuilder()
        sb.append(span.source.name).append(':').append(span.line + 1).append(':').append(span.column + 1)
        sb.append(": ").append(tag).append(": ").append(message).append('\n')
        val lineText = span.source.lineText(span.line)
        val gutter = (span.line + 1).toString()
        sb.append(gutter).append(" | ").append(lineText).append('\n')
        sb.append(" ".repeat(gutter.length)).append(" | ")
        val col = span.column.coerceAtMost(lineText.length)
        val width = (span.end - span.start).coerceIn(1, maxOf(1, lineText.length - col))
        sb.append(" ".repeat(col)).append("^".repeat(width))
        return sb.toString()
    }
}

/**
 * 诊断集合。
 *
 * 诊断是值：追加生成新的一份，旧快照（解析试探点的 `PState`）不受影响。
 * 一次检查里诊断通常只有个位数，整表复制远比维护一条不可变链更直观。
 */
class Diags(val items: List<Diagnostic> = emptyList()) {

    val isNotEmpty: Boolean get() = items.isNotEmpty()

    val hasErrors: Boolean get() = items.any { it.severity == Severity.ERROR }

    /** 书写顺序（最早的在前），用于渲染。 */
    val ordered: List<Diagnostic> get() = items

    fun add(d: Diagnostic): Diags = Diags(items + d)

    fun error(message: String, span: Span? = null): Diags = add(Diagnostic(Severity.ERROR, message, span))

    fun warning(message: String, span: Span? = null): Diags = add(Diagnostic(Severity.WARNING, message, span))

    fun note(message: String, span: Span? = null): Diags = add(Diagnostic(Severity.NOTE, message, span))

    /** 把所有诊断渲染为可打印文本（每行一条）。 */
    fun render(): String = ordered.joinToString("\n") { it.render() }
}
