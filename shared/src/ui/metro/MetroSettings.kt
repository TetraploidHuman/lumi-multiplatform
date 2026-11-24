package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LumiAccents
import org.tetraploid.lumimultiplatform.ui.design.LumiThemeMode
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.animateLumiColorAsState
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState

/**
 * 设置页。
 *
 * 与文件网格并列：左侧仍是同一个亚克力导航面板，右侧换成一张居中的设置表。
 * 页面只有四行开关，全部状态都住在 [MetroState] 上，
 * 因此这里只负责把状态摆出来，没有自己的组合内状态。
 */
@Composable
fun MetroSettingsPane(state: MetroState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 16.dp),
    ) {
        Text("Settings", style = Metro.StartGroupTitle)
        Spacer(Modifier.height(4.dp))
        Text(
            "外观与浏览行为。改动立即生效并会保存。",
            style = Metro.BodyText.copy(color = Metro.TextMuted),
        )
        Spacer(Modifier.height(16.dp))

        // 主题放在最前面：它影响下面每一行的观感，先调好再看设置更自然。
        SettingsGroup("主题") {
            ThemeModeRows(state)
            Spacer(Modifier.height(8.dp))
            AccentRow(state)
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup("浏览") {
            MetroToggleRow(
                label = "显示隐藏文件",
                description = "在网格中显示以点开头的条目",
                checked = state.showHiddenFiles,
                onCheckedChange = state::updateShowHiddenFiles,
            )
            MetroToggleRow(
                label = "缩略图预览",
                description = "图片显示照片预览而不是类型图标",
                checked = state.thumbnailsEnabled,
                onCheckedChange = state::updateThumbnailsEnabled,
            )
            MetroToggleRow(
                label = "紧凑排布",
                description = "缩小图块间距，一屏显示更多条目",
                checked = state.compactSpacing,
                onCheckedChange = state::updateCompactSpacing,
            )
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup("编辑器") {
            // 缩进宽度用三选一，而不是数字输入：2/4/8 覆盖了几乎所有习惯，
            // 而且一眼能看出当前是哪一档。
            Text("缩进宽度", style = Metro.BodyText)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "按 Tab 与自动缩进使用的空格数",
                style = Metro.TileLabel.copy(color = Metro.TextMuted),
                maxLines = 1,
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
                listOf(2, 4, 8).forEach { size ->
                    MetroSelectableRow(
                        label = "$size 个空格",
                        selected = state.tabSize == size,
                        onClick = { state.updateTabSize(size) },
                    )
                }
            }
            MetroToggleRow(
                label = "自动折行",
                description = "长行折到下一行显示，而不是横向滚动",
                checked = state.softWrap,
                onCheckedChange = state::updateSoftWrap,
            )
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup("操作") {
            MetroToggleRow(
                label = "删除前确认",
                description = "删除项目或文件时先弹出确认",
                checked = state.confirmDelete,
                onCheckedChange = state::updateConfirmDelete,
            )
        }
    }
}

/** 一组设置，带一行小标题与 1dp 分隔线。 */
@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = Metro.StartGroupTitle.copy(color = Metro.TextSecondary),
        modifier = Modifier.padding(bottom = 6.dp),
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(Metro.Divider.copy(alpha = 0.4f)))
    content()
}

/**
 * 深浅色三选一。
 *
 * 用三行互斥选项而不是一个开关：主题有「跟随系统」这个第三态，
 * 开关表达不了，而且用户能一眼看出当前是哪一种。
 */
@Composable
private fun ThemeModeRows(state: MetroState) {
    LumiThemeMode.entries.forEach { mode ->
        MetroSelectableRow(
            label = mode.label,
            selected = state.themeMode == mode,
            onClick = { state.updateThemeMode(mode) },
        )
    }
}

/** 强调色选择：一行色块，每块显示当前主题下的实际取值。当前色带一圈描边。 */
@Composable
private fun AccentRow(state: MetroState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("强调色", style = Metro.BodyText)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "选中项、开关与项目磁贴的颜色",
                style = Metro.TileLabel.copy(color = Metro.TextMuted),
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(16.dp))
        Row {
            // 取容器角色，与界面里色块（选中行、磁贴）实际用的那一套一致。
            // 不能用 primary 角色：浅色主题下它是 tone 40 的偏深色，
            // 摆在这里会让人以为选出来是深色，实际用上却是 tone 90 的浅色。
            val isDark = LocalLumiColors.current.isDark
            LumiAccents.All.forEach { bucket ->
                AccentSwatch(
                    color = bucket.of(isDark, forContainer = true),
                    selected = state.accentColor == bucket,
                    onClick = { state.updateAccentColor(bucket) },
                )
            }
        }
    }
}

/** 一枚颜色样本。选中时外圈用文字色描边，在任何底色上都看得出来。 */
@Composable
private fun AccentSwatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val interaction = rememberInteractionState()
    val ring = if (selected) Metro.TextPrimary else Color.Transparent
    Box(
        modifier = Modifier
            .size(28.dp)
            .clickable(interactionSource = interaction.source, indication = null, onClick = onClick)
            .hoverable(interaction.source)
            .padding(3.dp)
            .background(ring)
            .padding(2.dp)
            .background(color),
    )
}

/**
 * 一行互斥选项：左侧标签，右侧一个选中标记。
 *
 * 与 [MetroToggleRow] 的区别在于它是单选，没有滑块；
 * 命中高度与开关一致，两种行摆在一起时节奏相同。
 */
@Composable
internal fun MetroSelectableRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 先取色：background lambda 不在组合作用域内。
    val fill = Metro.NavSelected
    // 选中时底色变成实心强调色，文字必须换成压在它上面的前景色。
    val labelColor = if (selected) Metro.OnAccent else Metro.TextPrimary
    MetroCell(
        modifier = Modifier.fillMaxWidth().height(40.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        background = {
            if (selected) fill else Color.Transparent
        },
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = Metro.BodyText.copy(color = labelColor))
        }
    }
}

/**
 * 一行开关。
 *
 * Metro 没有圆角滑块：轨道是一条直角实心条，打开时填强调色，
 * 滑块是落在轨道两端的小方块。整行可点，命中高度与导航条目一致。
 */
@Composable
private fun MetroToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    // 滑块位置跟着开关动画走，切换时不会瞬移。
    val slide by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "toggleSlide",
    )

    MetroCell(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = Metro.BodyText)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = Metro.TileLabel.copy(color = Metro.TextMuted),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(16.dp))
            ToggleTrack(checked = checked, slide = slide)
        }
    }
}

/** 直角开关轨道与滑块。 */
@Composable
private fun ToggleTrack(checked: Boolean, slide: Float) {
    val trackWidth = 40.dp
    val trackHeight = 18.dp
    // 滑块按轨道高度留出均匀内边距，并与轨道同心：
    // 12dp 的滑块放在 18dp 的轨道里只占三分之一，白色块看起来"只有一点点"，
    // 而且没有垂直居中时会贴着上边缘。取轨道高度减去两侧各 2dp。
    val inset = 2.dp
    val thumbSize = trackHeight - inset * 2
    // 滑块左右各距轨道边缘 [inset]，剩下的距离就是可移动行程。
    val travel = trackWidth - thumbSize - inset * 2

    // 轨道与滑块的颜色都跟着开关一起过渡，否则拨动时是一下子跳过去的。
    // 轨道用与导航选中行同一个蓝：开关的「开」是一种选中状态，
    // 用更灰的 Metro.Accent 会显得像个禁用控件。
    val track by animateLumiColorAsState(
        targetValue = if (checked) Metro.NavSelected else Metro.TileGlyphBg,
        animationSpec = tween(durationMillis = 140),
        label = "trackTint",
    )
    val thumb by animateLumiColorAsState(
        targetValue = if (checked) Metro.TextPrimary else Metro.TextMuted,
        animationSpec = tween(durationMillis = 140),
        label = "thumbTint",
    )

    Box(
        modifier = Modifier
            .size(width = trackWidth, height = trackHeight)
            .background(track),
        // 垂直居中交给容器，水平位置由滑块自己的偏移决定。
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = inset + travel * slide)
                .size(thumbSize)
                .background(thumb),
        )
    }
}
