package org.tetraploid.lumimultiplatform.ui.design

/**
 * 界面语言。
 *
 * 只区分「用户选了哪一种」，不在这里存放文案——文案全部集中在 [LumiStrings]，
 * 这样新增一种语言时只需要多加一个实现，不必去各个界面里找字符串。
 */
enum class LumiLanguage {
    /** 跟随系统；取不到系统语言时退回英文。 */
    System,

    Chinese,

    English,
    ;

    /**
     * 解析成实际使用的语言。
     *
     * [systemIsChinese] 由平台层给出，因为「系统语言是什么」只有各平台自己知道。
     */
    fun resolve(systemIsChinese: Boolean): LumiLanguage = when (this) {
        System -> if (systemIsChinese) Chinese else English
        else -> this
    }
}

/**
 * 界面文案。
 *
 * 用一个接口而不是 map：少一个键在编译期就会报错，而不是运行到那一页才发现空白。
 *
 * 约定：
 * - 参数一律用命名实参传入，中文与英文的语序不同，靠名字对应最稳妥；
 * - 需要拼接的名字用占位参数（如 [deleteConfirmQuestion] 的 `name`），
 *   中文用「」，英文用引号，由各实现自己决定；
 * - 不在这里放「开发者日志」类文案——那些面向的是读代码的人。
 */
interface LumiStrings {

    /**
     * 这份文案是不是中文。
     *
     * 有些内容不是「一条一条的文案」，而是一整段按语言写好的文本
     * （内置示例的源码注释就是如此）。逐条枚举代价太高，
     * 因此留这个标记让调用方自己挑那一份。
     */
    val isChinese: Boolean

    // ---- 页面标题 -------------------------------------------------------

    val pageProjects: String
    val pageEditor: String
    val pageStartMenu: String
    val pageSettings: String
    val pageAbout: String

    // ---- 通用动作 -------------------------------------------------------

    val cancel: String
    val create: String
    val rename: String
    val delete: String
    val copy: String
    val close: String
    val search: String
    val refresh: String

    // ---- 设置页 ---------------------------------------------------------

    val settingsIntro: String
    val groupTheme: String
    val groupBrowsing: String
    val groupEditor: String
    val groupActions: String
    val groupLanguage: String
    val labelLanguage: String
    val labelLanguageHint: String
    val languageSystem: String
    val labelIndentWidth: String
    val labelIndentWidthHint: String
    val indentSpaces: (Int) -> String
    val labelAutoWrap: String
    val labelAutoWrapHint: String

    // ---- 浏览设置 -------------------------------------------------------

    val labelShowHiddenFiles: String
    val labelShowHiddenFilesHint: String
    val labelThumbnails: String
    val labelThumbnailsHint: String
    val labelCompactSpacing: String
    val labelCompactSpacingHint: String
    val labelConfirmDelete: String
    val labelConfirmDeleteHint: String

    // ---- 主题 -----------------------------------------------------------

    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val labelAccent: String
    val labelAccentHint: String

    // ---- 项目 -----------------------------------------------------------

    val newProjectTitle: String
    val labelProjectName: String
    val placeholderProjectName: String
    val labelTemplate: String
    val projectNameTaken: String
    val renameProjectTitle: String
    val importProjectTitle: String
    val importProjectHint: String
    val importLabel: String
    val importConflictHint: String
    val renameProjectHint: String
    val noProjectsYet: String
    val noProjectMatches: (String) -> String
    val searchProjectsHint: String
    val deleteProjectNote: String
    val startMenuPreviewTitle: String
    val startMenuPreviewHint: String
    val placeholderProjectNameShort: String
    val deleteConfirmTitle: String
    val deleteConfirmQuestion: (String) -> String
    val deleteIrreversible: String
    val untitledSummary: String
    val templateHelloSummary: String
    val templateMultiFileSummary: String
    val importUnparsable: String
    val importNoFiles: String
    val importedSummary: String

    // ---- 编辑器 ---------------------------------------------------------

    val newFileTitle: String
    val labelFileName: String
    val placeholderFileName: String
    val renameFileTitle: String
    val renameFileHint: String
    val fileNameTaken: String
    val newFileHint: String
    val exportProjectTitle: String
    val exportProjectHint: String
    val findPlaceholder: String
    val replacePlaceholder: String
    val replaceOne: String
    val replaceAll: String
    val noResults: String
    val editorEmptyTitle: String
    val editorEmptyHint: String
    val editorNoProject: String
    val editorProjectEmpty: (String) -> String
    val syntaxTreeTitle: String
    val syntaxTreePending: (String) -> String
    val bytecodePending: String
    val deleteTargetProject: (String) -> String
    val deleteTargetFile: (String) -> String

    // ---- 面板 -----------------------------------------------------------

    val panelSource: String
    val panelSyntaxTree: String
    val panelBytecode: String
    val sortByRecent: String
    val sortByName: String
    val justNow: String
    val minutesAgo: (Int) -> String
    val hoursAgo: (Int) -> String
    val yesterday: String
    val daysAgo: (Int) -> String
    val cursorPosition: (line: Int, column: Int) -> String
    val fileCount: (Int) -> String

    // ---- 提示 -----------------------------------------------------------

    val createdProject: (String) -> String
    val createdFile: (String) -> String
    val renamedTo: (String) -> String
    val deleted: (String) -> String
    val deletedProject: (String) -> String
    val imported: (String) -> String
    val saved: (String) -> String
    val replacedCount: (Int) -> String
    val alreadyAtFirstPage: String
    val newFolder: String
    val refreshed: String
    val runFailed: String
    val runFinished: (Int) -> String
    val copiedToClipboard: String
    val settingsReset: String
    val noProjectToExport: String

    // ---- 开始屏幕 -------------------------------------------------------

    val startGroupFeatures: String
    val startGroupProjects: String
    val tileProjects: String
    val tileEditor: String
    val tileStartMenu: String
    val tileSettings: String
    val tileAbout: String
    val tileFiles: String
    val tileWord: String
    val tileExcel: String
    val tileStore: String
    val tileTwitter: String
    val tileNvidia: String
    val tileNvidiaCaption: String
    val tileIntel: String
    val tileIntelCaption: String

    // ---- 关于 -----------------------------------------------------------

    val aboutTitle: String
    val aboutVersion: String
    val aboutDescription: String
}
