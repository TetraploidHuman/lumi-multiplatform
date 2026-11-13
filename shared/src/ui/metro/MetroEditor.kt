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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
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
    // 正在编辑哪个项目写在标题右侧，标签条因此只留文件名。
    MetroPageScaffold(
        title = MetroPage.Editor.title,
        subtitle = project?.name,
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
                onClick = state::saveActiveFile,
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
            files = files,
            activeName = state.activeFile?.name,
            onSelect = state::selectFile,
        )

        // 编辑区：按面板切换渲染方式。
        // 标签栏与代码区之间不画分割线：选中标签用代码区底色，
        // 两者连成一片，用户自然看出「这个标签对应下面这块代码」。
        if (active != null) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EditorPanelContent(state, active)
            }
            EditorBottomBar(
                panel = state.editorPanel,
                cursor = state.cursor,
                file = active,
                fileCount = files.size,
                onSelectPanel = state::selectPanel,
            )
        }
    }
}

/**
 * 可编辑的源码面板。
 *
 * [TextFieldValue] 需要是「受控」的：文件内容变了（切换标签、恢复已保存内容）
 * 就要重置文本域，但用户打字时不能重置，否则光标会跳到行首。
 * 因此用 `remember(file)` 记住每个文件自己的编辑状态，只在文件身份变化时重建。
 */
@Composable
private fun EditableSource(state: MetroState, file: MetroProjectFile) {
    var value: TextFieldValue by remember(file.name) {
        mutableStateOf(TextFieldValue(file.source, selection = TextRange(0)))
    }

    // 文件内容被外部改动（切换到该标签前从磁盘恢复）时同步进来。
    LaunchedEffect(file.source) {
        if (value.text != file.source) {
            value = value.copy(text = file.source, selection = TextRange(file.source.length))
        }
    }

    CodeEditor(
        value = value,
        onValueChange = { updated ->
            value = updated
            state.updateActiveSource(updated.text)
        },
        modifier = Modifier.fillMaxSize(),
        onCursorChange = state::moveCursor,
    )
}

/**
 * 编辑区内容：源码、语法树或字节码。
 *
 * 三者是同一份文件的不同呈现，因此共用同一块区域，切换时只换渲染。
 * 语法树与字节码目前是占位视图，等语言前端接进来后替换实现即可。
 */
@Composable
private fun EditorPanelContent(state: MetroState, file: MetroProjectFile) {
    when (state.editorPanel) {
        EditorPanel.Source -> EditableSource(state, file)

        EditorPanel.SyntaxTree -> PanelPlaceholder(
            title = "语法树",
            detail = "解析 ${file.name} 得到的抽象语法树将在这里展开。",
        )

        EditorPanel.Bytecode -> PanelPlaceholder(
            title = "字节码",
            detail = "编译 ${file.name} 得到的指令序列将在这里逐条列出。",
        )
    }
}

/** 尚未接入的面板：一句标题加一句说明，保持与编辑区相同的背景。 */
@Composable
private fun PanelPlaceholder(title: String, detail: String) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Metro.ContentBg)
            .padding(start = Metro.GridLeft, top = 16.dp, end = Metro.GridLeft),
    ) {
        Text(title, style = Metro.StartGroupTitle)
        Spacer(Modifier.height(6.dp))
        Text(detail, style = Metro.BodyText.copy(color = Metro.TextMuted))
    }
}

/**
 * 文件标签条。
 *
 * 与 IDE 一样：每个标签显示文件名，选中项用内容区底色并加一条强调色下划线，
 * 未选中项用工具条底色。标签多了以后横向滚动。
 *
 * 项目名不在这里重复——它已经写在标题栏上。
 */
@Composable
private fun FileTabStrip(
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
        files.forEach { file ->
            FileTab(
                name = file.name,
                selected = file.name == activeName,
                dirty = file.isDirty,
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
    dirty: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalLumiColors.current
    val interaction = rememberInteractionState()
    // 选中标签用代码区的底色：两者连成一片，标签与它下面的代码因此有了对应关系。
    val selectedBackground = colors.editorBackground
    val background = if (selected) selectedBackground else interaction.selectionBackground(
        selected = false,
        selectedColor = selectedBackground,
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
            // 有未保存改动时在文件名后加一个星号，与桌面 IDE 的约定一致。
            text = if (dirty) "$name *" else name,
            style = Metro.BodyText.copy(
                color = if (selected) colors.textPrimary else colors.textSecondary,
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

/**
 * 编辑器底部栏：左侧切换源码 / 语法树 / 字节码，右侧是光标位置与文件信息。
 *
 * 结构照搬文件浏览器的底部命令栏：左侧是可点的文字选项，当前项实心高亮；
 * 右侧是只读的状态文字与几个图标按钮。
 */
@Composable
private fun EditorBottomBar(
    panel: EditorPanel,
    cursor: EditorCursor,
    file: MetroProjectFile,
    fileCount: Int,
    onSelectPanel: (EditorPanel) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metro.BottomHeight)
            .background(Metro.ChromeBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧：三个面板，选中的一项保持实心底色。
        // 三个按钮等宽：中文标签长度不一，靠固定宽度而不是文字内边距定尺寸，
        // 否则「源码」「语法树」「字节码」会呈现三种宽度。
        EditorPanel.entries.forEach { entry ->
            MetroCell(
                modifier = Modifier.width(Metro.EditorPanelTabWidth).fillMaxHeight(),
                background = Metro.selectedBackground(entry == panel, Metro.BarItemSelected),
                onClick = { onSelectPanel(entry) },
            ) {
                Text(entry.label, style = Metro.BarText, maxLines = 1)
            }
        }

        Spacer(Modifier.weight(1f))

        // 右侧：光标行列、文件类型与文件数。
        Text(cursor.label, style = Metro.BarText, maxLines = 1)
        Spacer(Modifier.width(20.dp))
        Text(
            text = file.extension.uppercase().ifEmpty { "TEXT" },
            style = Metro.BarText.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "$fileCount 个文件",
            style = Metro.BarText.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
        Spacer(Modifier.width(16.dp))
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
