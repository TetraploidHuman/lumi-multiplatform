package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import org.jetbrains.compose.resources.painterResource
import org.tetraploid.lumimultiplatform.WindowControls

/** Hover state shared by every interactive chrome element. */
class HoverState(val interactionSource: MutableInteractionSource, val isHovered: Boolean)

@Composable
fun rememberHoverState(): HoverState {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    return remember(source, hovered) { HoverState(source, hovered) }
}

/**
 * Metro has no ripple: pressing an item only changes its background. Compose's
 * default indication paints a radial wash that spills over the whole slot, which
 * is what produced the dark block to the right of a hovered tile.
 */
@Composable
fun Modifier.metroClickable(
    hover: HoverState? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val source = hover?.interactionSource ?: remember { MutableInteractionSource() }
    val modifier = if (hover != null) this.hoverable(source) else this
    return modifier.clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- nav title

/**
 * Nav title row: hamburger + File.
 *
 * The hamburger keeps a fixed position so collapsing never makes it jump; only
 * the "File" label fades away as the panel narrows.
 */
@Composable
fun MetroNavTitleBar(
    collapse: Float,
    onToggle: () -> Unit,
    onFile: () -> Unit,
    onHome: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(Metro.TitleHeight).clipToBounds(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetroHoverBox(onClick = onToggle, modifier = Modifier.size(48.dp, Metro.TitleHeight)) {
            MetroIcon(MetroIcons.Menu, 13.dp, Metro.TextPrimary)
        }
        Spacer(Modifier.width(5.dp))
        Box(
            modifier = Modifier
                .graphicsLayer { alpha = (1f - collapse * 1.8f).coerceIn(0f, 1f) }
                .height(Metro.TitleHeight),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetroHoverBox(onClick = onFile, modifier = Modifier.height(Metro.TitleHeight)) {
                    Text("File", style = Metro.MenuText, modifier = Modifier.padding(horizontal = 8.dp))
                }
                if (onHome != null) {
                    MetroHoverBox(onClick = onHome, modifier = Modifier.height(Metro.TitleHeight)) {
                        Text("开始", style = Metro.MenuText, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- nav tools

/** Nav tool row: back / forward / drop-down, with Up pinned to the right. */
@Composable
fun MetroNavTools(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onUp: () -> Unit,
    collapse: Float = 0f,
) {
    // The row keeps its slot height so the list below never moves; it just fades.
    val alpha = (1f - collapse * 1.8f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.ToolsHeight)
            .graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavToolButton(16.dp, MetroIcons.Back, canGoBack, onBack, 56.dp)
        NavToolButton(16.dp, MetroIcons.Forward, canGoForward, onForward, 56.dp)
        NavToolButton(16.dp, MetroIcons.ChevronDown, true, onUp, 56.dp)
        Spacer(Modifier.weight(1f))
        NavToolButton(  16.dp, MetroIcons.ArrowUp, true, onUp, 56.dp)
    }
}

@Composable
private fun NavToolButton(iconSize: Dp, icon: ImageVector, enabled: Boolean, onClick: () -> Unit, boxWidth: Dp) {
    val hover = rememberHoverState()
    val tint = when {
        !enabled -> Metro.TextMuted
        icon === MetroIcons.ChevronDown -> Metro.TextChevron
        else -> Metro.TextPrimary
    }
    Box(
        modifier = Modifier
            .size(boxWidth, Metro.ToolsHeight)
            .background(if (hover.isHovered && enabled) Metro.HoverWash else Color.Transparent)
            .metroClickable(hover, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon, iconSize, tint)
    }
}

// ---------------------------------------------------------------- nav rows

/**
 * A navigation entry.
 *
 * The icon is anchored at 17dp in both states — because the rail is 48dp wide,
 * an icon at 17dp is already visually centred in it, so nothing jumps.
 *
 * @param collapse 0 = fully expanded, 1 = fully collapsed
 */
@Composable
fun MetroNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    collapse: Float,
    onClick: () -> Unit,
) {
    val hover = rememberHoverState()
    val tint = if (selected) Metro.TextPrimary else Metro.TextNav
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.NavRowHeight)
            .background(
                when {
                    selected -> Metro.NavSelected
                    hover.isHovered -> Metro.NavHover
                    else -> Color.Transparent
                },
            )
            .metroClickable(hover, onClick = onClick),
    ) {
        // Content is clipped so the label can slide away under the icon.
        Box(Modifier.fillMaxSize().clipToBounds()) {
            // Icon stays put; the label slides toward it while fading out, so the
            // row collapses into the rail instead of jumping.
            val shift = with(LocalDensity.current) { (-30.dp * collapse).toPx() }
            NavRowIcon(icon, tint)
            Text(
                text = label,
                style = Metro.NavText.copy(color = tint),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 49.dp)
                    .graphicsLayer {
                        alpha = (1f - collapse).coerceIn(0f, 1f)
                        translationX = shift
                    },
            )
        }

        if (collapse > 0.9f && hover.isHovered) {
            RailTooltip(label)
        }
    }
}

/** Icon anchored at 17dp — the same spot in the expanded panel and in the rail. */
@Composable
private fun BoxScope.NavRowIcon(icon: ImageVector, tint: Color) {
    MetroIcon(
        icon = icon,
        size = 16.dp,
        tint = tint,
        modifier = Modifier.align(Alignment.CenterStart).offset(x = 17.dp),
    )
}

/** Label bubble shown beside a collapsed rail item on hover. */
@Composable
private fun RailTooltip(label: String) {
    androidx.compose.ui.window.Popup(
        offset = IntOffset(
            x = with(LocalDensity.current) { (Metro.NavRailWidth + 6.dp).roundToPx() },
            y = 0,
        ),
    ) {
        Box(
            modifier = Modifier
                .background(Metro.ChromeBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(label, style = Metro.NavText.copy(color = Metro.TextPrimary), maxLines = 1)
        }
    }
}

private val mockCrumbs = listOf("Lumi Multipath", "master", "src", "components")

// 1. 宽屏预览 (大于 820dp)：显示所有按钮
@Preview(name = "Full Width (Desktop)", widthDp = 1000, showBackground = true)
@Composable
fun MetroCommandBarPreview_FullWidth() {
    MetroCommandBar(
        crumbs = mockCrumbs,
        onCrumb = {},
        onRefresh = {},
        onNew = {},
        onSort = {},
        onSearch = {},
        onMore = {}
    )
}

// 2. 中等宽度 (620dp ~ 820dp)：隐藏 Sort 和 Search
@Preview(name = "Medium Width", widthDp = 750, showBackground = true)
@Composable
fun MetroCommandBarPreview_MediumWidth() {
    MetroCommandBar(
        crumbs = mockCrumbs,
        onCrumb = {},
        onRefresh = {},
        onNew = {},
        onSort = {},
        onSearch = {},
        onMore = {}
    )
}

// 3. 窄屏 / 手机端 (小于 620dp)：隐藏 New, Sort, Search
@Preview(name = "Compact Width", widthDp = 400, showBackground = true)
@Composable
fun MetroCommandBarPreview_CompactWidth() {
    MetroCommandBar(
        crumbs = mockCrumbs,
        onCrumb = {},
        onRefresh = {},
        onNew = {},
        onSort = {},
        onSearch = {},
        onMore = {}
    )
}

// ---------------------------------------------------------------- command bar

/** Command bar: computer icon + breadcrumb trail, then the right-hand tool cluster. */
@Composable
fun MetroCommandBar(
    crumbs: List<String>,
    onCrumb: (Int) -> Unit,
    onRefresh: () -> Unit,
    onNew: () -> Unit,
    onSort: () -> Unit,
    onSearch: () -> Unit,
    onMore: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(Metro.ToolBarHeight)) {
        // Metro drops lower-priority commands first when the bar gets narrow,
        // so the breadcrumb always keeps room.
        val compact = maxWidth < 620.dp
        val medium = maxWidth < 820.dp

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(16.dp))
            MetroIcon(MetroIcons.Computer, 16.dp, Metro.TextSecondary)

            Row(
                modifier = Modifier.weight(1f).height(Metro.ToolBarHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                crumbs.forEachIndexed { index, crumb ->
                    Spacer(Modifier.width(if (index == 0) 15.dp else 13.dp))
                    MetroIcon(MetroIcons.ChevronRight, 4.dp, Metro.TextMuted)
                    Spacer(Modifier.width(if (index == 0) 12.dp else 11.dp))
                    CrumbLabel(crumb, index == crumbs.lastIndex) { onCrumb(index) }
                }
            }

            // Command buttons are full-height 56dp boxes with a 12dp gap, matching the
            // 68dp glyph pitch measured in the reference screenshot.
            CommandIcon(MetroIcons.ChevronDown, 7.dp, Metro.TextSecondary, onMore)
            Spacer(Modifier.width(Metro.CommandButtonGap))
            CommandIcon(MetroIcons.Refresh, 17.dp, Metro.TextSecondary, onRefresh)

            if (!compact) {
                Spacer(Modifier.width(Metro.CommandButtonGap))
                Box(Modifier.width(1.dp).height(20.dp).background(Metro.Divider))
                Spacer(Modifier.width(Metro.CommandButtonGap))
                CommandIcon(MetroIcons.Plus, 15.dp, Metro.TextPrimary, onNew)
            }
            if (!medium) {
                Spacer(Modifier.width(Metro.CommandButtonGap))
                CommandIcon(MetroIcons.Sort, 20.dp, Metro.TextPrimary, onSort)
                Spacer(Modifier.width(Metro.CommandButtonGap))
                CommandIcon(MetroIcons.Search, 18.dp, Metro.TextPrimary, onSearch)
            }
            Spacer(Modifier.width(Metro.CommandButtonGap))
            CommandIcon(MetroIcons.More, 15.dp, Metro.TextPrimary, onMore)
        }
    }
}

@Composable
private fun CrumbLabel(text: String, isCurrent: Boolean, onClick: () -> Unit) {
    val hover = rememberHoverState()
    Box(
        modifier = Modifier
            .background(if (hover.isHovered) Metro.HoverWash else Color.Transparent)
            .metroClickable(hover, onClick = onClick)
            .fillMaxHeight()
            .padding(horizontal = 3.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = if (isCurrent) Metro.CrumbCurrent else Metro.CrumbText,
            maxLines = 1,
        )
    }
}

@Composable
private fun CommandIcon(icon: ImageVector, iconSize: Dp, tint: Color, onClick: () -> Unit) {
    val hover = rememberHoverState()
    Box(
        // Full-height hit area, like the window buttons: the hover wash fills the
        // whole command bar strip instead of a small square around the glyph.
        modifier = Modifier
            .size(Metro.CommandButtonWidth, Metro.ToolBarHeight)
            .background(if (hover.isHovered) Metro.HoverWash else Color.Transparent)
            .metroClickable(hover, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon, iconSize, tint)
    }
}

// ---------------------------------------------------------------- caption bar

/**
 * Makes a caption bar area behave like a native title bar.
 *
 * The drag is driven from here because the OS cannot be given one: a transparent Compose
 * window never receives a caption hit test, so Windows never learns the press happened.
 *
 * The window position is recomputed from a fixed origin plus the cursor's *absolute* screen
 * position. A gesture's own delta cannot be used, because the gesture is measured against
 * the window and the window moves with the cursor, so its coordinate space shifts every
 * frame. Reading the cursor from the OS also keeps the window under the pointer when it
 * crosses to a monitor with different scaling.
 */
fun Modifier.captionDragRegion(controls: WindowControls): Modifier = this
    .pointerInput(controls) {
        awaitPointerEventScope {
            var startPointer: Pair<Float, Float>? = null
            var wasPressed = false

            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.buttons.isPrimaryPressed

                if (pressed && !wasPressed) {
                    controls.beginMove()
                    startPointer = controls.pointerOnScreen()
                }
                if (!pressed) {
                    startPointer = null
                }
                wasPressed = pressed

                val origin = startPointer
                if (pressed && origin != null && event.type == PointerEventType.Move) {
                    val now = controls.pointerOnScreen()
                    if (now != null) {
                        controls.moveBy(now.first - origin.first, now.second - origin.second)
                    }
                }
            }
        }
    }
    .pointerInput(controls) {
        detectTapGestures(onDoubleTap = { controls.toggleMaximize() })
    }

/**
 * The app's own title bar.
 *
 * A transparent Windows window cannot keep its native caption, so the app draws one.
 * Every screen uses this same bar, so the buttons do not move when the screen changes.
 * The buttons drive the host window through [controls], and the empty stretch drags it.
 */
@Composable
fun MetroCaptionBar(
    controls: WindowControls,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Metro.TitleHeight)
            .background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .captionDragRegion(controls),
        )
        MetroWindowButtons(
            onMinimize = controls::minimize,
            onMaximize = controls::toggleMaximize,
            onRestore = controls::toggleMaximize,
            onClose = controls::close,
        )
    }
}

/** Window buttons on the right of the caption bar. */
@Composable
fun MetroWindowButtons(
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WindowButton(MetroIcons.Minimize, 12.dp, onMinimize)
        WindowButton(MetroIcons.Maximize, 12.dp, onMaximize)
        WindowButton(MetroIcons.Restore, 12.dp, onRestore)
        WindowButton(MetroIcons.Close, 12.dp, onClose, dangerous = true)
    }
}

@Composable
private fun WindowButton(icon: ImageVector, iconSize: Dp, onClick: () -> Unit, dangerous: Boolean = false) {
    val hover = rememberHoverState()
    Box(
        modifier = Modifier
            .size(48.dp, Metro.TitleHeight)
            .background(
                when {
                    hover.isHovered && dangerous -> Metro.CloseHover
                    hover.isHovered -> Metro.HoverWash
                    else -> Color.Transparent
                },
            )
            .metroClickable(hover, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon, iconSize, Metro.TextPrimary)
    }
}

// ---------------------------------------------------------------- sort bar

/** Sort row: "Sort by:" + accent value + direction arrow; clicking flips the order. */
@Composable
fun MetroSortRow(label: String, ascending: Boolean, onClick: () -> Unit) {
    val hover = rememberHoverState()
    val rotation by animateFloatAsState(if (ascending) 0f else 180f, tween(180), label = "sortDirection")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.SortHeight)
            .background(if (hover.isHovered) Metro.HoverWash else Color.Transparent)
            .metroClickable(hover, onClick = onClick)
            .padding(start = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Sort by:", style = Metro.SortText)
        Spacer(Modifier.width(23.dp))
        Text(label, style = Metro.SortValue)
        Spacer(Modifier.width(20.dp))
        Box(Modifier.graphicsLayer { rotationZ = rotation }) {
            MetroIcon(MetroIcons.ArrowUp, 10.dp, Metro.SortAccent)
        }
    }
}

// ---------------------------------------------------------------- thumbnails

/** Maps a file kind to its glyph. */
private fun iconFor(kind: MetroFileKind): ImageVector = when (kind) {
    MetroFileKind.Folder -> MetroIcons.Folder
    MetroFileKind.Image -> MetroIcons.ImageView
    MetroFileKind.Code -> MetroIcons.FileCode
    MetroFileKind.Text -> MetroIcons.FileText
    MetroFileKind.Archive -> MetroIcons.FileArchive
    MetroFileKind.Audio -> MetroIcons.FileAudio
    MetroFileKind.Video -> MetroIcons.FileVideo
    MetroFileKind.Binary -> MetroIcons.FileBinary
    MetroFileKind.Config -> MetroIcons.FileConfig
}

/** Thumbnail for one entry: photo preview for images, a type glyph otherwise. */
@Composable
fun MetroThumbnail(tile: MetroTile) {
    val res = tile.thumbnail?.let { metroThumbnails[it] }
    if (res != null) {
        // painterResource already caches per resource, so the decoded bitmap is
        // reused across reflows instead of being re-decoded every frame.
        Image(
            painter = painterResource(res),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(Metro.TileWidth, Metro.TileHeight).clipToBounds(),
        )
        return
    }
    Box(
        modifier = Modifier
            .size(Metro.TileWidth, Metro.TileHeight)
            .background(Metro.TileGlyphBg),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(
            icon = iconFor(tile.kind),
            size = if (tile.isFolder) 44.dp else 34.dp,
            tint = if (tile.isFolder) Metro.FolderTint else Metro.TextSecondary,
        )
    }
}

/**
 * Single file tile.
 *
 * The hover/selection wash covers exactly the tile column (thumbnail + label),
 * and the 36dp gap on the right stays pristine, which is what Metro does.
 */
@Composable
fun MetroTileCell(
    tile: MetroTile,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
) {
    val hover = rememberHoverState()
    Row(
        modifier = Modifier
            .width(Metro.TileWidth + Metro.TileGap)
            .metroClickable(hover) {
                // Folders open on a single click, matching the touch-first Metro
                // interaction model; files only get selected.
                if (tile.isFolder) onOpen() else onSelect()
            },
    ) {
        Column(
            modifier = Modifier
                .width(Metro.TileWidth)
                .background(
                    when {
                        selected -> Metro.TileSelected
                        hover.isHovered -> Metro.TileHover
                        else -> Color.Transparent
                    },
                ),
            horizontalAlignment = Alignment.Start,
        ) {
            MetroThumbnail(tile)
            Spacer(Modifier.height(Metro.LabelGap))
            Text(
                text = tile.name,
                style = Metro.TileLabel,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(Metro.TileWidth),
            )
            Spacer(Modifier.height(Metro.LabelTail))
        }
    }
}

// ---------------------------------------------------------------- bottom bar

/** Bottom command bar: text actions on the left, item count and view toggles on the right. */
@Composable
fun MetroBottomBar(
    actions: List<String>,
    selectedAction: Int,
    itemCount: Int,
    listView: Boolean,
    onAction: (Int) -> Unit,
    onToggleView: (Boolean) -> Unit,
    onCollapse: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(Metro.BottomHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { index, label ->
            val selected = index == selectedAction
            val hover = rememberHoverState()
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(
                        when {
                            selected -> Metro.BarItemSelected
                            hover.isHovered -> Metro.HoverWash
                            else -> Color.Transparent
                        },
                    )
                    .metroClickable(hover) { onAction(index) }
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Metro.BarText, maxLines = 1)
            }
        }

        Spacer(Modifier.weight(1f))

        Text("$itemCount elements", style = Metro.BarText)
        Spacer(Modifier.width(33.dp))
        BarIcon(MetroIcons.ListView, selected = listView) { onToggleView(true) }
        Spacer(Modifier.width(6.dp))
        BarIcon(MetroIcons.ImageView, selected = !listView) { onToggleView(false) }
        Spacer(Modifier.width(10.dp))
        BarIcon(MetroIcons.ChevronUp, selected = false, iconSize = 11.dp, onClick = onCollapse)
        Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    selected: Boolean,
    iconSize: Dp = 16.dp,
    onClick: () -> Unit,
) {
    val hover = rememberHoverState()
    Box(
        // Full-height like the other bar buttons, so the wash fills the strip.
        modifier = Modifier
            .size(38.dp, Metro.BottomHeight)
            .background(
                when {
                    selected -> Metro.IconItemSelected
                    hover.isHovered -> Metro.HoverWash
                    else -> Color.Transparent
                },
            )
            .metroClickable(hover, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon, iconSize, Metro.TextPrimary)
    }
}

// ---------------------------------------------------------------- helpers

/** A hover-highlighted clickable box used by the menu bar items. */
@Composable
fun MetroHoverBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val hover = rememberHoverState()
    Box(
        modifier = modifier
            .background(if (hover.isHovered) Metro.HoverWash else Color.Transparent)
            .metroClickable(hover, onClick = onClick),
        contentAlignment = contentAlignment,
    ) {
        content()
    }
}





