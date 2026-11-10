package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.painterResource

/**
 * Start screen tiles, laid out with plain Row/Column composition.
 *
 * Tiles are squares (or rectangles built from whole squares), so the whole screen is
 * expressed as nested rows and columns of unit-sized cells. A feature tile simply
 * spans several units; nothing is positioned with coordinates.
 */
/**
 * Start screen tile.
 *
 * [cols]/[rows] are grid units and [gap] is the gutter used by the surrounding grid.
 * The size must be computed from the *same* gap the layout spaces tiles with, or the
 * tile ends up wider than its cell and the parent squeezes it — which is what made
 * tiles look squashed when the board was scaled down.
 *
 * Tiles are squares or horizontal rectangles spanning whole squares, so [cols] is at
 * least [rows]; a taller-than-wide tile is never part of the Metro vocabulary and
 * would show up as a stray vertical strip.
 */
@Composable
fun MetroStartCell(
    tile: MetroStartTile,
    unit: Dp,
    cols: Int = 1,
    rows: Int = 1,
    gap: Dp,
    onClick: () -> Unit,
) {
    require(cols >= rows) { "Tile \"${tile.label}\" must not be taller than wide ($cols x $rows)" }

    val hover = rememberHoverState()
    Box(
        modifier = Modifier
            .size(
                width = unit * cols + gap * (cols - 1),
                height = unit * rows + gap * (rows - 1),
            )
            .background(tile.accent)
            .metroClickable(hover, onClick = onClick)
            .clipToBounds(),
    ) {
        when {
            tile.mosaic.isNotEmpty() -> MosaicContent(tile)
            tile.image != null -> PhotoContent(tile)
            else -> GlyphContent(tile, unit, cols, rows)
        }

        val scale = contentScale(unit)
        tile.caption?.let { caption ->
            Text(
                text = caption,
                style = Metro.StartTileCaption,
                fontSize = 11.sp * scale,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp * scale, bottom = 4.dp * scale),
            )
        }

        if (hover.isHovered) {
            Box(Modifier.fillMaxSize().background(Metro.TileHover))
        }
    }
}

/**
 * Everything drawn inside a tile scales with the tile itself.
 *
 * Tiles are solved from the window, so their size varies; fixed glyph and caption
 * sizes would spill out of a small tile and look lost in a large one. Normalising
 * against [MetroReferenceUnit] keeps the same proportions at every board size.
 */
private fun contentScale(unit: Dp): Float =
    (unit / MetroReferenceUnit).coerceIn(0.5f, 1.6f)

/** The unit the glyph and caption sizes were drawn for. */
private val MetroReferenceUnit = 84.dp

@Composable
private fun GlyphContent(tile: MetroStartTile, unit: Dp, cols: Int, rows: Int) {
    val scale = contentScale(unit)
    val glyphSize = when {
        cols >= 3 && rows >= 2 -> 52.dp
        cols >= 2 && rows >= 2 -> 44.dp
        cols >= 2 -> 30.dp
        else -> 24.dp
    } * scale
    val captionRoom = if (tile.caption != null) 14.dp * scale else 0.dp
    Box(Modifier.fillMaxSize().padding(bottom = captionRoom)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (tile.icon != null) {
                MetroIcon(icon = tile.icon, size = glyphSize, tint = Metro.StartGlyphTint)
            } else {
                Text(
                    text = tile.label.take(1).uppercase(),
                    style = Metro.StartGlyphLetter,
                    fontSize = Metro.StartGlyphLetter.fontSize * scale,
                )
            }
        }
    }
}

@Composable
private fun PhotoContent(tile: MetroStartTile) {
    val res = tile.image?.let { metroThumbnails[it] }
    if (res != null) {
        Image(
            painter = painterResource(res),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tile.label.take(1).uppercase(), style = Metro.StartGlyphLetter)
        }
    }
}

@Composable
private fun MosaicContent(tile: MetroStartTile) {
    Column(Modifier.fillMaxSize()) {
        tile.mosaic.chunked(2).forEach { row ->
            Row(Modifier.weight(1f)) {
                row.forEach { name ->
                    val res = metroThumbnails[name]
                    if (res != null) {
                        Image(
                            painter = painterResource(res),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxSize(),
                        )
                    } else {
                        Spacer(Modifier.weight(1f).fillMaxSize())
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
