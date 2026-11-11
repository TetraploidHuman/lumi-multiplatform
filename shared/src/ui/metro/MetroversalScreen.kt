package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import org.tetraploid.lumimultiplatform.WindowControls
import org.tetraploid.lumimultiplatform.ui.metro.MetroBlur.drawAcrylic

/**
 * Interactive reproduction of the Metroversal file browser.
 *
 * Layers:
 * 1. a real wallpaper photo filling the window;
 * 2. a 281dp acrylic navigation panel drawn on top of a blurred sample of that
 *    same photo, so it shows the wallpaper's light and dark structure;
 * 3. an opaque content area (#1F1F1F) with caption bar, command bar, sort row,
 *    thumbnail grid and bottom command bar.
 */
@Preview
@Composable
fun MetroversalScreenPreview() {
    MetroversalScreen(wallpaper = MetroWallpaper.default)
}
@Composable
fun MetroversalScreen(
    wallpaper: MetroWallpaper,
    initialNav: String? = null,
    windowControls: WindowControls = WindowControls.None,
    onExitToStart: (() -> Unit)? = null,
) {
    val state = rememberMetroState()

    // Jump to a specific sidebar entry when the screen is opened from a Start tile.
    androidx.compose.runtime.LaunchedEffect(initialNav) {
        if (initialNav != null) state.selectNavByLabel(initialNav)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val aspect = if (constraints.maxHeight > 0) {
            constraints.maxWidth.toFloat() / constraints.maxHeight
        } else {
            16f / 10f
        }
        val wallpaperBitmap = rememberWallpaperBitmap(wallpaper, aspect)

        // One animated value drives the panel width, the label transition and the
        // tool row, so nothing snaps between the two layouts.
        val collapse by animateFloatAsState(
            targetValue = if (state.navExpanded) 0f else 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "navCollapse",
        )
        val navWidth = androidx.compose.ui.unit.lerp(Metro.NavWidth, Metro.NavRailWidth, collapse)
        Box(Modifier.fillMaxSize()) {
            MetroWallpaperBackground(wallpaper)

            Column(Modifier.fillMaxSize()) {
                // The caption bar spans the full window width and sits above the panel,
                // the way a real title bar does. On a transparent Windows window it is
                // the only title bar there is.
                CaptionBar(state, windowControls)

                Row(Modifier.fillMaxSize()) {
                    AcrylicNavPanel(state, wallpaperBitmap, navWidth, collapse, onExitToStart)

                    Column(Modifier.fillMaxSize().background(Metro.ContentBg)) {
                        MetroCommandBar(
                            crumbs = state.crumbs,
                            onCrumb = state::navigateToCrumb,
                            onRefresh = state::refresh,
                            onNew = state::newFolder,
                            onSort = state::toggleSort,
                            onSearch = { state.toast("Search") },
                            onMore = { state.toast("More") },
                        )
                        MetroSortRow(state.sortLabel, state.sortAscending, state::toggleSort)
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            MetroTileGrid(state)
                        }
                        MetroBottomBar(
                            actions = MetroData.bottomActions,
                            selectedAction = state.bottomAction,
                            itemCount = state.visibleTiles.size,
                            listView = state.listView,
                            onAction = state::selectBottomAction,
                            onToggleView = { state.listView = it },
                            onCollapse = { state.toast("Collapse") },
                        )
                    }
                }
            }

            BlockingToast(state.toastText)
        }
    }
}

// ------------------------------------------------------------------ panels

@Composable
private fun AcrylicNavPanel(
    state: MetroState,
    wallpaper: ImageBitmap,
    width: Dp,
    collapse: Float,
    onHome: (() -> Unit)? = null,
) {
        // When the system draws the backdrop the panel must stay unpainted so the
        // Acrylic shows through; elsewhere the panel paints its own blurred sample of
        // the wallpaper.
        val backdrop = if (systemBackdropSupported) {
            Modifier
        } else {
            Modifier.drawBehind {
                drawAcrylic(
                    rect = Rect(0f, 0f, size.width, size.height),
                    wallpaper = wallpaper,
                )
            }
        }

        Box(
            modifier = Modifier
                .width(width)
                .fillMaxHeight()
                .clipToBounds()
                .then(backdrop),
        ) {
        Column(Modifier.fillMaxSize()) {
            // Title row keeps the hamburger at a fixed spot; only the File label
            // fades, so the button does not jump when collapsing.
            MetroNavTitleBar(
                collapse = collapse,
                onToggle = state::toggleNav,
                onFile = { state.toast("File") },
                onHome = onHome,
            )
            // Tool row fades out instead of being swapped out.
            MetroNavTools(
                canGoBack = state.canGoBack,
                canGoForward = state.canGoForward,
                onBack = state::goBack,
                onForward = state::goForward,
                onUp = state::goUp,
                collapse = collapse,
            )
            MetroData.navItems.forEachIndexed { index, (label, icon) ->
                MetroNavRow(
                    label = label,
                    icon = icon,
                    selected = state.navIndex == index,
                    collapse = collapse,
                    onClick = { state.selectNav(index) },
                )
            }
        }
    }
}

@Composable
private fun CaptionBar(state: MetroState, windowControls: WindowControls) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.TitleHeight)
            .background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        WallpaperLabel(state)
        // Everything between the label and the buttons is the window's drag handle.
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .captionDragRegion(windowControls),
        )
        MetroWindowButtons(
            onMinimize = windowControls::minimize,
            onMaximize = windowControls::toggleMaximize,
            onRestore = windowControls::toggleMaximize,
            onClose = windowControls::close,
        )
    }
}
@Composable
private fun WallpaperLabel(state: MetroState) {
    MetroHoverBox(
        onClick = state::cycleWallpaper,
        modifier = Modifier.height(22.dp).background(Metro.IconItemSelected),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetroIcon(MetroIcons.ImageView, 13.dp, Metro.TextSecondary)
            Spacer(Modifier.width(6.dp))
            Text(
                text = state.wallpaper.label,
                style = Metro.MenuText.copy(color = Metro.TextSecondary),
                maxLines = 1,
            )
            Spacer(Modifier.width(5.dp))
            MetroIcon(MetroIcons.ChevronDown, 8.dp, Metro.TextMuted)
        }
    }
}

// ------------------------------------------------------------------ grid

@Composable
private fun MetroTileGrid(state: MetroState) {
    if (state.listView) {
        MetroTileList(state)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth - Metro.GridLeft) / (Metro.TileWidth + Metro.TileGap))
            .toInt().coerceAtLeast(1)

        // Only a location change animates. Resizing (sidebar collapse, window
        // resize) must NOT restart the transition, otherwise several copies of
        // the grid stack up and the thumbnails flicker.
        AnimatedContent(
            targetState = state.crumbs,
            transitionSpec = {
                val forward = state.direction != NavDirection.Back
                val slide = 26
                val movement = if (forward) {
                    (fadeIn(tween(190)) + slideInHorizontally(tween(190)) { it / slide })
                        .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { -it / slide })
                } else {
                    (fadeIn(tween(190)) + slideInHorizontally(tween(190)) { -it / slide })
                        .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { it / slide })
                }
                // A size transform would re-measure the grid at intermediate widths,
                // flip the column count back and forth and restart the reflow
                // animation — that was the jitter when switching folders.
                movement.using(SizeTransform(clip = false) { _, _ -> tween(0) })
            },
            label = "grid",
        ) { _ ->
            MetroTileRows(
                tiles = state.visibleTiles,
                columns = columns,
                selectedTile = state.selectedTile,
                onSelect = { state.selectedTile = it },
                onOpen = state::openTile,
            )
        }
    }
}

/** Flat grid content for one location; reflows with animation when [columns] changes. */
@Composable
private fun MetroTileRows(
    tiles: List<MetroTile>,
    columns: Int,
    selectedTile: String?,
    onSelect: (String) -> Unit,
    onOpen: (MetroTile) -> Unit,
) {
    if (tiles.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("This folder is empty", style = Metro.CrumbText)
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        MetroReflowGrid(
            tiles = tiles,
            columns = columns,
            modifier = Modifier.fillMaxWidth(),
            leading = Metro.GridLeft,
        ) { tile ->
            MetroTileCell(
                tile = tile,
                selected = selectedTile == tile.name,
                onSelect = { onSelect(tile.name) },
                onOpen = { onOpen(tile) },
            )
        }
    }
}

@Composable
private fun MetroTileList(state: MetroState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Metro.GridLeft),
    ) {
        state.visibleTiles.forEach { tile ->
            val hover = rememberHoverState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(
                        when {
                            state.selectedTile == tile.name -> Metro.TileSelected
                            hover.isHovered -> Metro.TileHover
                            else -> Color.Transparent
                        },
                    )
                    .metroClickable(hover) {
                        if (tile.isFolder) state.openTile(tile) else state.selectedTile = tile.name
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp)) { MetroThumbnail(tile) }
                Spacer(Modifier.width(12.dp))
                Text(tile.name, style = Metro.TileLabel, maxLines = 1)
            }
        }
    }
}

// ------------------------------------------------------------------ helpers

/** Small self-clearing toast used for placeholder actions. */
@Composable
private fun BlockingToast(text: String?) {
    if (text == null) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0x33000000)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 64.dp)
                .background(Metro.ChromeBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(text, style = Metro.BarText)
        }
    }
}

/**
 * Decode the wallpaper and crop it to the viewport aspect ratio, matching what
 * ContentScale.Crop does for the visible background, so the acrylic sample
 * lines up with the photo behind it.
 */
@Composable
private fun rememberWallpaperBitmap(wallpaper: MetroWallpaper, viewportAspect: Float): ImageBitmap {
    val original = org.jetbrains.compose.resources.imageResource(wallpaper.resource)
    return remember(original, viewportAspect) {
        val targetW = 480
        val targetH = (targetW / viewportAspect).toInt().coerceAtLeast(2)
        val cropped = ImageBitmap(targetW, targetH)

        val srcAspect = original.width.toFloat() / original.height
        val dstAspect = targetW.toFloat() / targetH
        val srcW: Int
        val srcH: Int
        if (srcAspect > dstAspect) {
            srcH = original.height
            srcW = (srcH * dstAspect).toInt().coerceAtLeast(2)
        } else {
            srcW = original.width
            srcH = (srcW / dstAspect).toInt().coerceAtLeast(2)
        }

        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(cropped),
            size = Size(targetW.toFloat(), targetH.toFloat()),
        ) {
            drawImage(
                image = original,
                srcOffset = IntOffset((original.width - srcW) / 2, (original.height - srcH) / 2),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(targetW, targetH),
                filterQuality = FilterQuality.Low,
            )
        }
        cropped
    }
}


