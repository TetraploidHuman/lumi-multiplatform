package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Windows 10 Mobile style Start screen.
 *
 * Layout from the reference screenshot (1632x564):
 * - two tile groups ("高效工作" / "浏览"), each with a small title above its tile
 *   block and six units wide, side by side on a wide window and stacked on a
 *   narrow one;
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
 * 8px, so a gutter is 0.076 of a unit. Every group is exactly six units wide 鈥?
 * `6 * 105 + 5 * 8 = 670px`, which is what both groups measure in the reference 鈥?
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

/** Group heights in units: group 1 has two 2-row bands, group 2 has three. */
private const val WORK_UNITS_H = 4f + 3f * TILE_GAP_RATIO
private const val BROWSE_UNITS_H = 6f + 5f * TILE_GAP_RATIO

/**
 * How much of the window width the board is allowed to occupy.
 *
 * The single knob for overall tile size: tiles are solved from the width, so scaling
 * this scales the whole board. Leaving it below 1 is what keeps the tiles from
 * stretching to fill a wide desktop window.
 */
private const val BoardWidthRatio = 0.62f

/**
 * Upper bound on a 1x1 tile, in case a huge window survives the ratio.
 */
private val MaxTileUnit = 96.dp

/**
 * Narrowest window that still shows both groups side by side.
 *
 * Low enough that an ordinary desktop window keeps the reference proportions rather
 * than collapsing to a single column.
 */
private val MinSideBySideUnit = 56.dp

/** A group title line plus the gap under it. */
private val GroupTitleHeight = 30.dp
private val GroupTitleGap = 10.dp

/** Breathing room around the whole board. */
private val BoardPadding = 24.dp

/**
 * The tile board.
 *
 * One number 鈥?the unit, a 1x1 tile's side 鈥?drives tile size, gutter and group
 * spacing, so the board can only ever be uniformly scaled: tiles stay square and stay
 * in proportion, which is what keeps them from being squeezed flat or clipped.
 *
 * The unit is the smallest of three limits: what fits across [BoardWidthRatio] of the
 * window, what fits down it, and [MaxTileUnit]. The height limit stops a narrow window
 * from producing tiles taller than the viewport, and because every limit already
 * guarantees a fit the board can simply be centred.
 *
 * Narrow windows reflow the second group below the first, which is how Windows adapts
 * a Start screen to fewer columns.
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
        val available = (maxWidth - BoardPadding * 2).coerceAtLeast(1.dp)

        // The arrangement is decided on the space that is actually there, so changing
        // [BoardWidthRatio] only resizes the board without also flipping it between one
        // and two columns.
        val sideBySideUnits = GROUP_UNITS * 2 + GROUP_GAP_RATIO
        val sideBySide = available / sideBySideUnits >= MinSideBySideUnit

        // The ratio is the master knob for how large the board looks: it caps how much
        // of the window the tiles may claim, so a wide desktop window does not stretch
        // them across the whole width.
        val boardWidth = (maxWidth * BoardWidthRatio).coerceAtMost(available)
        val unitsWide = if (sideBySide) sideBySideUnits else GROUP_UNITS
        val unitsTall = if (sideBySide) {
            maxOf(WORK_UNITS_H, BROWSE_UNITS_H)
        } else {
            WORK_UNITS_H + BROWSE_UNITS_H + GROUP_GAP_RATIO
        }

        // Two constraints on the same unknown: the board has to fit across *and* down.
        // Taking the smaller keeps tiles square 鈥?sizing off the width alone is what
        // made a narrow window produce tiles taller than the viewport. The title lines
        // and board padding are fixed, so they come off the height budget first.
        val widthUnit = boardWidth / unitsWide
        val titleLines = if (sideBySide) 1 else 2
        val heightUnit = (maxHeight - BoardPadding * 2 - GroupTitleHeight * titleLines) / unitsTall
        val unit = minOf(widthUnit, heightUnit, MaxTileUnit).coerceAtLeast(1.dp)

        val gap = unit * TILE_GAP_RATIO
        val groupGap = unit * GROUP_GAP_RATIO

        // The unit is capped by the height budget, so the board always fits and can
        // simply be centred. Nothing here needs to scroll.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.padding(BoardPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (sideBySide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(groupGap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        StartGroup(groupTitles[0], unit) { WorkTiles(unit, gap, open) }
                        StartGroup(groupTitles[1], unit) { BrowseTiles(unit, gap, open) }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(groupGap),
                    ) {
                        StartGroup(groupTitles[0], unit) { WorkTiles(unit, gap, open) }
                        StartGroup(groupTitles[1], unit) { BrowseTiles(unit, gap, open) }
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
 * The last band holds a single wide tile, which is a shape Metro allows 鈥?a group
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
    unit: Dp,
    content: @Composable () -> Unit,
) {
    Column {
        Text(
            text = title,
            style = Metro.StartGroupTitle,
            fontSize = Metro.StartGroupTitle.fontSize * (unit / 84.dp).coerceIn(0.6f, 1.4f),
            modifier = Modifier.padding(bottom = GroupTitleGap),
        )
        content()
    }
}


