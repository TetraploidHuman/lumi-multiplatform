package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * 撤销／重做历史。
 *
 * 用「快照栈」而不是「逆操作」：编辑器每次改动都存一份完整文本，
 * 回退时直接换回去。文本只有几 KB，快照比维护逆操作简单得多，
 * 也不会因为某次改动漏记逆操作而错乱。
 *
 * 三条规则决定它是否好用：
 *
 * 1. **连续打字合并成一步**：否则撤销要按几十次才能退掉一句话；
 * 2. **撤销后新增改动会清空重做栈**：这是所有编辑器的约定；
 * 3. **栈有上限**：避免长时间编辑吃光内存。
 */
class UndoHistory(private val limit: Int = 200) {

    /** 一条记录：只有文本与光标，足够还原可见状态。 */
    private data class Snapshot(val text: String, val selection: TextRange)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    /** 上一次记录时的内容，用来判断这次改动是否只是「继续打字」。 */
    private var lastText: String = ""
    private var lastRecordAt: Long = 0

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** 重置为 [value] 的状态，清空两个栈；切换文件时调用。 */
    fun reset(value: TextFieldValue) {
        undoStack.clear()
        redoStack.clear()
        lastText = value.text
        lastRecordAt = 0
    }

    /**
     * 记录一次改动前的状态。
     *
     * [now] 由调用方传入当前时刻（毫秒），而不是在内部取时钟，
     * 这样测试可以精确控制「连续打字」与「间隔开的两步」。
     *
     * 判定规则：文本长度变化正好 ±1 且距上次记录不超过 [typingWindow] 毫秒，
     * 视为继续打字，不再压栈——否则每个字符都要撤销一次。
     *
     * 纯光标移动**不要调用这里**：文本域的 `onValueChange` 在只挪光标时也会触发，
     * 若一并压栈，撤销栈里就会混进「只挪了光标」的记录。调用方用
     * [TextFieldValue.text] 是否变化来判断即可。
     */
    fun record(before: TextFieldValue, now: Long, typingWindow: Long = 600) {
        val justTyped = kotlin.math.abs(before.text.length - lastText.length) == 1
        val soon = now - lastRecordAt <= typingWindow
        if (justTyped && soon && undoStack.isNotEmpty()) {
            // 继续打字：只更新时间戳，栈顶仍是这段话开始前的快照。
            lastRecordAt = now
            lastText = before.text
            return
        }

        undoStack.addLast(Snapshot(before.text, before.selection))
        while (undoStack.size > limit) undoStack.removeFirst()
        // 新的改动让「未来」失效。
        redoStack.clear()
        lastRecordAt = now
        lastText = before.text
    }

    /**
     * 撤销一步：把当前值压进重做栈，弹出一条旧快照。
     *
     * 返回的文本来自快照，光标则落在**这次改动开始的位置**：那里正是被撤掉内容
     * 原来的起点，用户接着能看见「刚刚消失的是什么」。若沿用快照里记录的光标，
     * 撤销会连带把光标挪回很久以前的位置，感觉像「跳了两次」。
     *
     * 没有可回退的历史时返回 null，调用方据此决定是否吞掉这次按键。
     */
    fun undo(current: TextFieldValue): TextFieldValue? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(Snapshot(current.text, current.selection))
        remember(previous)
        return TextFieldValue(previous.text, selection = TextRange(divergence(previous.text, current.text)))
    }

    /** 重做一步；光标落在改动起点，规则同 [undo]。 */
    fun redo(current: TextFieldValue): TextFieldValue? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(Snapshot(current.text, current.selection))
        remember(next)
        return TextFieldValue(next.text, selection = TextRange(divergence(next.text, current.text)))
    }

    /**
     * 两段文本第一个不同的位置。
     *
     * 撤销／重做时，这个位置就是「刚刚被改掉的那段」的起点，
     * 把光标放这里既不会乱跳，也正好对着变化处。
     */
    private fun divergence(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[i] == b[i]) i++
        return i
    }

    /** 撤销／重做之后，把「上一步」对齐到新状态，避免下次打字误判。 */
    private fun remember(snapshot: Snapshot) {
        lastText = snapshot.text
        lastRecordAt = 0
    }
}

/**
 * 一次查找命中：文本区间与它所在的匹配序号（从 0 开始）。
 */
data class FindMatch(val start: Int, val end: Int) {
    val range: TextRange get() = TextRange(start, end)
}

/** 查找的全部命中；[caseSensitive] 为 false 时忽略大小写。 */
fun findMatches(
    text: String,
    query: String,
    caseSensitive: Boolean = false,
): List<FindMatch> {
    if (query.isEmpty()) return emptyList()
    val haystack = if (caseSensitive) text else text.lowercase()
    val needle = if (caseSensitive) query else query.lowercase()
    if (needle.isEmpty()) return emptyList()

    return buildList {
        var index = haystack.indexOf(needle)
        while (index >= 0) {
            add(FindMatch(index, index + needle.length))
            // 从下一个字符继续，允许重叠但不允许原地打转。
            index = haystack.indexOf(needle, index + 1)
        }
    }
}

/**
 * 从 [caret] 开始找下一个命中，找不到就从头绕回。
 *
 * 编辑器里「查找下一个」必须是环形的，否则到了文件末尾看起来像失灵。
 */
fun nextMatch(matches: List<FindMatch>, caret: Int, forward: Boolean = true): FindMatch? {
    if (matches.isEmpty()) return null
    return if (forward) {
        matches.firstOrNull { it.start > caret } ?: matches.first()
    } else {
        matches.lastOrNull { it.start < caret } ?: matches.last()
    }
}

/** 把 [matches] 全部替换成 [replacement]，返回新文本。 */
fun replaceAll(text: String, matches: List<FindMatch>, replacement: String): String {
    if (matches.isEmpty()) return text
    val builder = StringBuilder(text.length)
    var cursor = 0
    matches.forEach { match ->
        builder.append(text, cursor, match.start)
        builder.append(replacement)
        cursor = match.end
    }
    builder.append(text, cursor, text.length)
    return builder.toString()
}
