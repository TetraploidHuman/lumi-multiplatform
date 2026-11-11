package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
 * Lower bound on a 1x1 tile.
 *
 * [BoardWidthRatio] exists to stop tiles stretching on a wide desktop window. Applied
 * to a narrow one it does the opposite and starves the board: the tiles shrink until
 * the fixed-size glyphs and captions no longer fit inside them, which showed up as
 * tiny tiles with oversized letters. Flooring the tile size keeps them legible.
 */
private val MinTileUnit = 56.dp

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
        // Captured here so the nested scroll scope can use them without an implicit
        // receiver, which `BoxWithConstraintsScope` does not allow there.
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight

        val available = (viewportWidth - BoardPadding * 2).coerceAtLeast(1.dp)

        // The arrangement is decided on the space that is actually there, so changing
        // [BoardWidthRatio] only resizes the board without also flipping it between one
        // and two columns.
        val sideBySideUnits = GROUP_UNITS * 2 + GROUP_GAP_RATIO
        val sideBySide = available / sideBySideUnits >= MinTileUnit

        // The ratio is the master knob for how large the board looks: it caps how much
        // of the window the tiles may claim, so a wide desktop window does not stretch
        // them across the whole width.
        val allowedWidth = (viewportWidth * BoardWidthRatio).coerceAtMost(available)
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
        val widthUnit = allowedWidth / unitsWide
        val titleLines = if (sideBySide) 1 else 2
        val heightUnit = (viewportHeight - BoardPadding * 2 - GroupTitleHeight * titleLines) / unitsTall

        // Flooring at [MinTileUnit] is what keeps a cramped window legible: glyphs and
        // captions are fixed sizes, so a tile smaller than them would overflow instead
        // of just looking small. The floor can ask for more room than the window has,
        // which is why the board is allowed to scroll below.
        val unit = minOf(widthUnit, heightUnit, MaxTileUnit).coerceIn(MinTileUnit, MaxTileUnit)

        val gap = unit * TILE_GAP_RATIO
        val groupGap = unit * GROUP_GAP_RATIO

        // The board may now be larger than the window, so it has to be scrollable while
        // still centring whenever it does fit. A scrollable column is measured with an
        // unbounded height, which would defeat `Arrangement.Center`, so the two cases
        // are split: centre in a plain Box when it fits, scroll when it does not.
        val boardWidth = unit * unitsWide
        val boardHeight = unit * unitsTall + GroupTitleHeight * titleLines
        val fitsWidth = boardWidth + BoardPadding * 2 <= viewportWidth
        val fitsHeight = boardHeight + BoardPadding * 2 <= viewportHeight

        // A scroll modifier measures its content with an unbounded size on that axis, which
        // also removes the free space `Arrangement` needs to centre. Each axis is therefore
        // only made scrollable when it actually overflows; enabling both unconditionally is
        // what pinned the taller stacked board to the top-left once it outgrew the window.
        val scrollX = rememberScrollState()
        val scrollY = rememberScrollState()

        // Two distinct layouts rather than one with conditional modifiers. When the board
        // fits it is centred against the viewport, which needs the column to span it; when
        // it does not, a scroll modifier takes over and the content simply starts at the
        // top. Mixing both on one column made the scroll modifier's unbounded measurement
        // win, which is why the board sat against the top-left instead of centred.
        val content: @Composable () -> Unit = {
            Board(sideBySide, groupTitles, unit, gap, groupGap, open)
        }

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
            if (fitsWidth && fitsHeight) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(BoardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    content()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (fitsWidth) Modifier.fillMaxWidth() else Modifier)
                        .then(if (fitsWidth) Modifier else Modifier.horizontalScroll(scrollX))
                        .verticalScroll(scrollY)
                        .padding(BoardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    content()
                }
            }
        }
    }
}

/** The groups, arranged side by side or stacked. */
@Composable
private fun Board(
    sideBySide: Boolean,
    groupTitles: List<String>,
    unit: Dp,
    gap: Dp,
    groupGap: Dp,
    open: (MetroStartTile) -> Unit,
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
            // Fill the available width so the tiles are centred against the window rather
            // than against the narrower of the two groups' titles.
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(groupGap),
        ) {
            StartGroup(groupTitles[0]) { WorkTiles(unit, gap, open) }
            StartGroup(groupTitles[1]) { BrowseTiles(unit, gap, open) }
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
 *   files(4x2)     twitter(2x2)
 *   anime(2x2)     bilibili(4x2)
 */
@Composable
private fun BrowseTiles(unit: Dp, gap: Dp, open: (MetroStartTile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.files, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.files) }
            MetroStartCell(MetroStartData.twitter, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.twitter) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            MetroStartCell(MetroStartData.anime, unit, cols = 2, rows = 2, gap = gap) { open(MetroStartData.anime) }
            MetroStartCell(MetroStartData.bilibili, unit, cols = 4, rows = 2, gap = gap) { open(MetroStartData.bilibili) }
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
            modifier = Modifier.padding(bottom = GroupTitleGap),
        )
        content()
    }
}


