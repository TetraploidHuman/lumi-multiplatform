package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
 * Layout from the reference screenshot (1432x768):
 * - a 48dp icon rail hugging the left edge, spanning the full height;
 * - two tile groups ("高效工作" / "浏览") starting at x=98 and y=90, separated by
 *   roughly 88dp, each with a small title above its tile block;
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

        Row(Modifier.fillMaxSize()) {
            StartRail()
            // weight(1f) gives the content the *remaining* width. Without it the Row
            // measures it with loose constraints, so BoxWithConstraints inside reports a
            // width that has nothing to do with the space actually left after the rail —
            // which is why the scale factor came out too large and the board overflowed.
            StartContent(
                onOpenFiles = onOpenFiles,
                groupTitles = listOf("高效工作", "浏览"),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

/** Left icon rail: hamburger on top, app shortcuts anchored to the bottom. */
@Composable
private fun StartRail() {
    Column(
        modifier = Modifier
            .width(Metro.StartRailWidth)
            .fillMaxHeight()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(2.dp))
        RailButton(MetroIcons.Menu, "Menu") { }

        Spacer(Modifier.weight(1f))

        // The reference stacks these along the lower half of the rail.
        Spacer(Modifier.weight(2f))
        MetroStartData.railItems.forEach { (label, icon) ->
            RailButton(icon, label) { }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val hover = rememberHoverState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.StartRailWidth)
            .metroClickable(hover, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon, 18.dp, Color(0xFFEDEDED))
        if (hover.isHovered) {
            Box(Modifier.fillMaxSize().background(Metro.HoverWash))
        }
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

/** The reference tile size; the board never grows past it, matching Windows. */
private val MaxTileUnit = 108.dp

/** Below this a 1x1 tile stops reading as a tile, so the groups reflow instead. */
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

        // Fit the two groups next to each other when a tile would still be a decent
        // size; otherwise stack them, which halves the required width.
        val sideBySideUnits = GROUP_UNITS * 2 + GROUP_GAP_RATIO
        val sideBySide = available / sideBySideUnits >= MinSideBySideUnit
        val units = if (sideBySide) sideBySideUnits else GROUP_UNITS

        val unit = minOf(available / units, MaxTileUnit)
        val gap = unit * TILE_GAP_RATIO
        val groupGap = unit * GROUP_GAP_RATIO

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

