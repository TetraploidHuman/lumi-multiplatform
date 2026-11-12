package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 一份布局快照：列数与「条目 key → 槽位」的映射。
 *
 * 原先分成 `prevColumns` 与 `prevSlots` 两个可变字段，两者必须同步更新，
 * 否则槽位与列数会来自不同时刻。合成一个值之后，它们不可能再不一致。
 */
private data class GridLayout(val columns: Int, val slots: Map<Any, Int>) {
    companion object {
        fun <T> of(items: List<T>, columns: Int, key: (T) -> Any) =
            GridLayout(columns, items.withIndex().associate { (index, item) -> key(item) to index })
    }
}

/**
 * WinRT 风格的重排网格：列数变化时，条目滑到新单元格而不是硬切。
 *
 * Windows 会把每个条目留在屏幕上滑到新单元格，眼睛因此能跟上重排过程。
 * Compose Multiplatform 没有可用的惰性网格槽位动画，惰性回收又会和位移动画
 * 打架，因此这里用普通 [Layout]：一屏至多几十个条目，全部布局成本很低，
 * 每个单元格还能保持稳定标识。
 *
 * 保留两份几何快照：
 * - [previous]：当前重排**之前**条目所在的位置；
 * - [current]：它们最终要到达的位置。
 *
 * 条目直接按**目标**槽位布局，再由一个共享动画把「上一槽位到零」的临时偏移
 * 驱动回零。上一份快照只在动画结束后才更新——提前替换会让偏移在第一帧就归零，
 * 这正是早先那版看起来像硬切的原因。
 *
 * 泛型化之后，文件图块与项目卡片共用同一套重排：两者只在单元格尺寸与内容上不同。
 *
 * @param items 要摆放的条目
 * @param key 条目的稳定标识；重排动画靠它认出「同一个条目移动了」
 * @param columns 由可用宽度算出的列数
 * @param cellWidth 单元格宽度
 * @param cellHeight 单元格高度
 * @param leading 第一列之前的左侧留白
 * @param gap 单元格之间的水平间距
 */
@Composable
fun <T> MetroReflowGrid(
    items: List<T>,
    key: (T) -> Any,
    columns: Int,
    cellWidth: Dp,
    cellHeight: Dp,
    modifier: Modifier = Modifier,
    leading: Dp = Metro.GridLeft,
    gap: Dp = Metro.TileGap,
    cellContent: @Composable (T) -> Unit,
) {
    val density = LocalDensity.current
    val cellWidthPx = with(density) { cellWidth.toPx() }
    val cellHeightPx = with(density) { cellHeight.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val leadingPx = with(density) { leading.toPx() }

    val safeColumns = columns.coerceAtLeast(1)
    // 记忆化，避免每次重组都重建映射。
    val current = remember(items, safeColumns) { GridLayout.of(items, safeColumns, key) }

    var previous by remember { mutableStateOf(current) }

    // 几何一变就以 0 创建动画对象，因此第一帧就带着偏移。
    // 若改从 LaunchedEffect 启动，会有一帧进度仍是 1f，
    // 条目就会先闪到目标位置再滑回来。
    val progress = remember(current) {
        Animatable(if (previous == current) 1f else 0f)
    }

    LaunchedEffect(current) {
        if (progress.value >= 1f) return@LaunchedEffect

        progress.animateTo(1f, tween(durationMillis = 300, easing = FastOutSlowInEasing))

        // 只在滑动结束后才更新快照，偏移因此全程非零。
        previous = current
    }

    // 每个条目的起始偏移，每次重排只算一次，而不是每帧都算。
    val offsets = remember(current, previous) {
        current.slots.mapValues { (itemKey, toIndex) ->
            val fromIndex = previous.slots[itemKey] ?: toIndex
            val dx = ((fromIndex % previous.columns) - (toIndex % current.columns)) * (cellWidthPx + gapPx)
            val dy = ((fromIndex / previous.columns) - (toIndex / current.columns)) * cellHeightPx
            dx to dy
        }
    }

    Box(modifier) {
        Layout(
            content = {
                items.forEach { item ->
                    val (dx, dy) = offsets[key(item)] ?: (0f to 0f)
                    Box(
                        // 在 graphicsLayer 里读取动画，整个滑动留在绘制阶段：
                        // 每帧不重组、不重新布局。
                        modifier = Modifier.graphicsLayer {
                            val k = 1f - progress.value
                            if (k > 0f && dx != 0f) translationX = dx * k
                            if (k > 0f && dy != 0f) translationY = dy * k
                        },
                    ) {
                        cellContent(item)
                    }
                }
            },
        ) { measurables, constraints ->
            val cellW = cellWidthPx.roundToInt()
            val placeables = measurables.map { it.measure(Constraints(maxWidth = cellW)) }
            val cellH = cellHeightPx.roundToInt()
            val rows = (placeables.size + safeColumns - 1) / safeColumns
            layout(constraints.maxWidth, rows * cellH) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.place(
                        x = (leadingPx + (index % safeColumns) * (cellW + gapPx)).roundToInt(),
                        y = (index / safeColumns) * cellH,
                    )
                }
            }
        }
    }
}
