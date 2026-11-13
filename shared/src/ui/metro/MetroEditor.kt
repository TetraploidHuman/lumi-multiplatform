package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.selectionBackground
import org.tetraploid.lumimultiplatform.ui.design.tappable
import org.tetraploid.lumimultiplatform.ui.editor.CodeEditor
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/**
 * 编辑器页：顶部是当前项目的文件标签页，下方是代码编辑区。
 *
 * 布局与桌面 IDE 一致：标签条固定高度、横向滚动，编辑区占满剩余空间。
 * 还没有打开过项目时给出引导，而不是一张空标签条。
 */
@Composable
fun MetroEditorPane(state: MetroState, modifier: Modifier = Modifier) {
    val project = state.recentProject
    val files = state.projectFiles
    val active = state.activeFile

    // 编辑器的命令面是「编辑当前文件」：新建、保存、运行，以及跳转搜索。
    MetroPageScaffold(
        title = MetroPage.Editor.title,
        icon = MetroIcons.FileCode,
        modifier = modifier,
        buttons = listOf(
            MetroBarButton(
                icon = MetroIcons.Plus,
                size = 15.dp,
                enabled = project != null,
                onClick = { state.placeholder("新建文件") },
            ),
            MetroBarButton(
                icon = LumiIcons.Save,
                size = 16.dp,
                enabled = active != null,
                onClick = { state.placeholder("保存文件") },
            ),
            MetroBarButton(
                icon = LumiIcons.Run,
                size = 15.dp,
                enabled = active != null,
                dividerBefore = true,
                onClick = { state.placeholder("运行") },
            ),
            MetroBarButton(MetroIcons.Search, 18.dp) { state.placeholder("在文件中搜索") },
        ),
    ) {
        if (project == null || files.isEmpty()) {
            EditorEmptyState(project)
            return@MetroPageScaffold
        }

        FileTabStrip(
            projectName = project.name,
            files = files,
            activeName = state.activeFile?.name,
            onSelect = state::selectFile,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Metro.Divider.copy(alpha = 0.4f)))

        // 编辑区：CodeEditor 自己带行号槽与等宽字体，这里只负责占位。
        if (active != null) {
            CodeEditor(
                source = active.source,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            EditorStatusBar(projectName = project.name, file = active, fileCount = files.size)
        }
    }
}

/**
 * 文件标签条。
 *
 * 与 IDE 一样：每个标签显示文件名，选中项用内容区底色并加一条强调色下划线，
 * 未选中项用工具条底色。标签多了以后横向滚动。
 */
@Composable
private fun FileTabStrip(
    projectName: String,
    files: List<MetroProjectFile>,
    activeName: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.ToolBarHeight)
            .background(Metro.ChromeBg)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 项目名当作最左侧的分组标题，说明这些标签属于哪个项目。
        Text(
            text = projectName,
            style = Metro.BodyText.copy(color = Metro.TextMuted),
            modifier = Modifier.padding(start = 16.dp, end = 12.dp),
            maxLines = 1,
        )
        Box(Modifier.width(1.dp).height(20.dp).background(Metro.Divider.copy(alpha = 0.4f)))

        files.forEach { file ->
            FileTab(
                name = file.name,
                selected = file.name == activeName,
                onClick = { onSelect(file.name) },
            )
        }
    }
}

/** 单个文件标签。 */
@Composable
private fun FileTab(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = rememberInteractionState()
    val background = if (selected) Metro.ContentBg else interaction.selectionBackground(
        selected = false,
        selectedColor = Metro.ContentBg,
        hoverColor = Metro.HoverWash,
    )

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .tappable(interaction, background, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = name,
            style = Metro.BodyText.copy(
                color = if (selected) Metro.TextPrimary else Metro.TextSecondary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // 选中下划线：与 Pivot 的指示条同一语汇。
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) Metro.Accent else Color.Transparent),
        )
    }
}

/** 底部状态栏：项目、当前文件与文件数。 */
@Composable
private fun EditorStatusBar(projectName: String, file: MetroProjectFile, fileCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(Metro.ChromeBg)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$projectName / ${file.name}", style = Metro.TileLabel.copy(color = Metro.TextMuted), maxLines = 1)
        Spacer(Modifier.weight(1f))
        Text(
            text = "${file.extension.uppercase().ifEmpty { "TEXT" }} · $fileCount 个文件",
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
    }
}

/** 没有可编辑文件时的空状态。 */
@Composable
private fun EditorEmptyState(project: MetroProject?) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Metro.GridLeft, top = 16.dp, end = Metro.GridLeft),
    ) {
        Text("编辑器", style = Metro.StartGroupTitle)
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (project == null) {
                "还没有打开过项目。到「项目」页选一个项目开始。"
            } else {
                "「${project.name}」里还没有可编辑的文件。"
            },
            style = Metro.BodyText.copy(color = Metro.TextMuted),
        )
    }
}
