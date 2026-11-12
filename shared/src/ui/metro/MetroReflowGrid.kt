package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
 * 一份布局快照：列数与「图块名 → 槽位」的映射。
 *
 * 原先分成 `prevColumns` 与 `prevSlots` 两个可变字段，两者必须同步更新，
 * 否则槽位与列数会来自不同时刻。合成一个值之后，它们不可能再不一致。
 */
private data class GridLayout(val columns: Int, val slots: Map<String, Int>) {
    companion object {
        fun of(tiles: List<MetroTile>, columns: Int) =
            GridLayout(columns, tiles.withIndex().associate { (index, tile) -> tile.name to index })
    }
}

/**
 * WinRT 风格的重排图块网格。
 *
 * 简单的 `chunked(columns)` 布局在列数变化时会硬切，观感生硬。
 * Windows 会把每个图块留在屏幕上滑到新单元格，眼睛因此能跟上重排过程。
 *
 * Compose Multiplatform 没有可用的惰性网格槽位动画，惰性回收又会和位移动画
 * 打架，因此这里用普通 [Layout]：一个文件夹至多几十个图块，全部布局成本很低，
 * 每个单元格还能保持稳定标识。
 *
 * 保留两份几何快照：
 * - [previous]：当前重排**之前**图块所在的位置；
 * - [current]：它们最终要到达的位置。
 *
 * 图块直接按**目标**槽位布局，再由一个共享动画把「上一槽位到零」的临时偏移
 * 驱动回零。上一份快照只在动画结束后才更新——提前替换会让偏移在第一帧就归零，
 * 这正是早先那版看起来像硬切的原因。
 *
 * @param columns 由可用宽度算出的列数
 * @param leading 第一列之前的左侧留白
 * @param gap 单元格之间的水平间距；单元格本身宽 [Metro.TileWidth]
 */
@Composable
fun MetroReflowGrid(
    tiles: List<MetroTile>,
    columns: Int,
    modifier: Modifier = Modifier,
    leading: Dp = Metro.GridLeft,
    gap: Dp = Metro.TileGap,
    cellContent: @Composable (MetroTile) -> Unit,
) {
    val density = LocalDensity.current
    val cellWidthPx = with(density) { Metro.TileWidth.toPx() }
    val cellHeightPx = with(density) { Metro.CellHeight.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val leadingPx = with(density) { leading.toPx() }

    val safeColumns = columns.coerceAtLeast(1)
    // 记忆化，避免每次重组都重建映射。
    val current = remember(tiles, safeColumns) { GridLayout.of(tiles, safeColumns) }

    var previous by remember { mutableStateOf(current) }

    // 几何一变就以 0 创建动画对象，因此第一帧就带着偏移。
    // 若改从 LaunchedEffect 启动，会有一帧进度仍是 1f，
    // 图块就会先闪到目标位置再滑回来。
    val progress = remember(current) {
        Animatable(if (previous == current) 1f else 0f)
    }

    LaunchedEffect(current) {
        if (progress.value >= 1f) return@LaunchedEffect

        progress.animateTo(1f, tween(durationMillis = 300, easing = FastOutSlowInEasing))

        // 只在滑动结束后才更新快照，偏移因此全程非零。
        previous = current
    }

    // 每个图块的起始偏移，每次重排只算一次，而不是每帧都算。
    val offsets = remember(current, previous) {
        current.slots.mapValues { (name, toIndex) ->
            val fromIndex = previous.slots[name] ?: toIndex
            val dx = ((fromIndex % previous.columns) - (toIndex % current.columns)) * (cellWidthPx + gapPx)
            val dy = ((fromIndex / previous.columns) - (toIndex / current.columns)) * cellHeightPx
            dx to dy
        }
    }

    Box(modifier) {
        Layout(
            content = {
                tiles.forEach { tile ->
                    val (dx, dy) = offsets[tile.name] ?: (0f to 0f)
                    Box(
                        // 在 graphicsLayer 里读取动画，整个滑动留在绘制阶段：
                        // 每帧不重组、不重新布局。
                        // 只更新图层变换，因此大网格的代价是每帧每图块一次偏移计算。

                        modifier = Modifier.graphicsLayer {
                            val k = 1f - progress.value
                            if (k > 0f && dx != 0f) translationX = dx * k
                            if (k > 0f && dy != 0f) translationY = dy * k
                        },
                    ) {
                        cellContent(tile)
                    }
                }
            },
        ) { measurables, constraints ->
            val cellW = cellWidthPx.roundToInt()
            val placeables = measurables.map { it.measure(Constraints(maxWidth = cellW)) }
            val cellH = placeables.maxOfOrNull { it.height } ?: cellHeightPx.roundToInt()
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
