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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import org.tetraploid.lumimultiplatform.lumi.LumiIssue
import org.tetraploid.lumimultiplatform.lumi.LumiSeverity
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiTypography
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
    val s = LocalLumiStrings.current
    val project = state.recentProject
    val files = state.projectFiles
    val active = state.activeFile

    // 编辑器的命令面是「编辑当前文件」：新建、保存、运行，以及跳转搜索。
    // 正在编辑哪个项目写在标题右侧，标签条因此只留文件名。
    MetroPageScaffold(
        title = MetroPage.Editor.title(LocalLumiStrings.current),
        subtitle = project?.name,
        modifier = modifier,
        buttons = listOf(
            MetroBarButton(
                icon = MetroIcons.Plus,
                size = 15.dp,
                enabled = project != null,
                onClick = state::openNewFileDialog,
            ),
            MetroBarButton(
                icon = LumiIcons.Save,
                size = 16.dp,
                enabled = active != null,
                onClick = state::saveActiveFile,
            ),
            MetroBarButton(
                icon = MetroIcons.Edit,
                size = 15.dp,
                enabled = active != null,
                onClick = { active?.let { state.openRenameFileDialog(it.name) } },
            ),
            MetroBarButton(
                icon = MetroIcons.Delete,
                size = 15.dp,
                enabled = active != null,
                onClick = { active?.let { state.requestDeleteFile(it.name) } },
            ),
            MetroBarButton(
                icon = LumiIcons.Run,
                size = 15.dp,
                enabled = active != null,
                dividerBefore = true,
                onClick = state::runActiveFile,
            ),
            MetroBarButton(
                icon = MetroIcons.Search,
                size = 18.dp,
                onClick = { state.toggleFindBar() },
            ),
            MetroBarButton(
                icon = MetroIcons.Export,
                size = 15.dp,
                enabled = project != null,
                dividerBefore = true,
                onClick = state::openExportDialog,
            ),
        ),
    ) {
        if (project == null || files.isEmpty()) {
            EditorEmptyState(project, state::openNewFileDialog)
            return@MetroPageScaffold
        }

        FileTabStrip(
            files = files,
            activeName = state.activeFile?.name,
            onSelect = state::selectFile,
        )

        // 查找栏：贴在标签条下方，只在打开时占一行。
        if (state.findOpen) {
            FindBar(state)
        }

        // 编辑区：按面板切换渲染方式。
        // 标签栏与代码区之间不画分割线：选中标签用代码区底色，
        // 两者连成一片，用户自然看出「这个标签对应下面这块代码」。
        if (active != null) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EditorPanelContent(state, active)
            }
            // 运行输出：只在跑过之后出现，占一行高度，不抢编辑区。
            if (state.runOutput.isNotEmpty()) {
                RunOutputStrip(state.runOutput)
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
 * 删除确认对话框。
 *
 * 项目与文件共用这一个：状态层用 [PendingDelete] 区分要删的是什么，
 * 这里只负责把名字和后果说清楚。
 */
@Composable
internal fun FileDeleteConfirmDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    val pending = state.pendingDelete ?: return
    val label = when (pending) {
        is PendingDelete.Project -> s.deleteTargetProject(pending.name)
        is PendingDelete.File -> s.deleteTargetFile(pending.name)
    }

    MetroDialog(
        title = s.deleteConfirmTitle,
        confirmLabel = s.delete,
        onConfirm = state::confirmPendingDelete,
        onDismiss = state::dismissPendingDelete,
    ) {
        Text(s.deleteConfirmQuestion(label), style = Metro.BodyText)
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.deleteIrreversible,
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/**
 * 导出对话框：把项目的文本显示出来，并提供「复制」。
 *
 * 之所以不直接静默复制：用户需要看到导出成功、也需要能手动选取，
 * 尤其在没有剪贴板权限的浏览器里，显示文本是唯一可行的兜底。
 */
@Composable
internal fun ExportProjectDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    val text = state.exportText ?: return

    MetroDialog(
        title = s.exportProjectTitle,
        confirmLabel = s.copy,
        onConfirm = { state.copyExportToClipboard() },
        onDismiss = state::dismissExportDialog,
    ) {
        Text(
            text = s.exportProjectHint,
            style = Metro.BodyText.copy(color = Metro.TextSecondary),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = text,
                style = LocalLumiTypography.current.monoSmall.copy(
                    color = LocalLumiColors.current.textPrimary,
                ),
            )
        }
    }
}

/**
 * 文件重命名对话框。
 *
 * 与新建文件同一套组件与校验：名字为空或与别的文件重名时「重命名」不可点。
 */
@Composable
internal fun RenameFileDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    MetroDialog(
        title = s.renameFileTitle,
        confirmLabel = s.rename,
        onConfirm = state::confirmRenameFile,
        onDismiss = state::dismissRenameFileDialog,
        confirmEnabled = state.canRenameFile,
    ) {
        Text(s.labelFileName, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.renameFileDraft,
            onValueChange = state::updateRenameFileDraft,
            placeholder = s.placeholderFileName,
            onSubmit = state::confirmRenameFile,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.renameFileHint,
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/**
 * 查找／替换栏。
 *
 * 结构照搬桌面 IDE：一行放「查找框、计数、上一个/下一个、区分大小写、关闭」，
 * 第二行放「替换框、替换、全部替换」。用同一套 MetroTextField，
 * 因此外观与对话框里的输入框完全一致。
 */
@Composable
private fun FindBar(state: MetroState) {
    val s = LocalLumiStrings.current
    val colors = LocalLumiColors.current
    val matches = state.findMatches
    val current = if (state.findIndex in matches.indices) state.findIndex + 1 else 0

    Column(
        Modifier
            .fillMaxWidth()
            .background(Metro.ChromeBg)
            .padding(horizontal = Metro.GridLeft, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(220.dp)) {
                MetroTextField(
                    value = state.findQuery,
                    onValueChange = state::updateFindQuery,
                    placeholder = s.findPlaceholder,
                    onSubmit = { state.findNext() },
                )
            }
            Spacer(Modifier.width(12.dp))
            // 计数：没有命中时明确说明，而不是留空让人以为卡住了。
            Text(
                text = when {
                    state.findQuery.isEmpty() -> ""
                    matches.isEmpty() -> s.noResults
                    else -> "$current / ${matches.size}"
                },
                style = Metro.TileLabel.copy(color = Metro.TextMuted),
            )
            Spacer(Modifier.width(12.dp))
            MetroBarButton(
                icon = MetroIcons.ChevronUp,
                size = 13.dp,
                onClick = { state.findNext(forward = false) },
            )
            MetroBarButton(
                icon = MetroIcons.ChevronDown,
                size = 13.dp,
                onClick = { state.findNext(forward = true) },
            )
            Spacer(Modifier.width(8.dp))
            // 区分大小写：开启时用强调色标出，与 IDE 的 Aa 按钮同一语义。
            Text(
                text = "Aa",
                style = Metro.BarText.copy(
                    color = if (state.findCaseSensitive) colors.accent else Metro.TextMuted,
                ),
                modifier = Modifier
                    .tappable(
                        rememberInteractionState(),
                        Metro.HoverWash,
                        onClick = state::toggleFindCaseSensitive,
                    )
                    .padding(horizontal = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            MetroBarButton(
                icon = MetroIcons.Close,
                size = 12.dp,
                onClick = state::closeFindBar,
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(220.dp)) {
                MetroTextField(
                    value = state.replaceWith,
                    onValueChange = state::updateReplaceWith,
                    placeholder = s.replacePlaceholder,
                    onSubmit = state::replaceCurrentMatch,
                )
            }
            Spacer(Modifier.width(12.dp))
            FindActionButton(s.replaceOne, enabled = state.findIndex >= 0) {
                state.replaceCurrentMatch()
            }
            Spacer(Modifier.width(8.dp))
            FindActionButton(s.replaceAll, enabled = matches.isNotEmpty()) {
                state.replaceAllMatches()
            }
        }
    }
}

/** 查找栏里的文字按钮：与对话框按钮同一套样式，但更紧凑。 */
@Composable
private fun FindActionButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = rememberInteractionState()
    Box(
        modifier = Modifier
            .height(28.dp)
            .tappable(
                interaction,
                if (enabled) Metro.HoverWash else Color.Transparent,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = Metro.BarText.copy(color = if (enabled) Metro.TextPrimary else Metro.TextMuted),
            maxLines = 1,
        )
    }
}

/**
 * 新建文件的对话框。
 *
 * 与新建项目同一套组件与校验规则：名字为空或与已有文件重名时「创建」不可点，
 * 下方一行说明原因。
 */
@Composable
internal fun NewFileDialog(state: MetroState) {
    val s = LocalLumiStrings.current
    MetroDialog(
        title = s.newFileTitle,
        confirmLabel = s.create,
        onConfirm = state::confirmNewFile,
        onDismiss = state::dismissNewFileDialog,
        confirmEnabled = state.canCreateFile,
    ) {
        Text(s.labelFileName, style = Metro.BodyText.copy(color = Metro.TextSecondary))
        Spacer(Modifier.height(6.dp))
        MetroTextField(
            value = state.newFileName,
            onValueChange = state::updateNewFileName,
            placeholder = s.placeholderFileName,
            onSubmit = state::confirmNewFile,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (state.newFileName.isNotBlank() && !state.canCreateFile) {
                s.fileNameTaken
            } else {
                s.newFileHint
            },
            style = Metro.TileLabel.copy(color = Metro.TextMuted),
        )
    }
}

/**
 * 运行输出条。
 *
 * 只显示最近一次运行的输出，高度固定三行并内部滚动：
 * 编辑器的主要面积属于代码，输出是辅助信息。
 */
@Composable
private fun RunOutputStrip(output: List<String>) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Metro.GridLeft, vertical = 6.dp),
    ) {
        output.forEach { line ->
            Text(
                text = line,
                style = typography.monoSmall.copy(color = colors.textPrimary),
                maxLines = 1,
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

    // 文件内容被外部改动（切换到该标签前从磁盘恢复，或替换操作改了文本）时同步进来。
    LaunchedEffect(file.source) {
        if (value.text != file.source) {
            value = value.copy(text = file.source, selection = TextRange(file.source.length))
        }
    }

    // 查找栏发出的跳转：把命中的区间设成选区，文本域因此会滚动过去。
    LaunchedEffect(state.findSelection) {
        val target = state.findSelection ?: return@LaunchedEffect
        val text = file.source
        val start = target.start.coerceIn(0, text.length)
        val end = target.end.coerceIn(start, text.length)
        value = value.copy(selection = TextRange(start, end))
        // 每次都清空，同一条命中连按「下一个」也能重新触发定位。
        state.consumeFindSelection()
    }

    CodeEditor(
        value = value,
        onValueChange = { updated ->
            value = updated
            state.updateActiveSource(updated.text)
            state.updateSelection(updated.selection.min..updated.selection.max)
        },
        modifier = Modifier.fillMaxSize(),
        // 查找栏没打开时两个参数都是「空」，变换因此与加高亮之前完全一致。
        findMatches = state.findMatches,
        currentMatch = state.findIndex,
        softWrap = state.softWrap,
        onCursorChange = state::moveCursor,
    )
}

/**
 * 编辑区内容：源码、语法树或字节码。
 *
 * 三者是同一份文件的不同呈现，共用同一块区域，切换时只换渲染。
 * 后两者由 Lumi 编译器产出，切换过去时才计算（见 [MetroState.selectPanel]）。
 */
@Composable
private fun EditorPanelContent(state: MetroState, file: MetroProjectFile) {
    val s = LocalLumiStrings.current
    when (state.editorPanel) {
        EditorPanel.Source -> EditableSource(state, file)

        EditorPanel.SyntaxTree -> CompiledTextView(
            title = s.syntaxTreeTitle,
            text = state.syntaxTree,
            pending = s.syntaxTreePending(file.name),
            issues = state.issues,
        )

        EditorPanel.Bytecode -> CompiledTextView(
            title = s.panelBytecode,
            text = state.bytecode,
            pending = s.bytecodePending,
            issues = state.issues,
        )
    }
}

/**
 * 编译器产物的只读视图：语法树与字节码共用。
 *
 * 两者都是编译器打出的一段文本，因此结构与配色完全一致；
 * [text] 为 null 时说明还没算过或算不出来，此时给出 [pending] 说明原因，
 * 并在下方列出诊断，用户知道「为什么这里是空的」。
 */
@Composable
private fun CompiledTextView(
    title: String,
    text: String?,
    pending: String,
    issues: List<LumiIssue>,
) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.editorBackground)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = title,
            style = Metro.StartGroupTitle,
            modifier = Modifier.padding(start = Metro.GridLeft, top = 12.dp),
        )
        Spacer(Modifier.height(8.dp))

        Text(
            text = text ?: pending,
            style = typography.mono.copy(color = colors.syntax.plain),
            modifier = Modifier.padding(horizontal = Metro.GridLeft, vertical = 4.dp),
        )

        if (issues.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            IssueList(issues)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 诊断列表：级别决定颜色，位置用等宽字体对齐。 */
@Composable
private fun IssueList(issues: List<LumiIssue>) {
    val colors = LocalLumiColors.current
    val typography = LocalLumiTypography.current

    Column(Modifier.padding(horizontal = Metro.GridLeft)) {
        issues.forEach { issue ->
            val tint = when (issue.severity) {
                LumiSeverity.Error -> colors.error
                LumiSeverity.Warning -> colors.warning
                LumiSeverity.Info -> colors.textSecondary
            }
            Text(
                text = issue.label,
                style = typography.monoSmall.copy(color = tint),
            )
            Spacer(Modifier.height(4.dp))
        }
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
    val s = LocalLumiStrings.current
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
                Text(entry.label(s), style = Metro.BarText, maxLines = 1)
            }
        }

        Spacer(Modifier.weight(1f))

        // 右侧：光标行列、文件类型与文件数。
        Text(cursor.label(s), style = Metro.BarText, maxLines = 1)
        Spacer(Modifier.width(20.dp))
        Text(
            text = file.extension.uppercase().ifEmpty { "TEXT" },
            style = Metro.BarText.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = s.fileCount(fileCount),
            style = Metro.BarText.copy(color = Metro.TextMuted),
            maxLines = 1,
        )
        Spacer(Modifier.width(16.dp))
    }
}

/** 没有可编辑文件时的空状态。 */
@Composable
private fun EditorEmptyState(project: MetroProject?, onCreateFile: () -> Unit) {
    val s = LocalLumiStrings.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Metro.GridLeft, top = 16.dp, end = Metro.GridLeft),
    ) {
        Text(s.pageEditor, style = Metro.StartGroupTitle)
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (project == null) {
                s.editorNoProject
            } else {
                s.editorProjectEmpty(project.name)
            },
            style = Metro.BodyText.copy(color = Metro.TextMuted),
        )

        // 项目是空的时，命令栏的加号之外再给一个显眼入口：
        // 否则用户会停在这一页不知道下一步做什么。
        if (project != null) {
            Spacer(Modifier.height(16.dp))
            EmptyStateCreateButton(onCreateFile)
        }
    }
}

/** 空状态里的「新建文件」按钮：文字按钮，与对话框的主按钮同一语汇。 */
@Composable
private fun EmptyStateCreateButton(onClick: () -> Unit) {
    val s = LocalLumiStrings.current
    val colors = LocalLumiColors.current
    val interaction = rememberInteractionState()

    Box(
        modifier = Modifier
            .height(32.dp)
            .tappable(interaction, colors.accent, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(s.newFileTitle, style = Metro.BodyText)
    }
}
