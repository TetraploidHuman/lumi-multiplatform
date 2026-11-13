package lumi.parse

import lumi.ast.AstExpr
import lumi.ast.AstModule
import lumi.diag.Diags
import lumi.diag.SourceFile
import lumi.diag.Span
import lumi.lex.Token
import lumi.lex.TokenKind
import lumi.lex.lex

/**
 * 手写递归下降语法分析器入口（状态与公开 API）。
 *
 * 实现按职责拆在同包内：
 * [ParseUtil] 游标与恢复、[ParseDecl] 模块/声明、[ParseStmt] 块与语句、
 * [ParseExpr] 表达式、[ParseMatch] if/for/match/模式。
 *
 * 整个分析过程**没有对象状态**：token 流上的位置、累积的诊断、以及「尾随闭包改写是否开启」
 * 都在不可变的 [PState] 里，每个分析函数把状态收进来、把新状态交出去
 * （`PState -> (语法树, PState)`）。
 *
 * 三条贯穿全文的约定：
 *
 * 1. **换行只在两处有意义**：`.` 允许另起一行继续链式调用；其余二元运算符必须与左操作数
 *    在同一行。除此之外换行完全等价于空白。
 * 2. **尾随闭包**（`xs.map { … }`）在语法层就改写成普通调用，AST 里因此没有「尾随」这一
 *    概念——后续各层只处理一种调用形态。`if` / `for` 用 `do` 分隔头部与主体，条件里的
 *    `{` 可以正常走尾随闭包（`if xs.any { it > 0 } do …`）。
 * 3. **出错即抛出 [ParseBailout]**，由最近的边界捕获并同步到下一处声明，从而一次编译能报出
 *    多个错误，而不是遇到第一个就放弃。失败信号**带着失败那一刻的状态**，所以诊断不会丢。
 */

/**
 * 语法分析状态。不可变记录：所有变化都是 `copy(...)`，没有「解析器对象」在背后记状态。
 */
data class PState(
    val tokens: List<Token>,
    val pos: Int,
    val diags: Diags,
    /** 是否允许把 `{` 改写成尾随闭包。 */
    val trailingClosure: Boolean,
) {
    fun error(message: String, span: Span?): PState = copy(diags = diags.error(message, span))
}

/**
 * 解析失败信号。它把失败那一刻的 [PState] 一起带走：诊断必须留下，而位置由恢复点决定
 * （恢复点用 `state.copy(pos = …)` 重新定位，试探失败则整份状态原样回退）。
 */
class ParseBailout(val state: PState) : RuntimeException("语法分析中断")

// ==================================================================== 入口

/** 解析整个模块，返回语法树与累积的诊断；开头就无法继续时语法树为 null。 */
fun parseModule(source: SourceFile, diags: Diags): Pair<AstModule?, Diags> =
    runParser(source, diags, 0, source.text.length, ::module)

/**
 * 解析一段独立的表达式文本（字符串插值用）。
 *
 * [span] 给出该片段在原文件中的绝对区间，于是二次词法得到的跨度仍然准确。
 */
fun parseExpressionIn(source: SourceFile, span: Span, diags: Diags): Pair<AstExpr?, Diags> =
    runParser(source, diags, span.start, span.end) { start ->
        val (expression, parsed) = expr(start)
        if (!at(parsed, TokenKind.EOF)) fail("插值表达式结尾有多余内容", peek(parsed).span, parsed)
        expression to parsed
    }

/**
 * 两个入口共用的骨架：词法分析 → 语法分析，失败时只保留诊断。
 *
 * 起点是「尾随闭包开启」的初始状态；[parse] 返回语法树与结束状态。
 */
private fun <A> runParser(
    source: SourceFile,
    diags: Diags,
    from: Int,
    to: Int,
    parse: (PState) -> Pair<A, PState>,
): Pair<A?, Diags> {
    val (tokens, lexed) = lex(source, diags, from, to)
    val start = PState(tokens, 0, lexed, trailingClosure = true)
    return try {
        val (node, parsed) = parse(start)
        node to parsed.diags
    } catch (b: ParseBailout) {
        null to b.state.diags
    }
}
