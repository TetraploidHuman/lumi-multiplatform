package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.painterResource
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LumiContrast
import org.tetraploid.lumimultiplatform.ui.design.animateLumiColorAsState
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState

/**
 * 开始屏幕图块，用朴素的 Row/Column 组合布局。
 *
 * 图块都是正方形（或由整数个正方形拼成的矩形），所以整个屏幕就是
 * 单位单元格的嵌套行列；需要强调的图块只是跨若干单位，没有任何坐标定位。
 *
 * [cols]/[rows] 是网格单位数，[gap] 是外层网格使用的间距。
 * 尺寸必须用与布局**同一个** gap 计算，否则图块会比单元格宽而被父级压缩——
 * 板面缩小时图块看起来被压扁就是这个原因。
 *
 * 图块是正方形或横跨整数个正方形的横向矩形，因此 [cols] 至少为 [rows]；
 * 竖长图块从不属于 Metro 的语汇，只会显示成一条多余的竖条。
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

    val interaction = rememberInteractionState()
    // 中性图块跟随主题强调色；品牌图块保留自己的颜色。
    val fill = tile.accent ?: LocalLumiColors.current.accent
    // 文字色同样由主题给出（MD3 的容器角色），品牌色才需要现场计算。
    val onTile = tile.accent
        ?.let { LumiContrast.onColor(it) }
        ?: LocalLumiColors.current.metro.onAccent
    Box(
        modifier = Modifier
            .size(
                width = unit * cols + gap * (cols - 1),
                height = unit * rows + gap * (rows - 1),
            )
            .background(fill)
            .metroClickable(interaction, onClick = onClick)
            .clipToBounds(),
    ) {
        when {
            tile.mosaic.isNotEmpty() -> MosaicContent(tile)
            else -> GlyphContent(tile, cols, rows, onTile)
        }

        tile.caption?.let { caption ->
            Text(
                text = caption,
                style = Metro.StartTileCaption.copy(color = onTile),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp),
            )
        }

        // 悬停薄膜淡入淡出，与磁贴的其余反馈节奏一致。
        val wash by animateLumiColorAsState(
            targetValue = if (interaction.hovered) Metro.TileHover else Color.Transparent,
            animationSpec = tween(durationMillis = 120),
            label = "tileWash",
        )
        Box(Modifier.fillMaxSize().background(wash))    }
}

@Composable
private fun GlyphContent(tile: MetroStartTile, cols: Int, rows: Int, onTile: Color) {
    val glyphSize = when {
        cols >= 3 && rows >= 2 -> 52.dp
        cols >= 2 && rows >= 2 -> 44.dp
        cols >= 2 -> 30.dp
        else -> 24.dp
    }
    Box(Modifier.fillMaxSize().padding(bottom = if (tile.caption != null) 14.dp else 0.dp)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (tile.icon != null) {
                MetroIcon(icon = tile.icon, size = glyphSize, tint = onTile)
            } else {
                Text(tile.label.take(1).uppercase(), style = Metro.StartGlyphLetter.copy(color = onTile))
            }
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
