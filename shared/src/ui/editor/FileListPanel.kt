package org.tetraploid.lumimultiplatform.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.components.LumiDivider
import org.tetraploid.lumimultiplatform.ui.components.LumiGroupHeader
import org.tetraploid.lumimultiplatform.ui.components.LumiListItem
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/**
 * 侧边导航：与截图里的资源管理器一致——项目标题、分组、强调色选中条。
 */
@Composable
fun FileListPanel(
    documents: List<LumiDocument>,
    activeId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.layer)
            .verticalScroll(scrollState),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "LUMI SAMPLES",
                style = typography.captionStrong.copy(color = colors.textTertiary),
            )
            Spacer(Modifier.weight(1f))
            LumiIcon(
                icon = LumiIcons.Folder,
                contentDescription = null,
                tint = colors.textTertiary,
            )
        }

        LumiGroupHeader(title = "源文件", expanded = true, onToggle = {})
        documents.forEach { document ->
            LumiListItem(
                text = document.name,
                subtitle = document.path.dropLast(1).joinToString(" / "),
                selected = document.id == activeId,
                onClick = { onSelect(document.id) },
                leading = {
                    LumiIcon(
                        icon = LumiIcons.File,
                        contentDescription = null,
                        tint = if (document.id == activeId) colors.accent else colors.textTertiary,
                    )
                },
                trailing = if (document.isDirty) {
                    {
                        BasicText(
                            text = "*",
                            style = typography.body.copy(color = colors.accent),
                        )
                    }
                } else {
                    null
                },
            )
        }

        Spacer(Modifier.height(8.dp))
        LumiDivider()
        LumiGroupHeader(title = "工具", expanded = true, onToggle = {})
        LumiListItem(
            text = "输出",
            onClick = {},
            leading = { LumiIcon(LumiIcons.Console, null, tint = colors.textTertiary) },
        )
        LumiListItem(
            text = "示例工程",
            onClick = {},
            leading = { LumiIcon(LumiIcons.Star, null, tint = colors.textTertiary) },
        )
        LumiListItem(
            text = "关于 Lumi",
            onClick = {},
            leading = { LumiIcon(LumiIcons.Info, null, tint = colors.textTertiary) },
        )

        Spacer(Modifier.height(8.dp))
        LumiDivider()
        Box(modifier = Modifier.padding(16.dp)) {
            BasicText(
                text = "Windows 10 Mobile 风格 · Compose Multiplatform",
                style = typography.caption.copy(color = colors.textTertiary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
