package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics

/**
 * 括号配对与匹配，全部是纯函数。
 *
 * 配对分两件事，名字相近但语义不同：
 *
 * - **自动补全**：输入左括号时顺手插入右括号，光标停在两者之间；
 * - **匹配高亮**：光标贴着某个括号时，找出与它成对的那一个。
 *
 * 后者必须跳过字符串与注释里的括号，否则 `"("` 会把配对算错。
 */

/** 左右括号的对应关系。只有这三种在 Lumi 里有意义。 */
private val BracketPairs = mapOf('(' to ')', '[' to ']', '{' to '}')

/** 右括号到左括号的反查表。 */
private val ClosingBrackets = BracketPairs.entries.associate { (open, close) -> close to open }

/** 只有这三种开括号会自动补全右半边。 */
private fun closingFor(open: Char): Char? = BracketPairs[open]

/** 这段字符是否处在字符串或行注释里——配对时需要跳过它们。 */
private fun isCodeAt(text: String, rules: LumiSyntaxRules, index: Int): Boolean {
    if (text.isEmpty()) return true
    val at = index.coerceIn(0, text.length - 1)
    return rules.tokenize(text).none { span ->
        at in span.start until span.end &&
            (span.kind == LumiTokenKind.String || span.kind == LumiTokenKind.Comment)
    }
}

/**
 * 输入一个字符后的新值：开括号自动补全，闭合括号按需「越过」。
 *
 * 三种情况：
 *
 * 1. 输入 `(`、`[`、`{` → 插入一对，光标落在中间；
 * 2. 输入右括号且下一个字符正好是同一个右括号 → 不插入，只把光标右移一格
 *    （用户其实是在「穿过」已经自动补好的那一个）；
 * 3. 其他字符 → 原样返回，交回文本域的默认处理。
 *
 * 有选区时先删掉选区再判断，与文本域的默认行为一致。
 */
fun TextFieldValue.autoCloseBracket(inserted: Char, rules: LumiSyntaxRules): TextFieldValue? {
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(0, text.length)
    val before = text.substring(0, start)
    val after = text.substring(end)

    // 闭合括号：下一个字符就是它时直接跨过去。
    val matchingOpen = ClosingBrackets[inserted]
    if (matchingOpen != null && selection.collapsed && after.startsWith(inserted)) {
        return copy(selection = TextRange(start + 1))
    }

    val close = closingFor(inserted) ?: return null
    // 引号与注释里的括号不补全：那不是代码结构。
    if (!isCodeAt(before.ifEmpty { " " }, rules, before.length)) return null
    // 空的补全对，光标停在中间。
    val paired = "$inserted$close"
    return copy(
        text = before + paired + after,
        selection = TextRange(start + 1),
    )
}

/**
 * 退格：如果光标正夹在一对自动补全的括号中间，一次删掉两个。
 *
 * 这是自动补全的配套动作——否则用户补全后还要按两次退格。
 */
fun TextFieldValue.backspaceBracketPair(rules: LumiSyntaxRules): TextFieldValue? {
    if (!selection.collapsed) return null
    val caret = selection.end.coerceIn(0, text.length)
    if (caret == 0 || caret >= text.length) return null

    val open = text[caret - 1]
    val close = text[caret]
    if (closingFor(open) != close) return null
    if (!isCodeAt(text.substring(0, caret - 1).ifEmpty { " " }, rules, caret - 2)) return null

    return copy(
        text = text.removeRange(caret - 1, caret + 1),
        selection = TextRange(caret - 1),
    )
}

/**
 * 与光标处括号成对的那个括号的下标；没有可配对括号时返回 null。
 *
 * 返回的是 `first to second` 两个下标，绘制高亮时两个都画。
 * 优先看光标左边的字符（刚输入完的情形），再看右边。
 */
fun matchingBrackets(text: String, caret: Int, rules: LumiSyntaxRules): Pair<Int, Int>? {
    if (text.isEmpty()) return null
    val at = caret.coerceIn(0, text.length)

    // 先试光标左边，再试右边。
    val candidates = listOfNotNull(
        (at - 1).takeIf { it in text.indices },
        at.takeIf { it in text.indices },
    )
    val codeSpans = rules.tokenize(text)
    val isCode = { i: Int ->
        i in text.indices && codeSpans.none { span ->
            i in span.start until span.end &&
                (span.kind == LumiTokenKind.String || span.kind == LumiTokenKind.Comment)
        }
    }

    for (index in candidates) {
        if (!isCode(index)) continue
        val bracket = text[index]
        val partner = when {
            bracket in BracketPairs -> findClosing(text, index, bracket, isCode)
            bracket in ClosingBrackets -> findOpening(text, index, bracket, isCode)
            else -> null
        }
        if (partner != null) return minOf(index, partner) to maxOf(index, partner)
    }
    return null
}

/** 从 [from] 处的开括号往后找配对的右括号，同种括号嵌套会互相抵消。 */
private fun findClosing(
    text: String,
    from: Int,
    open: Char,
    isCode: (Int) -> Boolean,
): Int? {
    val close = BracketPairs.getValue(open)
    var depth = 0
    for (i in from until text.length) {
        if (!isCode(i)) continue
        when (text[i]) {
            open -> depth++
            close -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return null
}

/** 从 [from] 处的右括号往前找配对的左括号。 */
private fun findOpening(
    text: String,
    from: Int,
    closing: Char,
    isCode: (Int) -> Boolean,
): Int? {
    val open = ClosingBrackets.getValue(closing)
    var depth = 0
    for (i in from downTo 0) {
        if (!isCode(i)) continue
        when (text[i]) {
            closing -> depth++
            open -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return null
}

/**
 * 换行时若光标紧跟在右括号之后、且该右括号是 `}`，把缩进回退一层。
 *
 * IDEA 的默认行为：写完块的最后一个 `}` 回车后，新行回到块的父级缩进。
 */
fun TextFieldValue.dedentCloser(metrics: LumiEditorMetrics): TextFieldValue? {
    if (!selection.collapsed) return null
    val caret = selection.end.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0))
        .let { if (it < 0) 0 else it + 1 }
    val prefix = text.substring(lineStart, caret)
    val trimmed = prefix.trimStart()
    val indent = prefix.length - trimmed.length

    // 只处理「本行只有缩进 + 一个 }」的情形，那才是块结束。
    if (trimmed != "}") return null
    val nextIndent = (indent - metrics.indentSize).coerceAtLeast(0)
    return copy(
        text = text.replaceRange(lineStart, lineStart + indent, " ".repeat(nextIndent)),
        selection = TextRange(caret - indent + nextIndent),
    )
}
