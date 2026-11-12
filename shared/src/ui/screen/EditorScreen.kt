package org.tetraploid.lumimultiplatform.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.components.LumiCommand
import org.tetraploid.lumimultiplatform.ui.components.LumiCommandBar
import org.tetraploid.lumimultiplatform.ui.components.LumiDivider
import org.tetraploid.lumimultiplatform.ui.components.LumiDocumentTabs
import org.tetraploid.lumimultiplatform.ui.components.LumiFlyout
import org.tetraploid.lumimultiplatform.ui.components.LumiFlyoutItem
import org.tetraploid.lumimultiplatform.ui.components.LumiIconButton
import org.tetraploid.lumimultiplatform.ui.components.LumiOverflowButton
import org.tetraploid.lumimultiplatform.ui.components.LumiPivotItem
import org.tetraploid.lumimultiplatform.ui.components.LumiSegmented
import org.tetraploid.lumimultiplatform.ui.components.LumiStatusText
import org.tetraploid.lumimultiplatform.ui.design.LumiAccents
import org.tetraploid.lumimultiplatform.ui.design.LumiTheme
import org.tetraploid.lumimultiplatform.ui.design.LumiThemeMode
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiDimens
import org.tetraploid.lumimultiplatform.ui.editor.CodeEditor
import org.tetraploid.lumimultiplatform.ui.editor.FileListPanel
import org.tetraploid.lumimultiplatform.ui.editor.LumiDocument
import org.tetraploid.lumimultiplatform.ui.editor.LumiEditorState
import org.tetraploid.lumimultiplatform.ui.editor.OutputPanel
import org.tetraploid.lumimultiplatform.ui.editor.rememberLumiEditorState
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcons

/** 三种布局档位，[label] 是状态栏里显示的名字。 */
private enum class LayoutMode(val label: String) {
    Expanded("宽屏布局"),
    Medium("中屏布局"),
    Compact("紧凑布局"),
}

/** 由可用宽度选择布局。 */
private fun layoutModeFor(width: Dp): LayoutMode = when {
    width >= 1120.dp -> LayoutMode.Expanded
    width >= 760.dp -> LayoutMode.Medium
    else -> LayoutMode.Compact
}

@Composable
fun EditorScreen(
    state: LumiEditorState = rememberLumiEditorState(),
) {
    LumiTheme(themeMode = state.themeMode, accent = state.accentHex?.let { Color(it) }) {
        EditorContent(state = state)
    }
}

@Composable
private fun EditorContent(state: LumiEditorState) {
    val colors = LocalLumiColors.current
    val dimens = LocalLumiDimens.current

    var overflowExpanded by remember { mutableStateOf(false) }
    val activeDocument = state.activeDocument

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        val mode = layoutModeFor(maxWidth)

        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            EditorCommandBar(
                state = state,
                mode = mode,
                activeDocument = activeDocument,
                overflowExpanded = overflowExpanded,
                onOverflowChange = { overflowExpanded = it },
            )

            if (activeDocument != null) {
                LumiDocumentTabs(
                    items = state.documents.map { document ->
                        LumiPivotItem(
                            key = document.id,
                            title = document.name,
                            badge = if (document.isDirty) "*" else null,
                            accentBadge = document.isDirty,
                        )
                    },
                    selectedKey = state.activeDocumentId.orEmpty(),
                    onSelect = { state.activeDocumentId = it },
                    onClose = state::close,
                )
            }
            LumiDivider()

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // 宽屏停靠整个面板；中屏先给一条图标轨道，再按需展开面板。
                when {
                    mode == LayoutMode.Expanded && state.isNavVisible -> {
                        state.DocumentPane(dimens.navPaneWidth.dp)
                        LumiDivider(vertical = true)
                    }

                    mode == LayoutMode.Medium -> {
                        NavRail(state = state, expanded = state.isNavVisible)
                        LumiDivider(vertical = true)
                        if (state.isNavVisible) {
                            state.DocumentPane(240.dp)
                            LumiDivider(vertical = true)
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (activeDocument != null) {
                            CodeEditor(source = activeDocument.text)
                        } else {
                            EmptyEditor()
                        }
                    }
                    if (state.isOutputVisible) {
                        LumiDivider()
                        OutputPanel(
                            state = state,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (mode == LayoutMode.Compact) 200.dp else 220.dp),
                        )
                    }
                }
            }

            LumiStatusBar(state = state, mode = mode)
        }

        if (mode == LayoutMode.Compact && state.isDrawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable { state.isDrawerOpen = false },
            )
            state.DocumentPane(
                width = 280.dp,
                modifier = Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                onSelect = {
                    state.activeDocumentId = it
                    state.isDrawerOpen = false
                },
            )
        }
    }
}

/** 顶部命令栏及其溢出菜单。 */
@Composable
private fun EditorCommandBar(
    state: LumiEditorState,
    mode: LayoutMode,
    activeDocument: LumiDocument?,
    overflowExpanded: Boolean,
    onOverflowChange: (Boolean) -> Unit,
) {
    LumiCommandBar(
        onNavigationClick = {
            if (mode == LayoutMode.Compact) {
                state.isDrawerOpen = !state.isDrawerOpen
            } else {
                state.isNavVisible = !state.isNavVisible
            }
        },
        canGoBack = state.documents.size > 1,
        onBackClick = { state.isOutputVisible = !state.isOutputVisible },
        breadcrumb = activeDocument?.path ?: listOf("Lumi"),
        commands = listOf(
            LumiCommand(
                icon = LumiIcons.Save,
                label = "保存",
                onClick = state::saveActive,
                enabled = activeDocument != null,
            ),
            LumiCommand(
                icon = LumiIcons.Build,
                label = "编译",
                onClick = state::compileActive,
                enabled = state.canRun,
            ),
            LumiCommand(
                icon = LumiIcons.Run,
                label = "运行",
                onClick = state::runActive,
                enabled = state.canRun,
                primary = true,
            ),
        ),
        overflow = {
            LumiOverflowButton(expanded = overflowExpanded) {
                onOverflowChange(true)
            }
            LumiFlyout(
                expanded = overflowExpanded,
                onDismissRequest = { onOverflowChange(false) },
                minWidth = 260,
            ) {
                LumiFlyoutItem("清空输出", onClick = {
                    state.clearOutput()
                    onOverflowChange(false)
                })
                LumiFlyoutItem("显示/隐藏输出面板", onClick = {
                    state.isOutputVisible = !state.isOutputVisible
                    onOverflowChange(false)
                })
                LumiDivider()
                FlyoutSectionLabel("外观")
                LumiSegmented(
                    options = LumiThemeMode.entries,
                    selected = state.themeMode,
                    onSelect = { state.themeMode = it },
                    label = { themeMode ->
                        when (themeMode) {
                            LumiThemeMode.System -> "跟随"
                            LumiThemeMode.Light -> "浅色"
                            LumiThemeMode.Dark -> "深色"
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                FlyoutSectionLabel("强调色")
                AccentPicker(state = state)
                LumiDivider()
                LumiFlyoutItem("关于 Lumi", onClick = { onOverflowChange(false) })
            }
        },
    )
}

/** 浮出菜单里的一组小标题。 */
@Composable
private fun FlyoutSectionLabel(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumiStatusText(text, modifier = Modifier.weight(1f))
    }
}

/** 文档列表面板；选中行为可以由调用方接管。 */
@Composable
private fun LumiEditorState.DocumentPane(
    width: Dp,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit = { activeDocumentId = it },
) {
    FileListPanel(
        documents = documents,
        activeId = activeDocumentId,
        onSelect = onSelect,
        modifier = modifier.width(width),
    )
}

@Composable
private fun NavRail(
    state: LumiEditorState,
    expanded: Boolean,
) {
    val colors = LocalLumiColors.current
    Column(
        modifier = Modifier.width(48.dp).fillMaxHeight().background(colors.layer),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        LumiIconButton(
            icon = LumiIcons.Folder,
            contentDescription = "文件",
            onClick = { state.isNavVisible = !expanded },
        )
        LumiIconButton(
            icon = LumiIcons.Console,
            contentDescription = "输出",
            onClick = { state.isOutputVisible = true },
        )
        LumiIconButton(
            icon = LumiIcons.Star,
            contentDescription = "示例",
            onClick = {},
        )
        LumiIconButton(
            icon = LumiIcons.Settings,
            contentDescription = "设置",
            onClick = {},
        )
        Spacer(Modifier.weight(1f))
        LumiIconButton(
            icon = LumiIcons.Info,
            contentDescription = "关于",
            onClick = {},
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AccentPicker(state: LumiEditorState) {
    val colors = LocalLumiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumiAccents.All.forEach { accent ->
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(20.dp)
                    .background(accent)
                    .clickable { state.accentHex = accent.value.toLong() },
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(20.dp)
                .background(colors.layerAlt)
                .clickable { state.accentHex = null },
        )
    }
}

@Composable
private fun LumiStatusBar(
    state: LumiEditorState,
    mode: LayoutMode,
) {
    val colors = LocalLumiColors.current
    val dimens = LocalLumiDimens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimens.statusBarHeight.dp)
            .background(colors.layer)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LumiStatusText(state.lastRunSummary ?: "就绪", accent = state.lastRunSummary != null)
        Spacer(Modifier.weight(1f))
        LumiStatusText("${state.documents.size} 个文件")
        LumiStatusText(mode.label)
        LumiStatusText("Lumi 0.1")
    }
}

@Composable
private fun EmptyEditor() {
    val colors = LocalLumiColors.current
    val typography = MaterialTheme.typography
    Box(
        modifier = Modifier.fillMaxSize().background(colors.editorBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.text.BasicText(
                text = "没有打开的文件",
                style = typography.titleLarge.copy(color = colors.textSecondary),
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.text.BasicText(
                text = "从左侧导航选择文件开始。",
                style = typography.bodyMedium.copy(color = colors.textTertiary),
            )
        }
    }
}
