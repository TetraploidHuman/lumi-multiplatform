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
 * WinRT-style reflowing tile grid.
 *
 * A plain `chunked(columns)` layout jumps when the column count changes, which
 * reads as a hard cut. Windows keeps every tile on screen and slides it to its new
 * cell, so the eye can follow each thumbnail through the reflow.
 *
 * Lazy grid slot animations are not available in Compose Multiplatform, and lazy
 * recycling fights a position animation, so this is a plain [Layout]: a folder
 * never holds more than a few dozen tiles, so laying all of them out is cheap and
 * every cell keeps a stable identity.
 *
 * Two geometry snapshots are kept:
 * - `prevColumns` / `prevSlots`: where the tiles sat **before** the current reflow;
 * - `columns` / `slotsOf(tiles)`: where they must end up.
 *
 * Tiles are laid out immediately at their **destination** slot, and a single shared
 * animation drives a transient offset from the previous slot back to zero. The
 * previous snapshot is only replaced once that animation finished — promoting it
 * earlier would make the offset collapse to zero on the first frame, which is
 * exactly the bug that made an earlier attempt look like a hard cut.
 *
 * @param columns column count resolved from the available width
 * @param leading left inset before the first column
 * @param gap horizontal gap between cells; the cell itself is [Metro.TileWidth] wide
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
    // Memoised so the map is not rebuilt on every recomposition.
    val slots = remember(tiles) { slotsOf(tiles) }

    var prevColumns by remember { mutableStateOf(safeColumns) }
    var prevSlots by remember { mutableStateOf(slots) }

    // The animatable is created at 0 the very moment the geometry changes, so the
    // FIRST frame already carries the offset. Starting the sweep from a
    // LaunchedEffect instead would leave one frame where progress is still 1f and
    // the tiles flash at their destination before sliding back.
    val progress = remember(safeColumns, slots) {
        val alreadyThere = prevColumns == safeColumns && prevSlots == slots
        Animatable(if (alreadyThere) 1f else 0f)
    }

    LaunchedEffect(safeColumns, slots) {
        if (progress.value >= 1f) return@LaunchedEffect

        progress.animateTo(1f, tween(durationMillis = 300, easing = FastOutSlowInEasing))

        // Promote only after the sweep so the offset stays non-zero throughout.
        prevColumns = safeColumns
        prevSlots = slots
    }

    // Per-tile start offsets, computed once per reflow instead of every frame.
    val offsets = remember(slots, prevSlots, prevColumns, safeColumns, cellWidthPx, cellHeightPx, gapPx) {
        slots.entries.associate { (name, toIndex) ->
            val fromIndex = prevSlots[name] ?: toIndex
            name to (
                ((fromIndex % prevColumns) - (toIndex % safeColumns)) * (cellWidthPx + gapPx) to
                    (((fromIndex / prevColumns) - (toIndex / safeColumns)) * cellHeightPx)
                )
        }
    }

    Box(modifier) {
        Layout(
            content = {
                tiles.forEach { tile ->
                    val (dx, dy) = offsets[tile.name] ?: (0f to 0f)
                    Box(
                        // Reading the animation inside graphicsLayer keeps the sweep in
                        // the draw phase: no recomposition and no re-layout per frame.
                        // Only the layer transform is updated, so a large grid costs one
                        // offset calculation per tile per frame.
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

private fun slotsOf(tiles: List<MetroTile>): Map<String, Int> =
    tiles.withIndex().associate { (index, tile) -> tile.name to index }

/** Scrollable wrapper so the grid follows the normal scroll behaviour. */
@Composable
fun MetroScrollableGrid(
    tiles: List<MetroTile>,
    columns: Int,
    modifier: Modifier = Modifier,
    cellContent: @Composable (MetroTile) -> Unit,
) {
    Box(modifier.verticalScroll(rememberScrollState())) {
        MetroReflowGrid(tiles = tiles, columns = columns, cellContent = cellContent)
    }
}
