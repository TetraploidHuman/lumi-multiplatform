package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiEditorMetrics
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.tappable

/** 代码区左侧内边距。 */
private val CodePaddingStart = 12.dp

/** 代码区右侧内边距，留出光标行尾的余量。 */
private val CodePaddingEnd = 32.dp

/** 代码区顶部内边距；行号 Canvas 与文本域必须用同一个值。 */
private val CodePaddingTop = 10.dp

/** 折叠标记的点击区域边长。 */
private val FoldMarkerSize = 14.dp

/**
 * 光标宽度。
 *
 * 系统光标只有字形那么宽（等宽字体下约 1.5px），在深色代码底上很难一眼找到。
 * 这里自己画一根 3dp 的竖条：明显比字形宽，又不会粗到遮住相邻字符。
 * 视觉上接近 VS Code 的「line-thick」，比默认的 line 更容易找到。
 */
/**
 * 字形宽度取不到时的光标回退宽度。
 *
 * 正常情况下光标宽度等于一个字符的实测宽度（见 [drawCaret]）；
 * 只有字体尚未加载、`charWidthPx` 还是 0 的那些帧才会用到这个值。
 */
private val CaretWidth = 6.dp

/**
 * 光标停止移动多久后开始闪烁。
 *
 * 与平台默认节奏接近：500ms 足够让用户看清「光标停在这里了」，
 * 又不会让打字过程中一直看到闪烁。
 */
private const val BlinkDelay = 500L

/**
 * 可编辑的代码区：左侧行号槽 + 右侧真正的文本输入。
 *
 * 排版上有三条硬性约束，都来自踩过的坑（参考 LumiCode 编辑器的结论）：
 *
 * 1. **行号与代码共用同一档 `mono` 样式**。字号或行高不同，基线就差一两个像素，
 *    整列看起来「每行都偏了一点」。
 * 2. **行高从文本布局里实测**（[TextLayoutResult.getLineTop] 的差值），
 *    而不是用字号推算——字体自身的 ascent/descent 只有布局知道。
 * 3. **选中行高亮的位置跟着实测行高走**，并用 [Animatable] 平滑移动：
 *    换行时高亮条滑过去，而不是瞬间跳。
 *
 * 编辑能力（括号配对、撤销、补全）全部由同目录下的纯函数实现，
 * 这里只负责把它们接到按键与文本变化上。
 *
 * @param onCursorChange 每次光标移动都上报当前位置的行列（都从 1 开始）
 */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    rules: LumiSyntaxRules = LumiKeywordsRules,
    metrics: LumiEditorMetrics = LocalLumiEditorMetrics.current,
    /** 查找命中（原文坐标）；由查找栏提供，用于在文本里标出全部命中。 */
    findMatches: List<FindMatch> = emptyList(),
    /** 当前选中的那一处命中的下标；越界表示没有。 */
    currentMatch: Int = -1,
    /**
     * 是否让长行自动折行。
     *
     * 打开后文本域按可用宽度换行，不再横向滚动；行号槽与当前行高亮随之改为
     * 按**布局行**定位（一个源码行可能占多条布局行）。
     */
    softWrap: Boolean = false,
    onCursorChange: (line: Int, column: Int) -> Unit = { _, _ -> },
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val dimens = LocalLumiDimens.current
    val density = LocalDensity.current

    val textStyle = typography.mono
    val lines = remember(value.text) { value.text.split('\n') }
    val lineCount = lines.size

    // 首帧的估值，随后由 onTextLayout 换成实测值。
    var lineHeightPx by remember { mutableFloatStateOf(with(density) { 20.dp.toPx() }) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    /**
     * 第 [line]（0 基）行的顶部坐标。
     *
     * 这是行号、高亮条与代码行共用的**唯一**纵向事实来源：
     * 布局就绪时直接问它，未就绪时按行高推算。
     */
    fun lineTop(line: Int): Float =
        layout?.takeIf { it.lineCount > 0 }
            ?.let { it.getLineTop(line.coerceIn(0, it.lineCount - 1)) }
            ?: (line * lineHeightPx)

    // 光标行（从 1 开始）：数一遍光标之前有几个换行。
    val caretLine = remember(value.selection, value.text) {
        value.text.take(value.selection.end.coerceIn(0, value.text.length)).count { it == '\n' } + 1
    }
    val caret = value.selection.end.coerceIn(0, value.text.length)

    // 折叠：可折叠的块，以及哪些已折叠。
    // 折叠只改「怎么显示」，不改文档本身，因此光标偏移仍然对原文有效。
    val foldRegions = remember(value.text, rules) { findFoldRegions(value.text, rules) }
    var foldedRegions by remember { mutableStateOf<Set<Int>>(emptySet()) }

    /**
     * 送进文本域的那份「显示文本」以及它的偏移映射。
     *
     * 关键点：行号槽必须按**这一份**文本的行来定位。之前它自己按「源码行」推算，
     * 而折叠把 `startLine+1..endLine` 压成一行、渲染又只压到 `endLine-1`，
     * 两套算法差一行，折叠之后行号就整体上移并堆到最后一行上。
     * 现在两边共用同一个 [LumiCodeTransformation]，换算结果必然一致。
     */
    val transformation = remember(rules, colors, foldRegions, foldedRegions, findMatches, currentMatch) {
        LumiCodeTransformation(
            rules = rules,
            colors = colors,
            foldRegions = foldRegions,
            folded = foldedRegions,
            matches = findMatches,
            currentMatch = currentMatch,
        )
    }

    /** 折叠后的显示文本；行号槽与折叠标记都按它的行定位。 */
    val displayText = remember(value.text, transformation) {
        transformation.filter(AnnotatedString(value.text)).text.text
    }

    /** 显示文本每一行的起始偏移。 */
    val displayLineStarts = remember(displayText) {
        buildList {
            add(0)
            displayText.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
        }
    }

    /** 显示行数。 */
    val displayLineCount = displayLineStarts.size

    /** 显示文本的偏移映射；[transformation] 已经产出一份，避免各处重复计算。 */
    val displayMapping: OffsetMapping = remember(transformation, value.text) {
        transformation.filter(AnnotatedString(value.text)).offsetMapping
    }

    /**
     * 每个显示行对应的源码行号（0 基），用于行号槽的标签。
     *
     * 由 [displayMapping] 反查：显示行首 → 原文偏移 → 原文行号。
     * 折叠块的那一行会映射回块的起始行，正是用户期望看到的编号。
     */
    val displayLineSources = remember(displayLineStarts, displayMapping, value.text) {
        val sourceStarts = buildList {
            add(0)
            value.text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) }
        }
        displayLineStarts.map { start ->
            val original = displayMapping.transformedToOriginal(start).coerceIn(0, value.text.length)
            sourceStarts.indexOfLast { it <= original }.coerceAtLeast(0)
        }
    }

    // 光标所在行（0 基源码行）换算到显示行：折叠之后两者不再是同一个数。
    val caretDisplayLine = remember(caretLine, displayMapping, displayLineStarts) {
        val caretOffset = value.selection.end.coerceIn(0, value.text.length)
        val displayOffset = displayMapping.originalToTransformed(caretOffset)
        displayLineStarts.indexOfLast { it <= displayOffset }.coerceAtLeast(0)
    }

    /**
     * 与 [displayText] 对应的布局结果。
     *
     * 折叠切换的**那一帧**里，`displayText` 已经变了，但文本域还没重新排版，
     * `layout` 仍是旧文本的。拿旧布局算行位置会让行号先跳到旧位置、下一帧再跳回来，
     * 看起来就是「折叠时数字抖一下」。这里显式校验两者是否一致，
     * 不一致就当作「还没有布局」，退回按行高推算——那一帧的位置因此本来就是对的。
     */
    val currentLayout: TextLayoutResult? = layout?.takeIf {
        it.layoutInput.text.text == displayText
    }

    /**
     * 每个显示行的顶部像素。
     *
     * 不折行时**只用「行号 × 实测行高」**：等宽字体每行等高，这个值与布局的
     * `getLineTop(n)` 在数值上完全相等，但它的好处是与布局是否刷新无关——
     * 折叠切换的那一帧里 `displayText` 已变而布局还是旧的，若此时混用布局值，
     * 行号会先按旧布局落位、下一帧再挪回来，看起来就是「数字轻轻抖一下」。
     *
     * 折行时一个显示行会展开成多条布局行，只能问布局；此时用 [currentLayout]，
     * 它已校验过与当前文本一致，不一致就退回推算值（只影响过渡的那一帧）。
     */
    val linePositions: List<Float> = remember(displayLineStarts, currentLayout, softWrap, lineHeightPx) {
        val result = currentLayout
        displayLineStarts.mapIndexed { displayLine, start ->
            if (!softWrap || result == null) {
                displayLine * lineHeightPx
            } else {
                val layoutLine = result.lineOfOffset(start, displayLine)
                result.getLineTop(layoutLine)
            }
        }
    }

    /** 每个可折叠块起始行的显示行位置；折叠三角与它的点击层都用这一份。 */
    val foldDisplayLines = remember(foldRegions, displayMapping, displayLineStarts) {
        foldRegions.map { region ->
            val start = sourceLineStart(value.text, region.startLine)
            val display = displayMapping.originalToTransformed(start)
            displayLineStarts.indexOfLast { it <= display }.coerceAtLeast(0)
        }
    }

    /** 显示行的顶部像素；越界时夹到最后一条。 */
    fun topOfDisplayLine(displayLine: Int): Float =
        linePositions.getOrNull(displayLine)
            ?: linePositions.lastOrNull()
            ?: 0f

    /**
     * 视口内某个纵向位置落在哪一显示行。
     *
     * 用于「点击空白处把光标放过去」：把点击的 y 减去顶部内边距与滚动偏移，
     * 再与每一行的真实顶部像素比较（[linePositions] 已含折行与折叠的结果）。
     */
    fun displayLineAt(y: Float, scrollY: Float, padTopPx: Float): Int {
        if (linePositions.isEmpty()) return 0
        val contentY = y + scrollY - padTopPx
        // 找最后一个顶部不超过 contentY 的显示行。
        var result = 0
        for (i in linePositions.indices) {
            if (linePositions[i] <= contentY) result = i else break
        }
        return result.coerceIn(0, displayLineSources.lastIndex.coerceAtLeast(0))
    }

    val gutterDigits = lineCount.toString().length.coerceAtLeast(2)
    val gutterWidth: Dp = (dimens.gutterWidth + (gutterDigits - 2) * 8).dp

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    // 文本域的交互源：既供点击层使用，也用来跟踪「编辑器是否有焦点」——
    // 失焦时光标画淡一点，可见但不抢眼睛（见 [drawCaret]）。
    val codeInteraction = remember { MutableInteractionSource() }
    val isFocused by codeInteraction.collectIsFocusedAsState()

    /**
     * 光标闪烁。
     *
     * 系统光标被隐藏后（它只有一像素宽，见 [drawCaret]），闪烁得自己来。
     * 规则与主流编辑器一致：
     *
     * - **光标位置或文本一变，就立刻恢复常亮**，并从那一刻重新计时——
     *   否则用户按方向键时，光标正好处在「灭」的那半秒，会以为移动没生效；
     * - 停手 [BlinkDelay] 毫秒后开始闪烁，一秒钟一个循环、各占一半；
     * - 失焦时常亮但画得淡（见 [drawCaret]）。
     */
    val caretBlink = remember { Animatable(1f) }
    LaunchedEffect(isFocused, value.selection, value.text) {
        // 任何移动／输入都先把光标点亮，再重新等待。
        caretBlink.snapTo(1f)
        if (!isFocused) return@LaunchedEffect
        delay(BlinkDelay)
        caretBlink.animateTo(
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 1000
                    1f at 0
                    1f at 499
                    0f at 500
                    0f at 999
                },
            ),
        )
    }

    // `drawBehind` 读取的必须是 Compose 状态，否则动画帧不会触发重绘；
    // `Animatable.value` 本身是快照状态，转成 `State` 反而多一层。
    val caretAlpha = caretBlink.value

    // 高亮条的动画位置。
    //
    // 只在「起点和终点都落在当前视口里」时才滑动：那种情况下用户能看见这条
    // 底纹从旧行移到新行，动画提供了位置信息。要跳到视口之外时，整个滑动过程
    // 都在屏幕外，看不见任何中间状态，动画既没有信息量又只是让人多等一下，
    // 所以直接瞬移。视口高度在下面由 BoxWithConstraints 量出后回落。
    val highlightTop = remember { Animatable(0f) }
    var highlightHeight by remember { mutableFloatStateOf(lineHeightPx) }
    // 视口高度（像素）：0 表示还没量到，此时不做动画，避免首帧就开始滑。
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(currentLayout, caretDisplayLine, lineHeightPx, viewportHeightPx) {
        val target = topOfDisplayLine(caretDisplayLine)
        highlightHeight = lineHeightPx
        val from = highlightTop.value
        if (viewportHeightPx <= 0f) {
            highlightTop.snapTo(target)
            return@LaunchedEffect
        }
        // 换算到视口坐标：只有两端都在可见范围内才值得做动画。
        val scroll = verticalScrollState.value.toFloat()
        val visibleTop = scroll
        val visibleBottom = scroll + viewportHeightPx
        val fromVisible = from + lineHeightPx > visibleTop && from < visibleBottom
        val toVisible = target + lineHeightPx > visibleTop && target < visibleBottom
        if (fromVisible && toVisible) {
            // 90ms：比一帧的视觉停留还短一点，滑动只是一条极短的过渡，
            // 不会有「等它滑过去」的感觉。
            highlightTop.animateTo(target, tween(90, easing = FastOutSlowInEasing))
        } else {
            highlightTop.snapTo(target)
        }
    }

    // 行号不用组合式文本排版，而是在 Canvas 上逐行 drawText：
    // 纵向坐标直接取自 lineTop()，与代码行共用同一份几何数据。
    val gutterMeasurer = rememberTextMeasurer()

    // 单个字符的宽度，用于把「列」换算成像素（右边距参考线）。
    // 等宽字体里所有 ASCII 字符同宽，因此量一个即可。
    val charWidthPx: Float = remember(textStyle) {
        gutterMeasurer.measure(AnnotatedString("M"), textStyle).size.width.toFloat()
    }

    // 撤销历史随文本一起存在组合里：切换文件时 remember 的 key 变化，历史自动重置。
    val history = remember { UndoHistory() }

    // 自动补全的候选与当前前缀。
    var completions by remember { mutableStateOf<List<String>>(emptyList()) }
    var completionPrefix by remember { mutableStateOf("") }

    // 光标处成对的括号，供高亮绘制；两处都必须画出来才看得出配对关系。
    val bracketMatch = remember(value.text, caret, rules) {
        matchingBrackets(value.text, caret, rules)
    }

    /**
     * 在文本域自身的绘制层里画括号高亮。
     *
     * 坐标取自文本布局的字符矩形，与字形同源；这里又画在同一层，
     * 因此 padding 与滚动偏移都不需要手动扣。
     */
    fun DrawScope.drawBracketHighlights() {
        val match = bracketMatch ?: return
        val result = layout ?: return
        match.toList().forEach { index ->
            if (index !in 0 until result.layoutInput.text.length) return@forEach
            val box = runCatching { result.getBoundingBox(index) }.getOrNull() ?: return@forEach
            drawRect(
                color = colors.accent.copy(alpha = 0.22f),
                topLeft = box.topLeft,
                size = box.size,
            )
        }
    }

    /**
     * 方块光标，宽度恰好一个字符。
     *
     * 这就是终端里的方块光标：宽度取自实测字宽（[charWidthPx]，等宽字体下所有
     * ASCII 字符同宽），高度取自当前行的矩形，因此它精确占据「下一个字符」的位置。
     *
     * 方块是实心的，光标亮着时盖住的那一格里看不到字——与终端一致。
     * 不再尝试「重绘字形做反向」，那种做法靠两次绘制叠加，亚像素偏移会让笔画显得发粗。
     *
     * 系统光标由 [cursorBrush] 设为透明从而隐藏，否则会与方块重叠。
     */
    fun DrawScope.drawCaret() {
        val result = layout ?: return
        val end = value.selection.end.coerceIn(0, result.layoutInput.text.length)
        val cursor = runCatching { result.getCursorRect(end) }.getOrNull() ?: return
        // 失焦时只留一根静态淡条；有焦点时按 [caretBlink] 闪烁。
        val alpha = if (isFocused) caretAlpha else 0.35f
        if (alpha <= 0.01f) return
        // 宽度用一个字符的实测宽度；字形宽度取不到时退回 [CaretWidth]，
        // 避免在字体尚未加载时方块变成 0 宽。
        val width = if (charWidthPx > 0f) charWidthPx else CaretWidth.toPx()
        drawRect(
            color = colors.caret.copy(alpha = alpha),
            topLeft = Offset(cursor.left, cursor.top),
            size = Size(width, cursor.height),
        )
    }


    /** 统一的上报出口：内容与光标位置每次变化都走这里。 */
    fun emit(updated: TextFieldValue) {
        onValueChange(updated)
        val before = updated.text.take(updated.selection.end.coerceIn(0, updated.text.length))
        onCursorChange(
            before.count { it == '\n' } + 1,
            before.length - before.lastIndexOf('\n'),
        )
    }

    /** 依据光标前的单词更新补全候选。 */
    fun updateCompletions(current: TextFieldValue) {
        if (!current.selection.collapsed) {
            completions = emptyList()
            return
        }
        val at = current.selection.end.coerceIn(0, current.text.length)
        val wordStart = wordStartAt(current.text, at)
        val prefix = current.text.substring(wordStart, at)
        // 至少两个字符才提示，否则打字途中会一直弹窗。
        if (prefix.length < 2 || !prefix.first().isLetter()) {
            completions = emptyList()
            return
        }
        completionPrefix = prefix
        completions = completionCandidates(current.text, LumiKeywords, prefix)
    }

    /**
     * 文本变化的统一入口：先记历史，再处理括号配对，最后交给调用方。
     *
     * 配对必须在这一层做：文本域的 `onValueChange` 是唯一能拦住「刚插入一个字符」
     * 的时机，等文本已经进到状态里就分辨不出用户想输入的是左括号还是右括号。
     */
    fun handleTextChange(updated: TextFieldValue) {
        // 只有文本真的变了才记历史。`onValueChange` 在纯光标移动时也会触发，
        // 若照记不误，Ctrl+Z 会先「撤销」几次光标移动，用户会觉得撤销失灵。
        if (updated.text != value.text) {
            history.record(value, now = currentMillis())
        }

        val next = when {
            // 删掉一个字符，且删的是自动补全的左半边 → 连右半边一起删。
            isSingleDeletion(value.text, updated.text) -> {
                val base = value.copy(selection = TextRange(value.selection.min))
                // 先看是不是在退缩进：行首全是空白时一次退回上一个制表位，
                // 与 Tab 的「前进到下一个制表位」对称。
                // 不命中再走普通删除（含括号配对）。
                base.deleteIndent(metrics)
                    ?: base.backspaceBracketPair(rules)
                    ?: updated
            }

            // 输入了左括号 → 自动补上右半边。
            else -> {
                val inserted = singleInsertedChar(value.text, updated.text)
                val base = inserted?.let {
                    val at = firstDifference(value.text, updated.text)
                    value.copy(selection = TextRange(at))
                }
                base?.autoCloseBracket(inserted, rules) ?: updated
            }
        }

        // 每次改动都重新算候选：前缀变了就要换列表。
        updateCompletions(next)
        emit(next)
    }

    /** 采纳第 [index] 个候选，光标落到词尾。 */
    fun acceptCompletion(index: Int) {
        val candidate = completions.getOrNull(index) ?: return
        history.record(value, now = currentMillis())
        emit(value.applyCompletion(candidate, completionPrefix.length))
        completions = emptyList()
    }

    /** Tab / Shift+Tab / 回车 / 撤销 / 补全：按 IDEA 的规则改写文本。 */
    fun handleKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false

        val ctrlOrCmd = event.isCtrlPressed || event.isMetaPressed
        return when {
            // 补全列表开着时，上下键选、回车或 Tab 采纳、Esc 关掉。
            completions.isNotEmpty() && event.key == Key.Escape -> {
                completions = emptyList()
                true
            }

            // Ctrl/Cmd+Z 撤销，Ctrl/Cmd+Shift+Z 重做。
            ctrlOrCmd && event.key == Key.Z && event.isShiftPressed -> {
                history.redo(value)?.let(::emit)
                completions = emptyList()
                true
            }

            ctrlOrCmd && event.key == Key.Z -> {
                history.undo(value)?.let(::emit)
                completions = emptyList()
                true
            }

            event.key == Key.Tab && event.isShiftPressed -> {
                emit(value.unindent(metrics))
                completions = emptyList()
                true
            }

            event.key == Key.Tab -> {
                // 补全列表开着时 Tab 也用来采纳：这是打字流里最顺手的位置。
                if (completions.isNotEmpty()) acceptCompletion(0) else emit(value.insertTab(metrics))
                true
            }

            event.key == Key.Enter && !ctrlOrCmd -> {
                if (completions.isNotEmpty()) {
                    acceptCompletion(0)
                } else {
                    // 先按 IDEA 的智能缩进换行，再处理「右括号回到父级缩进」。
                    val withNewline = value.newlineWithIndent(metrics)
                    emit(withNewline.dedentCloser(metrics) ?: withNewline)
                }
                true
            }

            // Alt+Shift+A：在选区每一行的行尾各放一个光标（列编辑）。
            // 这等于「多光标」，但借用的是文本域已经支持的矩形选区。
            event.isAltPressed && event.isShiftPressed && event.key == Key.A -> {
                val text = value.text
                // 把选区扩到各行行尾：之后打字就会同时写到每一行。
                val offsets = caretOffsetsForSelectedLines(text, value.selection)
                if (offsets.isNotEmpty()) {
                    emit(value.copy(selection = TextRange(offsets.first(), offsets.last())))
                }
                true
            }

            else -> false
        }
    }

    Row(modifier.fillMaxSize().background(colors.editorBackground)) {
        // 行号槽：固定在左侧，不参与滚动；绘制时手动减去纵向滚动偏移。
        // 不与文本域共享滚动容器，坐标系只有一层，绝不会叠加错位。
        Box(Modifier.width(gutterWidth).fillMaxHeight().background(colors.gutterBackground)) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val padEnd = 10.dp.toPx()
                val padTop = CodePaddingTop.toPx()
                val scrollY = verticalScrollState.value.toFloat()
                val viewportHeight = size.height
                val measurer = gutterMeasurer
                // 按**显示行**遍历：行数由折叠后的文本决定，标签取对应的源码行号。
                displayLineSources.forEachIndexed { displayLine, sourceLine ->
                    val top = padTop + topOfDisplayLine(displayLine) - scrollY
                    // 只画落在视口里的行，长文件里省下大量无效绘制。
                    if (top > viewportHeight || top + lineHeightPx < 0f) return@forEachIndexed
                    val label = measurer.measure(
                        AnnotatedString((sourceLine + 1).toString()),
                        textStyle.copy(
                            // 当前行用强调色，其余用弱化的三级文字色。
                            color = if (displayLine == caretDisplayLine) colors.accent else colors.textTertiary,
                        ),
                    )
                    drawText(
                        textLayoutResult = label,
                        topLeft = Offset(size.width - padEnd - label.size.width, top),
                    )
                }

                // 折叠标记：可折叠块的起始行左侧画一个小三角，
                // 折起朝右、展开朝下——与 IDE 的语汇一致。
                // 起始行同样要换算成显示行，否则折叠之后三角会跑到别处。
                val markerLeft = 3.dp.toPx()
                foldRegions.forEachIndexed { index, region ->
                    val displayLine = foldDisplayLines.getOrElse(index) { 0 }
                    val top = padTop + topOfDisplayLine(displayLine) - scrollY
                    if (top > viewportHeight || top + lineHeightPx < 0f) return@forEachIndexed
                    val centerY = top + lineHeightPx / 2f
                    val half = FoldMarkerSize.toPx() / 2.6f
                    val isFolded = index in foldedRegions
                    val path = androidx.compose.ui.graphics.Path().apply {
                        if (isFolded) {
                            // 折起：朝右的三角。
                            moveTo(markerLeft, centerY - half)
                            lineTo(markerLeft + half * 1.5f, centerY)
                            lineTo(markerLeft, centerY + half)
                        } else {
                            // 展开：朝下的三角。
                            moveTo(markerLeft, centerY - half * 0.8f)
                            lineTo(markerLeft + half * 1.6f, centerY - half * 0.8f)
                            lineTo(markerLeft + half * 0.8f, centerY + half)
                        }
                        close()
                    }
                    drawPath(path, color = colors.textTertiary)
                }
            }

            // 透明点击层：按折叠块的起始行切成一条条命中区，
            // 这样点三角就能折／展，而不会误触行号。
            foldRegions.forEachIndexed { index, region ->
                val displayLine = foldDisplayLines.getOrElse(index) { 0 }
                val topDp = with(density) { (CodePaddingTop.toPx() + topOfDisplayLine(displayLine) - verticalScrollState.value).toDp() }
                Box(
                    Modifier
                        .offset(y = topDp)
                        .width(gutterWidth)
                        .height(with(density) { lineHeightPx.toDp() })
                        .clickable(
                            indication = null,
                            interactionSource = codeInteraction,
                        ) {
                            foldedRegions = if (index in foldedRegions) {
                                foldedRegions - index
                            } else {
                                foldedRegions + index
                            }
                        },
                )
            }
        }

        // 文本区：视口 + 可滚动的内容。选中行底色与右边距参考线画在**视口**层
        // （不参与滚动），宽度天然等于视口宽度，不会退化成最长一行的宽度。
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            // 视口宽度：横向滚动容器里的文本域至少要有这么宽，右边空白才可点。
            val viewportWidth = maxWidth
            // 视口高度：高亮条据此判断「要不要滑动」——两端都可见才做动画。
            SideEffect { viewportHeightPx = with(density) { maxHeight.toPx() } }

            // 点击空白处：文本域只覆盖到文本内容为止，最长一行右侧、以及文本
            // 下方的空白都不属于它的命中区。点这些地方应该和 IDE 一样——
            // 把光标放到「所点那一行的末尾」，而不是毫无反应。
            // 这一层铺满整个视口、位于文本域**下方**，因此不会挡住正常的文本点击。
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(value.text, foldedRegions, softWrap, charWidthPx) {
                        detectTapGestures { offset ->
                            // 点在哪一行：把纵向位置换算成显示行，再换回原文行。
                            val displayLine = displayLineAt(
                                y = offset.y,
                                scrollY = verticalScrollState.value.toFloat(),
                                padTopPx = CodePaddingTop.toPx(),
                            )
                            val sourceLine = displayLineSources.getOrNull(displayLine)
                                ?: displayLineSources.lastOrNull()
                                ?: 0
                            val end = sourceLineEndOffset(value.text, sourceLine)
                            onValueChange(value.copy(selection = TextRange(end)))
                        }
                    },
            )

            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    color = colors.currentLine,
                    topLeft = Offset(
                        0f,
                        CodePaddingTop.toPx() + highlightTop.value - verticalScrollState.value,
                    ),
                    size = Size(size.width, highlightHeight),
                )
                // 右边距参考线：IDEA 默认在 120 列处提示折行。
                // 位置由「一个字符的宽度 × 列数」算出，因此与代码字形严格同步。
                // 折行打开后「超出 120 列」不再发生，参考线也就没有意义。
                val charWidth = charWidthPx
                if (charWidth > 0f && !softWrap) {
                    val x = CodePaddingStart.toPx() + charWidth * metrics.rightMargin -
                        horizontalScrollState.value
                    if (x >= 0f && x <= size.width) {
                        drawLine(
                            color = colors.textTertiary.copy(alpha = 0.4f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = dimens.hairline.toFloat(),
                        )
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScrollState)
                    // 折行时不能套横向滚动：横向滚动给的是无界宽度，
                    // 文本永远排不满一行，折行因此永远触发不了。
                    .then(
                        if (softWrap) Modifier
                        else Modifier.horizontalScroll(horizontalScrollState),
                    ),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = ::handleTextChange,
                    textStyle = textStyle.copy(color = colors.syntax.plain),
                    // 系统光标设为透明：它只有字形那么宽，几乎看不见。
                    // 真正的光标由 [drawCaret] 画在绘制层里，位置与它同源。
                    cursorBrush = SolidColor(Color.Transparent),
                    interactionSource = codeInteraction,
                    visualTransformation = LumiCodeTransformation(
                        rules = rules,
                        colors = colors,
                        foldRegions = foldRegions,
                        folded = foldedRegions,
                        matches = findMatches,
                        currentMatch = currentMatch,
                    ),
                    onTextLayout = { result: TextLayoutResult ->
                        layout = result
                        // 实测行高：第二行与第一行的顶部之差就是真实行距。
                        val measured = when {
                            result.lineCount >= 2 -> result.getLineTop(1) - result.getLineTop(0)
                            result.lineCount == 1 -> result.getLineBottom(0) - result.getLineTop(0)
                            else -> 0f
                        }
                        // 亚像素差异必须忽略。折叠会改变行数，布局每次重排给出的行高
                        // 会有浮点级的细微不同；一旦写回 lineHeightPx，所有行号的位置都会
                        // 跟着变一点点，看起来就是「折叠时数字轻轻抖一下」。
                        // 这里只在差异超过半个像素时才更新，并把结果量化到 1/4 像素，
                        // 让同一字体下的取值稳定在同一个数上。
                        if (measured > 1f && abs(measured - lineHeightPx) > 0.5f) {
                            lineHeightPx = kotlin.math.round(measured * 4f) / 4f
                        }
                    },
                    modifier = Modifier
                        // 横向滚动容器给的是无界宽度，`fillMaxWidth()` 在这里会退化成
                        // 「内容固有宽度」：最长一行右边的空白因此不属于文本域，
                        // 点上去既不放光标也不聚焦。显式要求不小于视口宽度才对。
                        // 折行时容器宽度就是视口宽度，`fillMaxWidth` 直接铺满即可。
                        .then(
                            if (softWrap) Modifier.fillMaxWidth()
                            else Modifier.widthIn(min = viewportWidth),
                        )
                        // 缩进、撤销、补全都在这一层拦截：文本域的默认行为
                        // 会把 Tab 当焦点切换键，回车也只插入裸换行。
                        .onPreviewKeyEvent { event -> handleKey(event) }
                        .padding(
                            start = CodePaddingStart,
                            top = CodePaddingTop,
                            end = CodePaddingEnd,
                        )
                        // 括号高亮必须排在 padding **之后**：这样绘制层的原点就是文本
                        // 起点，与 `getBoundingBox` 给出的坐标同源，不需要手动扣 padding。
                        // 放在 padding 之前，绘制层包含 padding 区域，高亮就会整体偏左上。
                        .drawBehind {
                            drawBracketHighlights()
                            drawCaret()
                        },
                )
            }

            // 补全弹窗：贴着光标下方，列出候选。
            if (completions.isNotEmpty()) {
                CompletionPopup(
                    candidates = completions,
                    caretRect = layout?.let { result ->
                        runCatching {
                            result.getCursorRect(
                                value.selection.end.coerceIn(0, result.layoutInput.text.length),
                            )
                        }.getOrNull()
                    },
                    onPick = ::acceptCompletion,
                )
            }
        }
    }
}

/** 光标前那个单词的起点；光标停在非标识符字符上时返回光标位置。 */
private fun wordStartAt(text: String, caret: Int): Int {
    var i = caret
    while (i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '_')) i--
    return i
}

/** 两次文本之间第一个不同的位置。 */
private fun firstDifference(before: String, after: String): Int {
    var i = 0
    val limit = minOf(before.length, after.length)
    while (i < limit && before[i] == after[i]) i++
    return i
}

/** 这次变化是否只是插入了一个字符；是则返回它。 */
private fun singleInsertedChar(before: String, after: String): Char? {
    if (after.length != before.length + 1) return null
    val at = firstDifference(before, after)
    if (at !in after.indices) return null
    // 确认后面完全一致，避免把「替换」误判成「插入」。
    if (!after.regionMatches(at + 1, before, at, before.length - at)) return null
    return after[at]
}

/** 这次变化是否只是删除了一个字符。 */
private fun isSingleDeletion(before: String, after: String): Boolean =
    before.length == after.length + 1 && singleInsertedChar(after, before) != null

/** 当前时刻（毫秒），供撤销历史判断「是否在连续打字」。 */
private fun currentMillis(): Long = kotlin.time.TimeSource.Monotonic.markNow().elapsedNow().inWholeMilliseconds

/** 补全候选列表：贴在光标下方，点击采纳。 */
@Composable
private fun CompletionPopup(
    candidates: List<String>,
    caretRect: androidx.compose.ui.geometry.Rect?,
    onPick: (Int) -> Unit,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val density = LocalDensity.current

    // 布局还没就绪时贴在左上角，避免弹窗乱跳。
    val anchor = caretRect ?: return
    val offsetX = with(density) { anchor.left.toDp() } + CodePaddingStart
    val offsetY = with(density) { anchor.bottom.toDp() } + CodePaddingTop

    Column(
        Modifier
            .offset(x = offsetX, y = offsetY)
            .width(180.dp)
            .background(colors.surface)
            .padding(vertical = 4.dp),
    ) {
        candidates.take(6).forEachIndexed { index, candidate ->
            val interaction = rememberInteractionState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .tappable(interaction, colors.selection) { onPick(index) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = candidate,
                    style = typography.monoSmall.copy(color = colors.textPrimary),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 取出与 [start] 起、长 [length] 的这一行相交的区间，并把偏移换算成行内偏移。
 */
private fun List<LumiTokenSpan>.clippedTo(start: Int, length: Int): List<LumiTokenSpan> {
    val end = start + length
    return filter { it.start < end && it.end > start }
        .map {
            it.copy(
                start = (it.start - start).coerceAtLeast(0),
                end = (it.end - start).coerceAtMost(length),
            )
        }
}

/**
 * 源码行首偏移 → 它在文本布局里的行号。
 *
 * 这是「折行」能成立的关键：一个源码行可能被排成多条布局行，也可能因为折叠
 * 与其他行合并到同一条。行号槽不能再用「源码行号」当布局行号，
 * 必须问布局「这个偏移落在第几行」。
 *
 * [fallback] 在首帧（还没排版）时使用，此时折行与折叠都还没生效。
 */
fun TextLayoutResult.lineOfOffset(offset: Int, fallback: Int): Int {
    val clamped = offset.coerceIn(0, layoutInput.text.length)
    return runCatching { getLineForOffset(clamped) }.getOrDefault(fallback)
}

/** 第 [line]（0 基）个源码行的起始偏移。 */
private fun sourceLineStart(text: String, line: Int): Int {
    var at = 0
    var remaining = line
    while (remaining > 0) {
        val next = text.indexOf('\n', at)
        if (next < 0) return text.length
        at = next + 1
        remaining--
    }
    return at
}

/** 第 [line]（0 基）个源码行的**末尾**偏移（不含换行符）。 */
private fun sourceLineEndOffset(text: String, line: Int): Int {
    val start = sourceLineStart(text, line)
    val next = text.indexOf('\n', start)
    return if (next < 0) text.length else next
}
