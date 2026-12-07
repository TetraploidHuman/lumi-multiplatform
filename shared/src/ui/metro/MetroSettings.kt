package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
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
import org.tetraploid.lumimultiplatform.ui.design.LumiLanguage
import org.tetraploid.lumimultiplatform.ui.design.LumiStrings
import org.tetraploid.lumimultiplatform.ui.design.LumiThemeMode
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings
import org.tetraploid.lumimultiplatform.ui.design.animateLumiColorAsState
import org.tetraploid.lumimultiplatform.ui.design.label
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
    val s = LocalLumiStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 16.dp),
    ) {
        Text(s.pageSettings, style = Metro.StartGroupTitle)
        Spacer(Modifier.height(4.dp))
        Text(
            s.settingsIntro,
            style = Metro.BodyText.copy(color = Metro.TextMuted),
        )
        Spacer(Modifier.height(16.dp))

        // 语言放在最前面：它决定下面每一行的文字，先选好再看更自然。
        SettingsGroup(s.groupLanguage) {
            Text(s.labelLanguage, style = Metro.BodyText)
            Spacer(Modifier.height(2.dp))
            Text(
                s.labelLanguageHint,
                style = Metro.TileLabel.copy(color = Metro.TextMuted),
                maxLines = 1,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
            ) {
                LanguageChoice.entries.forEach { choice ->
                    MetroSelectableChip(
                        label = choice.label(s),
                        selected = state.language == choice.value,
                        onClick = { state.updateLanguage(choice.value) },
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // 主题：它影响下面每一行的观感。
        SettingsGroup(s.groupTheme) {
            ThemeModeRows(state)
            Spacer(Modifier.height(8.dp))
            AccentRow(state)
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup(s.groupBrowsing) {
            MetroToggleRow(
                label = s.labelShowHiddenFiles,
                description = s.labelShowHiddenFilesHint,
                checked = state.showHiddenFiles,
                onCheckedChange = state::updateShowHiddenFiles,
            )
            MetroToggleRow(
                label = s.labelThumbnails,
                description = s.labelThumbnailsHint,
                checked = state.thumbnailsEnabled,
                onCheckedChange = state::updateThumbnailsEnabled,
            )
            MetroToggleRow(
                label = s.labelCompactSpacing,
                description = s.labelCompactSpacingHint,
                checked = state.compactSpacing,
                onCheckedChange = state::updateCompactSpacing,
            )
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup(s.groupEditor) {
            // 缩进宽度用三选一，而不是数字输入：2/4/8 覆盖了几乎所有习惯，
            // 而且一眼能看出当前是哪一档。
            Text(s.labelIndentWidth, style = Metro.BodyText)
            Spacer(Modifier.height(2.dp))
            Text(
                text = s.labelIndentWidthHint,
                style = Metro.TileLabel.copy(color = Metro.TextMuted),
                maxLines = 1,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
            ) {
                listOf(2, 4, 8).forEach { size ->
                    MetroSelectableChip(
                        label = s.indentSpaces(size),
                        selected = state.tabSize == size,
                        onClick = { state.updateTabSize(size) },
                    )
                }
            }
            MetroToggleRow(
                label = s.labelAutoWrap,
                description = s.labelAutoWrapHint,
                checked = state.softWrap,
                onCheckedChange = state::updateSoftWrap,
            )
        }

        Spacer(Modifier.height(20.dp))

        SettingsGroup(s.groupActions) {
            MetroToggleRow(
                label = s.labelConfirmDelete,
                description = s.labelConfirmDeleteHint,
                checked = state.confirmDelete,
                onCheckedChange = state::updateConfirmDelete,
            )
        }
    }
}

/**
 * 设置页里的语言三选一。
 *
 * 用一个小的枚举包装而不是直接遍历 [LumiLanguage]：`System` 的显示名
 * 随语言变化（中文界面写「跟随系统」、英文界面写 "System"），
 * 而枚举本身不该知道文案。
 */
internal enum class LanguageChoice(val value: LumiLanguage) {
    System(LumiLanguage.System),
    Chinese(LumiLanguage.Chinese),
    English(LumiLanguage.English),
    ;

    /** 在当前界面语言下的显示名。 */
    fun label(s: LumiStrings): String = when (this) {
        System -> s.languageSystem
        Chinese -> "中文"
        English -> "English"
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
    val s = LocalLumiStrings.current
    LumiThemeMode.entries.forEach { mode ->
        MetroSelectableRow(
            label = mode.label(s),
            selected = state.themeMode == mode,
            onClick = { state.updateThemeMode(mode) },
        )
    }
}

/** 强调色选择：一行色块，每块显示当前主题下的实际取值。当前色带一圈描边。 */
@Composable
private fun AccentRow(state: MetroState) {
    val s = LocalLumiStrings.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(s.labelAccent, style = Metro.BodyText)
            Spacer(Modifier.height(2.dp))
            Text(
                text = s.labelAccentHint,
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
 * 横排的单选项。
 *
 * 与 [MetroSelectableRow] 的区别是**不占满整行**：只按文字宽度排开，
 * 因此几个选项可以并排放在同一行里（语言、缩进宽度都用它）。
 * 整行的版本用于「一项一行」的情况（主题三选一）。
 */
@Composable
internal fun MetroSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 先取色：content 与 background 的 lambda 都不在组合作用域内。
    val fill = Metro.NavSelected
    val labelColor = if (selected) Metro.OnAccent else Metro.TextPrimary
    MetroCell(
        modifier = Modifier.height(34.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        background = { if (selected) fill else Color.Transparent },
        onClick = onClick,
    ) {
        Text(label, style = Metro.BodyText.copy(color = labelColor))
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
