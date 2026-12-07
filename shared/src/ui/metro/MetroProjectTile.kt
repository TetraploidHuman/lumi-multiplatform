package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings
import org.tetraploid.lumimultiplatform.ui.design.LumiContrast
import org.tetraploid.lumimultiplatform.ui.design.animateLumiColorAsState
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.tappable

/**
 * Windows 10 Mobile 风格的项目磁贴。
 *
 * 参考系统「开始屏幕」上的磁贴，而不是桌面软件的卡片。区别有四处，
 * 每一处都是为了贴合那套设计语言：
 *
 * 1. **纯色底板，没有边框与阴影**。Metro 的磁贴是一个实心色块，
 *    信息直接印在色块上，不靠描边或投影区分层次。
 * 2. **内容左上角对齐，而不是居中**。系统磁贴里的图标与文字都贴左上，
 *    右侧大面积留白，这是 Metro 排版最鲜明的特征。
 * 3. **没有顶部色带**。磁贴本身就是那块颜色，再叠一条色带就成了卡片装饰。
 * 4. **按下时整块轻微下沉**（缩放 0.98），松开弹回。系统磁贴的反馈是
 *    表面本身被按下，而不是出现涟漪或变亮。
 *
 * 尺寸沿用开始屏幕的单位栅格：[unit] 是一个正方形单位边长，磁贴用
 * [cols] x [rows] 个单位拼出来，因此和开始屏幕的图块节奏一致。
 */
@Composable
fun ProjectTile(
    project: MetroProject,
    unitHeight: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val interaction = rememberInteractionState()

    // 按下时轻微下沉：0.98 足够被感知，又不会让文字明显变小。
    val scale by animateFloatAsState(
        targetValue = if (interaction.pressed) 0.98f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "tilePress",
    )

    // 悬停薄膜：白色半透明覆盖层随悬停淡入淡出。
    val hoverWash by animateLumiColorAsState(
        targetValue = if (interaction.hovered) Metro.TileHover else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "tileWash",
    )

    // 磁贴底色就是当前主题的强调色，与导航选中行同源。
    //
    // 之前这里混了一点项目自带的颜色想保留区分度，结果反而把主题色洗成灰绿：
    // 项目色是蓝的，混进绿色里就是一团脏色。磁贴本身就是「这是项目」的信息，
    // 不需要靠色相再区分一次。
    val tileFill = Metro.AccentFill
    val onTile = Metro.OnAccent

    Box(
        modifier = modifier
            .height(unitHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(tileFill)
            // 悬停时叠一层白色薄膜，而不是换底色——磁贴的颜色是它的身份。
            // 薄膜淡入淡出，和按下缩放的节奏保持一致。
            .background(hoverWash)
            .clipToBounds()
            .tappable(interaction, Color.Transparent, onClick = onClick),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = project.name,
                    // 磁贴标题是版面里最重的一档，单行截断；
                    // 两行会让说明文字被挤出去，而项目名通常很短。
                    style = Metro.TileTitle.copy(color = onTile),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(5.dp))

            // 说明文字：弱于标题。
            //
            // 弱化量交给 LumiContrast.faded：它会在「看得出层次」与「仍然达标」
            // 之间自动取值，不会因为换了强调色就跌出 AA。
            Text(
                text = project.summary,
                style = Metro.TileBody.copy(color = LumiContrast.faded(onTile, tileFill, 0.10f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.weight(1f))

            // 底部一行元信息：字号与层次都更低，形成三级结构。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = project.languages,
                    style = Metro.TileMeta.copy(color = LumiContrast.faded(onTile, tileFill, 0.18f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = project.updatedLabel(LocalLumiStrings.current),
                    style = Metro.TileMeta.copy(color = LumiContrast.faded(onTile, tileFill, 0.18f)),
                    maxLines = 1,
                )
            }
        }

        // 操作按钮压在最上层、右上角：不参与文字排版，因此不会把标题挤走。
        if (interaction.hovered) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp),
            ) {
                onRename?.let { TileAction(MetroIcons.Edit, onTile, tileFill, it) }
                onDelete?.let { TileAction(MetroIcons.Delete, onTile, tileFill, it) }
            }
        }
    }
}

/**
 * 磁贴上的图标按钮。
 *
 * 命中区做大到 22dp，但视觉上只是一个小图标：磁贴面积有限，
 * 常驻两个按钮会打断排版，因此只在悬停时出现。
 *
 * 前景与底衬都跟着磁贴底色走：固定的白图标压在白底上会消失。
 */
@Composable
private fun TileAction(
    icon: ImageVector,
    onTile: Color,
    tileFill: Color,
    onClick: () -> Unit,
) {
    val interaction = rememberInteractionState()
    Box(
        modifier = Modifier
            .size(22.dp)
            .tappable(interaction, Metro.tileActionWash(tileFill), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MetroIcon(icon = icon, size = 12.dp, tint = onTile)
    }
}
