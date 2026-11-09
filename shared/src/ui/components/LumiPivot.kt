package org.tetraploid.lumimultiplatform.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/**
 * 一个 Pivot 页签。头部可带计数或脏标记，内容由调用方负责。
 */
data class LumiPivotItem(
    val key: String,
    val title: String,
    val badge: String? = null,
    val accentBadge: Boolean = false,
)

/**
 * Windows 10 的 Pivot：横向页签 + 强调色下划线指示器。
 */
@Composable
fun LumiPivot(
    items: List<LumiPivotItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val dimens = LocalLumiDimens.current
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(dimens.pivotHeight.dp)
            .background(colors.layer)
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            PivotTab(
                item = item,
                selected = item.key == selectedKey,
                onClick = { onSelect(item.key) },
            )
        }
    }
}

@Composable
private fun PivotTab(
    item: LumiPivotItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val interaction = rememberLumiInteraction()

    val indicatorWidth by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "pivotIndicator",
    )

    Column(
        modifier = Modifier
            .height(40.dp)
            .background(if (selected) Color.Transparent else interaction.restingBackground())
            .clickable(
                interactionSource = interaction.source,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                text = item.title,
                style = (if (selected) typography.bodyStrong else typography.body).copy(
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.badge != null) {
                Box(
                    modifier = Modifier
                        .background(
                            if (item.accentBadge) colors.accent else colors.layerAlt,
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    BasicText(
                        text = item.badge,
                        style = typography.caption.copy(
                            color = if (item.accentBadge) colors.onAccent else colors.textSecondary,
                        ),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .height(2.dp)
                .width(24.dp)
                .background(
                    if (selected) colors.accent else colors.accent.copy(alpha = 0f),
                ),
        )
    }
}

/**
 * 侧边 Pivot（竖向变体），用于宽屏右侧停靠面板。
 */
@Composable
fun LumiVerticalPivot(
    items: List<LumiPivotItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(modifier = modifier.background(colors.layer)) {
        items.forEach { item ->
            val selected = item.key == selectedKey
            val interaction = rememberLumiInteraction()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(
                        if (selected) colors.accentSubtle else interaction.restingBackground(),
                    )
                    .clickable(
                        interactionSource = interaction.source,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(item.key) },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(if (selected) colors.accent else Color.Transparent),
                )
                BasicText(
                    text = item.title,
                    style = typography.captionStrong.copy(
                        color = if (selected) colors.accent else colors.textSecondary,
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

/**
 * 文件标签条：Pivot 的编辑器变体，带脏标记和关闭按钮。
 */
@Composable
fun LumiDocumentTabs(
    items: List<LumiPivotItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val dimens = LocalLumiDimens.current
    val typography = LocalLumiTypography.current
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(dimens.pivotHeight.dp)
            .background(colors.layer)
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = item.key == selectedKey
            val interaction = rememberLumiInteraction()
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(
                        if (selected) colors.surface else interaction.restingBackground(),
                    )
                    .clickable(
                        interactionSource = interaction.source,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(item.key) },
                    )
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text = item.title,
                    style = (if (selected) typography.bodyStrong else typography.body).copy(
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                    ),
                    maxLines = 1,
                )
                if (item.badge != null) {
                    BasicText(
                        text = item.badge,
                        style = typography.caption.copy(
                            color = if (item.accentBadge) colors.accent else colors.textTertiary,
                        ),
                    )
                }
                LumiIconButton(
                    icon = LumiIcons.Close,
                    contentDescription = "关闭",
                    onClick = { onClose(item.key) },
                    size = 28.dp,
                )
            }
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.divider))
        }
    }
}
