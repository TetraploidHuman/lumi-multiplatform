package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Windows 10 Mobile style Start screen.
 *
 * Layout from the reference screenshot:
 * - two tile groups ("高效工作" / "浏览"), each with a small title above its block;
 * - a live wallpaper behind everything.
 *
 * @param onOpenFiles invoked when a tile asks for the file browser
 */
@Composable
fun MetroStartScreen(
    wallpaper: MetroWallpaper,
    onOpenFiles: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        MetroWallpaperBackground(wallpaper)

        // A light scrim keeps the tiles readable over a bright wallpaper, the same
        // way the reference dims its photo slightly.
        Box(Modifier.fillMaxSize().background(Color(0x26000000)))

        StartContent(
            onOpenFiles = onOpenFiles,
            groupTitles = listOf("高效工作", "浏览"),
            modifier = Modifier.fillMaxSize(),
        )
    }
}



/**
 * The tile grid, expressed in tile units.
 *
 * Measured off the reference: a 1x1 tile is 105px and the gutter between tiles is
 * 8px, so a gutter is 0.076 of a unit. Every group is exactly six units wide —
 * `6 * 105 + 5 * 8 = 670px`, which is what both groups measure in the reference —
 * because every row inside a group sums to 6 units:
 *
 *   mail(4) + gutter + word/excel(2)          = 6
 *   edge(2) + nvidia(2) + intel(2)            = 6
 *   photo(4) + twitter(2)                     = 6
 *   bilibili(4) + anime(2)                    = 6
 *
 * A group is therefore `6 + 5 * gutter` units, and the two groups sit `1.657` units
 * apart (174px in the reference).
 */
private const val TILE_GAP_RATIO = 0.076f
private const val GROUP_UNITS = 6f + 5f * TILE_GAP_RATIO
private const val GROUP_GAP_RATIO = 1.657f

/** Stacked groups sit closer than side-by-side ones, or the column looks gappy. */
private const val STACKED_GROUP_GAP_RATIO = 1f

/**
 * Whole-board scale: tiles, gutters and the reflow threshold are all 75% of the
 * reference. The factor is applied to the *computed* unit, not just to the cap — the
 * unit is normally limited by the window width, so scaling only the cap changes
 * nothing, which is why the first attempt looked identical.
 */
private const val TILE_SCALE = 0.75f

/** Largest tile at reference scale, before [TILE_SCALE] is applied. */
private val ReferenceTileUnit = 108.dp

/**
 * Smallest tile that still reads as a tile, at the *unscaled* unit. The side-by-side
 * decision is made against this and is deliberately independent of [TILE_SCALE]: the
 * column layout must come out exactly as it did before scaling, otherwise shrinking
 * the tiles would also push the board into one column.
 */
private val MinSideBySideUnit = 96.dp

/**
 * Scrolling tile area.
 *
 * One number — the unit — drives tile size, gutter and group spacing, so the board
 * can only ever be uniformly scaled: tiles stay square and stay in proportion, which
 * is what keeps them from being squeezed flat or clipped at the edge.
 *
 * The unit is solved *from the space that is actually available* for whichever
 * arrangement is in use, so the board always fits by construction rather than being
 * clamped afterwards. Narrow windows reflow the second group below the first, which
 * is how Windows adapts a Start screen to fewer columns.
 */
@Composable
private fun StartContent(
    onOpenFiles: (String?) -> Unit,
    groupTitles: List<String>,
    modifier: Modifier = Modifier,
) {
    val open: (MetroStartTile) -> Unit = { tile ->
        when (val action = tile.action) {
            is MetroStartAction.OpenFiles -> onOpenFiles(action.navLabel)
            is MetroStartAction.Launch -> Unit
        }
    }

    BoxWithConstraints(modifier) {
        val sidePadding = 24.dp
        val available = (maxWidth - sidePadding * 2).coerceAtLeast(1.dp)

        // Choose the arrangement from the *unscaled* unit, exactly as before the tiles
        // were shrunk. Scaling must not change the layout, only the size: if the
        // threshold moved with the tiles, a window that used to show two columns would
        // suddenly collapse to one.
        val sideBySideUnits = GROUP_UNITS * 2 + GROUP_GAP_RATIO
        val sideBySide = available / sideBySideUnits >= MinSideBySideUnit

        // Solve the unit from the space available, then scale the finished number.
        // Scaling here rather than only on the cap is what actually makes the tiles
        // smaller: the unit is normally limited by the window, not by the cap.
        val fitUnit = available / (if (sideBySide) sideBySideUnits else GROUP_UNITS)
        val unit = minOf(fitUnit, ReferenceTileUnit) * TILE_SCALE
        val gap = unit * TILE_GAP_RATIO
        val groupGap = unit * (if (sideBySide) GROUP_GAP_RATIO else STACKED_GROUP_GAP_RATIO)

        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sidePadding, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (sideBySide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(groupGap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        StartGroup(groupTitles[0]) { WorkTiles(unit, gap, open) }
                        StartGroup(groupTitles[1]) { BrowseTiles(unit, gap, open) }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(groupGap),
                    ) {
                        StartGroup(groupTitles[0]) { WorkTiles(unit, gap, open) }
                        StartGroup(groupTitles[1]) { BrowseTiles(unit, gap, open) }
                    }
                }
            }
        }
    }
}

/**
 * Group 1, two bands of six units:
 *
 *   mail(4x2)  word  excel
 *   edge(2x2)  nvidia(2x2)  intel(2x2)
 *   (mail spans both rows of the right-hand 2x2 block)
 */
@Composable
private fun WorkTiles(unit: Dp, gap: Dp, open: (MetroStartTile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.mail, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.mail) }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    MetroStartCell(MetroStartData.word, unit, gap = gap) { open(MetroStartData.word) }
                    MetroStartCell(MetroStartData.excel, unit, gap = gap) { open(MetroStartData.excel) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    MetroStartCell(MetroStartData.powerpoint, unit, gap = gap) { open(MetroStartData.powerpoint) }
                    MetroStartCell(MetroStartData.store, unit, gap = gap) { open(MetroStartData.store) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.edge, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.edge) }
            MetroStartCell(MetroStartData.nvidia, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.nvidia) }
            MetroStartCell(MetroStartData.intel, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.intel) }
        }
    }
}

/**
 * Group 2, again six units wide:
 *
 *   photo(4x2)     twitter(2x2)
 *   bilibili(4x2)  anime(2x2)
 *   files(4x2)
 *
 * The last band holds a single wide tile, which is a shape Metro allows — a group
 * does not have to end on a full row.
 */
@Composable
private fun BrowseTiles(unit: Dp, gap: Dp, open: (MetroStartTile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.photo, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.photo) }
            MetroStartCell(MetroStartData.twitter, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.twitter) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.bilibili, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.bilibili) }
            MetroStartCell(MetroStartData.anime, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.anime) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.files, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.files) }
        }
    }
}

/** Title above a run of tile blocks. */
@Composable
private fun StartGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(
            text = title,
            style = Metro.StartGroupTitle,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        content()
    }
}

