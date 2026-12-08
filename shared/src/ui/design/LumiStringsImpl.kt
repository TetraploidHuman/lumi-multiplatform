package org.tetraploid.lumimultiplatform.ui.design

/**
 * 中文文案。
 *
 * 中文句子里嵌变量时用「」把名字括起来，读起来比加空格自然；
 * 英文那边对应地用引号。
 */
internal object ChineseStrings : LumiStrings {

    override val isChinese = true

    override val pageProjects = "项目"
    override val pageEditor = "编辑器"
    override val pageStartMenu = "开始菜单"
    override val pageSettings = "设置"
    override val pageAbout = "关于"

    override val cancel = "取消"
    override val create = "创建"
    override val rename = "重命名"
    override val delete = "删除"
    override val copy = "复制"
    override val close = "关闭"
    override val search = "搜索"
    override val refresh = "刷新"

    override val settingsIntro = "外观与浏览行为。改动立即生效并会保存。"
    override val groupTheme = "主题"
    override val groupBrowsing = "浏览"
    override val groupEditor = "编辑器"
    override val groupActions = "操作"
    override val groupLanguage = "语言"
    override val labelLanguage = "界面语言"
    override val labelLanguageHint = "更改后立即生效"
    override val languageSystem = "跟随系统"
    override val labelIndentWidth = "缩进宽度"
    override val labelIndentWidthHint = "按 Tab 与自动缩进使用的空格数"
    override val indentSpaces: (Int) -> String = { count -> "$count 个空格" }
    override val labelAutoWrap = "自动折行"
    override val labelAutoWrapHint = "长行折到下一行显示，而不是横向滚动"

    override val labelShowHiddenFiles = "显示隐藏文件"
    override val labelShowHiddenFilesHint = "在网格中显示以点开头的条目"
    override val labelThumbnails = "缩略图预览"
    override val labelThumbnailsHint = "图片显示照片预览而不是类型图标"
    override val labelCompactSpacing = "紧凑排布"
    override val labelCompactSpacingHint = "缩小图块间距，一屏显示更多条目"
    override val labelConfirmDelete = "删除前确认"
    override val labelConfirmDeleteHint = "删除项目或文件时先弹出确认"

    override val themeSystem = "跟随系统"
    override val themeLight = "明亮"
    override val themeDark = "暗黑"
    override val labelAccent = "强调色"
    override val labelAccentHint = "选中项、开关与项目磁贴的颜色"

    override val newProjectTitle = "新建项目"
    override val labelProjectName = "项目名称"
    override val placeholderProjectName = "例如 lumi-samples"
    override val labelTemplate = "模板"
    override val projectNameTaken = "已经有同名项目。"
    override val renameProjectTitle = "重命名项目"
    override val importProjectTitle = "导入项目"
    override val importProjectHint = "粘贴导出的项目文本"
    override val importLabel = "导入"
    override val importConflictHint = "重名时会自动加上序号，不会覆盖已有项目。"
    override val renameProjectHint = "项目里的文件会一起保留。"
    override val noProjectsYet = "还没有项目。点右上角的加号新建一个。"
    override val noProjectMatches: (String) -> String = { q -> "没有匹配「$q」的项目。" }
    override val searchProjectsHint = "搜索项目名或说明"
    override val deleteProjectNote = "项目里的所有文件都会一起删除，此操作不可撤销。"
    override val startMenuPreviewTitle = "开始屏幕"
    override val startMenuPreviewHint = "开始屏幕是应用的入口，右侧的图块布局在这里预览。"
    override val placeholderProjectNameShort = "例如 demo"
    override val deleteConfirmTitle = "删除确认"
    override val deleteConfirmQuestion: (String) -> String = { name -> "确定要删除「$name」吗？" }
    override val deleteIrreversible = "此操作不可撤销。可以在设置页关闭「删除前确认」。"
    override val untitledSummary = "尚未添加说明。"
    override val templateHelloSummary = "一个最小可运行示例。"
    override val templateMultiFileSummary = "多文件示例：一个库模块与一个入口模块。"
    override val importUnparsable = "无法解析"
    override val importNoFiles = "项目里没有文件"
    override val importedSummary = "导入的项目。"

    override val newFileTitle = "新建文件"
    override val labelFileName = "文件名"
    override val placeholderFileName = "例如 main.lumi"
    override val renameFileTitle = "重命名文件"
    override val renameFileHint = "改名不会影响文件内容。"
    override val fileNameTaken = "已经有同名文件。"
    override val newFileHint = "会创建一个带 main 块的最小示例。"
    override val exportProjectTitle = "导出项目"
    override val exportProjectHint = "复制下面的文本即可分享这个项目。"
    override val findPlaceholder = "查找"
    override val replacePlaceholder = "替换为"
    override val replaceOne = "替换"
    override val replaceAll = "全部替换"
    override val noResults = "无结果"
    override val editorEmptyTitle = "这个项目还没有文件"
    override val editorEmptyHint = "新建一个文件开始写代码。"
    override val editorNoProject = "还没有打开过项目。到「项目」页选一个项目开始。"
    override val editorProjectEmpty: (String) -> String = { name -> "「$name」里还没有可编辑的文件。" }
    override val syntaxTreeTitle = "语法树"
    override val syntaxTreePending: (String) -> String = { name -> "切换到这一页时解析 $name。" }
    override val bytecodePending = "有语法或语义错误时无法生成字节码。"
    override val deleteTargetProject: (String) -> String = { name -> "项目「$name」" }
    override val deleteTargetFile: (String) -> String = { name -> "文件「$name」" }

    override val panelSource = "源码"
    override val panelSyntaxTree = "语法树"
    override val panelBytecode = "字节码"
    override val sortByRecent = "按最近改动"
    override val sortByName = "按名称"
    override val justNow = "刚刚"
    override val minutesAgo: (Int) -> String = { n -> "$n 分钟前" }
    override val hoursAgo: (Int) -> String = { n -> "$n 小时前" }
    override val yesterday = "昨天"
    override val daysAgo: (Int) -> String = { n -> "$n 天前" }
    override val cursorPosition: (Int, Int) -> String = { line, column -> "行 $line，列 $column" }
    override val fileCount: (Int) -> String = { count -> "$count 个文件" }

    override val createdProject: (String) -> String = { name -> "已创建 $name" }
    override val createdFile: (String) -> String = { name -> "已创建 $name" }
    override val renamedTo: (String) -> String = { name -> "已重命名为 $name" }
    override val deleted: (String) -> String = { name -> "已删除 $name" }
    override val deletedProject: (String) -> String = { name -> "已删除项目 $name" }
    override val imported: (String) -> String = { name -> "已导入 $name" }
    override val saved: (String) -> String = { name -> "已保存 $name" }
    override val replacedCount: (Int) -> String = { count -> "已替换 $count 处" }
    override val alreadyAtFirstPage = "已经在起始页面"
    override val newFolder = "新建文件夹"
    override val refreshed = "已刷新"
    override val runFailed = "运行失败"
    override val runFinished: (Int) -> String = { exitCode -> "运行完成（退出码 $exitCode）" }
    override val copiedToClipboard = "已复制到剪贴板"
    override val settingsReset = "已恢复默认设置"
    override val noProjectToExport = "没有可导出的项目"

    override val startGroupFeatures = "功能"
    override val startGroupProjects = "项目"
    override val tileProjects = "项目"
    override val tileEditor = "编辑器"
    override val tileStartMenu = "开始菜单"
    override val tileSettings = "设置"
    override val tileAbout = "关于"
    override val tileFiles = "文件资源管理器"
    override val tileWord = "Word"
    override val tileExcel = "Excel"
    override val tileStore = "Store"
    override val tileTwitter = "Twitter"
    override val tileNvidia = "NVIDIA"
    override val tileNvidiaCaption = "NVIDIA Control"
    override val tileIntel = "Intel"
    override val tileIntelCaption = "英特尔"

    override val aboutTitle = "关于"
    override val aboutVersion = "版本 0.1 · Compose Multiplatform"
    override val aboutDescription =
        "一个用 Kotlin 与 Compose 复刻的 Windows 10 Mobile 风格界面：" +
            "包含开始屏幕、文件浏览器与 Lumi 语言编辑器。"
}

/**
 * 英文文案。
 *
 * 与中文逐条对应。句子里的变量用引号括起来，例如
 * `Delete "main.lumi"?`，这样即使名字里有空格也一眼看得出边界。
 */
internal object EnglishStrings : LumiStrings {

    override val isChinese = false

    override val pageProjects = "Projects"
    override val pageEditor = "Editor"
    override val pageStartMenu = "Start menu"
    override val pageSettings = "Settings"
    override val pageAbout = "About"

    override val cancel = "Cancel"
    override val create = "Create"
    override val rename = "Rename"
    override val delete = "Delete"
    override val copy = "Copy"
    override val close = "Close"
    override val search = "Search"
    override val refresh = "Refresh"

    override val settingsIntro = "Appearance and browsing. Changes apply and are saved immediately."
    override val groupTheme = "Theme"
    override val groupBrowsing = "Browsing"
    override val groupEditor = "Editor"
    override val groupActions = "Actions"
    override val groupLanguage = "Language"
    override val labelLanguage = "Interface language"
    override val labelLanguageHint = "Applies immediately"
    override val languageSystem = "System"
    override val labelIndentWidth = "Indent width"
    override val labelIndentWidthHint = "Spaces used by Tab and auto-indent"
    override val indentSpaces: (Int) -> String = { count -> if (count == 1) "1 space" else "$count spaces" }
    override val labelAutoWrap = "Wrap long lines"
    override val labelAutoWrapHint = "Wrap instead of scrolling sideways"

    override val labelShowHiddenFiles = "Show hidden files"
    override val labelShowHiddenFilesHint = "Show entries whose name starts with a dot"
    override val labelThumbnails = "Thumbnail previews"
    override val labelThumbnailsHint = "Show photos instead of type icons"
    override val labelCompactSpacing = "Compact layout"
    override val labelCompactSpacingHint = "Tighter gaps, more entries per screen"
    override val labelConfirmDelete = "Confirm before deleting"
    override val labelConfirmDeleteHint = "Ask before removing a project or file"

    override val themeSystem = "Use system setting"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val labelAccent = "Accent colour"
    override val labelAccentHint = "Selection rows, switches and project tiles"

    override val newProjectTitle = "New project"
    override val labelProjectName = "Project name"
    override val placeholderProjectName = "e.g. lumi-samples"
    override val labelTemplate = "Template"
    override val projectNameTaken = "A project with this name already exists."
    override val renameProjectTitle = "Rename project"
    override val importProjectTitle = "Import project"
    override val importProjectHint = "Paste an exported project"
    override val importLabel = "Import"
    override val importConflictHint = "A number is appended on conflict; nothing is overwritten."
    override val renameProjectHint = "The project's files are kept."
    override val noProjectsYet = "No projects yet. Create one with the + button."
    override val noProjectMatches: (String) -> String = { q -> "No projects match \"$q\"." }
    override val searchProjectsHint = "Search by name or description"
    override val deleteProjectNote = "All files in the project are deleted too. This cannot be undone."
    override val startMenuPreviewTitle = "Start screen"
    override val startMenuPreviewHint = "The start screen is the app's entry point; the tile layout is previewed here."
    override val placeholderProjectNameShort = "e.g. demo"
    override val deleteConfirmTitle = "Confirm deletion"
    override val deleteConfirmQuestion: (String) -> String = { name -> "Delete \"$name\"?" }
    override val deleteIrreversible =
        "This cannot be undone. You can turn off confirmation in Settings."
    override val untitledSummary = "No description yet."
    override val templateHelloSummary = "A minimal runnable example."
    override val templateMultiFileSummary = "Multi-file example: a library module and an entry module."
    override val importUnparsable = "Could not parse"
    override val importNoFiles = "The project has no files"
    override val importedSummary = "Imported project."

    override val newFileTitle = "New file"
    override val labelFileName = "File name"
    override val placeholderFileName = "e.g. main.lumi"
    override val renameFileTitle = "Rename file"
    override val renameFileHint = "The file's contents are unchanged."
    override val fileNameTaken = "A file with this name already exists."
    override val newFileHint = "Creates a minimal example with a main block."
    override val exportProjectTitle = "Export project"
    override val exportProjectHint = "Copy the text below to share this project."
    override val findPlaceholder = "Find"
    override val replacePlaceholder = "Replace with"
    override val replaceOne = "Replace"
    override val replaceAll = "Replace all"
    override val noResults = "No results"
    override val editorEmptyTitle = "This project has no files yet"
    override val editorEmptyHint = "Create a file to start writing code."
    override val editorNoProject = "No project opened yet. Pick one on the Projects page."
    override val editorProjectEmpty: (String) -> String = { name -> "\"$name\" has no editable files yet." }
    override val syntaxTreeTitle = "Syntax tree"
    override val syntaxTreePending: (String) -> String = { name -> "Parsed when you switch to this tab: $name" }
    override val bytecodePending = "Bytecode needs a file with no syntax or type errors."
    override val deleteTargetProject: (String) -> String = { name -> "project \"$name\"" }
    override val deleteTargetFile: (String) -> String = { name -> "file \"$name\"" }

    override val panelSource = "Source"
    override val panelSyntaxTree = "Syntax tree"
    override val panelBytecode = "Bytecode"
    override val sortByRecent = "Recently edited"
    override val sortByName = "Name"
    override val justNow = "just now"
    override val minutesAgo: (Int) -> String = { n -> if (n == 1) "1 minute ago" else "$n minutes ago" }
    override val hoursAgo: (Int) -> String = { n -> if (n == 1) "1 hour ago" else "$n hours ago" }
    override val yesterday = "yesterday"
    override val daysAgo: (Int) -> String = { n -> "$n days ago" }
    override val cursorPosition: (Int, Int) -> String = { line, column -> "Ln $line, Col $column" }
    override val fileCount: (Int) -> String = { count -> if (count == 1) "1 file" else "$count files" }

    override val createdProject: (String) -> String = { name -> "Created $name" }
    override val createdFile: (String) -> String = { name -> "Created $name" }
    override val renamedTo: (String) -> String = { name -> "Renamed to $name" }
    override val deleted: (String) -> String = { name -> "Deleted $name" }
    override val deletedProject: (String) -> String = { name -> "Deleted project $name" }
    override val imported: (String) -> String = { name -> "Imported $name" }
    override val saved: (String) -> String = { name -> "Saved $name" }
    override val replacedCount: (Int) -> String = { count ->
        if (count == 1) "Replaced 1 occurrence" else "Replaced $count occurrences"
    }
    override val alreadyAtFirstPage = "Already on the first page"
    override val newFolder = "New folder"
    override val refreshed = "Refreshed"
    override val runFailed = "Run failed"
    override val runFinished: (Int) -> String = { exitCode -> "Finished (exit code $exitCode)" }
    override val copiedToClipboard = "Copied to clipboard"
    override val settingsReset = "Settings reset to defaults"
    override val noProjectToExport = "Nothing to export"

    override val startGroupFeatures = "Features"
    override val startGroupProjects = "Projects"
    override val tileProjects = "Projects"
    override val tileEditor = "Editor"
    override val tileStartMenu = "Start menu"
    override val tileSettings = "Settings"
    override val tileAbout = "About"
    override val tileFiles = "File Explorer"
    override val tileWord = "Word"
    override val tileExcel = "Excel"
    override val tileStore = "Store"
    override val tileTwitter = "Twitter"
    override val tileNvidia = "NVIDIA"
    override val tileNvidiaCaption = "NVIDIA Control"
    override val tileIntel = "Intel"
    override val tileIntelCaption = "Intel"

    override val aboutTitle = "About"
    override val aboutVersion = "Version 0.1 · Compose Multiplatform"
    override val aboutDescription =
        "A Windows 10 Mobile style interface rebuilt with Kotlin and Compose: " +
            "a start screen, a file browser and an editor for the Lumi language."
}

/** 按语言取文案。 */
fun stringsFor(language: LumiLanguage): LumiStrings = when (language) {
    LumiLanguage.Chinese -> ChineseStrings
    LumiLanguage.English -> EnglishStrings
    // `resolve` 应当已经把 System 解掉了；万一漏了，退回英文而不是抛异常。
    LumiLanguage.System -> EnglishStrings
}
