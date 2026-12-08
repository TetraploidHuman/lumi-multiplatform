package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.tetraploid.lumimultiplatform.Clipboard
import org.tetraploid.lumimultiplatform.ProjectStorage
import org.tetraploid.lumimultiplatform.currentTimeMillis
import org.tetraploid.lumimultiplatform.systemPrefersChinese
import org.tetraploid.lumimultiplatform.lumi.LumiCompilerImpl
import org.tetraploid.lumimultiplatform.lumi.LumiIssue
import org.tetraploid.lumimultiplatform.lumi.LumiSource
import org.tetraploid.lumimultiplatform.ui.design.LumiAccents
import org.tetraploid.lumimultiplatform.ui.design.LumiEditorMetrics
import org.tetraploid.lumimultiplatform.ui.design.LumiLanguage
import org.tetraploid.lumimultiplatform.ui.design.LumiStrings
import org.tetraploid.lumimultiplatform.ui.design.LumiThemeMode
import org.tetraploid.lumimultiplatform.ui.design.stringsFor
import org.tetraploid.lumimultiplatform.ui.editor.FindMatch
import org.tetraploid.lumimultiplatform.ui.editor.findMatches as editorFindMatches
import org.tetraploid.lumimultiplatform.ui.editor.nextMatch
import org.tetraploid.lumimultiplatform.ui.editor.replaceAll

/**
 * 文件浏览器界面的状态。
 *
 * 有两层「导航」：
 * 1. 侧栏在页面之间切换（项目 / 编辑器 / 开始菜单 / 关于 / 设置）；
 * 2. 每个页面内部还有文件夹层级，面包屑与向上按钮都在这一层里行走。
 *
 * 页面用 [history] 记录访问顺序，标题栏的返回箭头沿它回退，
 * 因此「返回到上一个页面」不需要每个页面自己维护。
 */
@Stable
class MetroState(
    private val scope: CoroutineScope,
    /**
     * 项目存档。默认走平台存储；测试注入 [InMemoryProjectStore]，
     * 因此测试之间不会互相看到对方留下的项目。
     */
    private val store: ProjectStore = PlatformProjectStore,
) {

    /**
     * 当前语言下的文案。
     *
     * 状态层会产生提示文字（「已创建 xxx」），而它不是组合函数、拿不到
     * [org.tetraploid.lumimultiplatform.ui.design.LocalLumiStrings]，
     * 因此由界面层在语言变化时把这份文案推进来。
     *
     * **必须声明在其他字段之前**：项目列表在初始化时就要读摘要文案
     * （见 [loadStoredProjects]），若那时 `strings` 还没赋值就会拿到 null。
     */
    private var pushedStrings: LumiStrings? = null

    var strings: LumiStrings = stringsFor(LumiLanguage.English)
        private set

    /** 界面层在语言变化时调用，让状态层产出的提示也用上正确的语言。 */
    fun useStrings(value: LumiStrings) {
        strings = value
        pushedStrings = value
    }

    /** 按当前语言重新取一份文案；设置载入或语言切换后调用。 */
    private fun refreshStrings() {
        strings = pushedStrings ?: stringsFor(language.resolve(systemPrefersChinese()))
    }

    // ---- 页面 ------------------------------------------------------------

    /**
     * 页面访问栈。
     *
     * 用列表而不是单值，标题栏的返回箭头才有地方可回；
     * 栈底永远是进入时的页面，因此不会退到空。
     */
    private val history = mutableStateListOf(MetroPage.Projects)

    /** 当前页面。 */
    val page: MetroPage get() = history.last()

    /** 是否还能返回上一个页面。 */
    val canGoBackPage: Boolean get() = history.size > 1

    /** 切到 [next]；重复选同一页不产生历史记录。 */
    fun openPage(next: MetroPage) {
        if (next == page) return
        history += next
        dismissAllDialogs()
    }

    /** 返回上一个页面；已在栈底时说明原因。 */
    fun goBackPage() {
        if (!canGoBackPage) {
            toast(strings.alreadyAtFirstPage)
            return
        }
        history.removeAt(history.lastIndex)
    }

    // ---- 文件夹层级 ------------------------------------------------------

    /**
     * 项目卡片列表。
     *
     * 启动时从存储重建：每个项目一条 `project/<name>` 记录，
     * 文件内容仍在原来的 `项目名/文件名` 记录里。
     * 重建失败或存储为空时，退回一个「Hello Lumi」示例项目——
     * 只给一个，之后完全由用户创建。
     */
    private val projects = mutableStateListOf<MetroProject>().apply {
        addAll(loadStoredProjects())
    }

    val projectCards: List<MetroProject> get() = projects

    /**
     * 从存储重建项目列表。
     *
     * 每个项目一条 `project/<name>` 记录，记录本身就是完整快照
     * （含全部文件的当前内容）。读到 v1 时顺手重写成 v2，
     * 这样下次启动就不用再走兼容分支。
     */
    private fun loadStoredProjects(): List<MetroProject> {
        val loaded = store.keys("project/")
            .mapNotNull { key -> store.read(key)?.let { key to it } }
            .mapNotNull { (key, text) ->
                val decoded = decodeProject(text).getOrNull() ?: return@mapNotNull null
                // 旧的 v1 记录就地升级：读一次、写一次，之后都是 v2。
                if (!text.startsWith("$FORMAT_MAGIC\t$FORMAT_VERSION\n")) {
                    val upgraded = decoded.toProject(0)
                    store.write(key, encodeProject(upgraded))
                    upgraded
                } else {
                    decoded.toProject(0)
                }
            }

        if (loaded.isNotEmpty()) {
            removeLegacyFileRecords(loaded.map { it.name })
            return loaded
        }
        // 首次启动：给一个示例，之后不再注入默认项目。
        // 示例的卡片介绍与源码注释用语跟随界面语言。
        return listOf(MetroData.helloLumiProject(chinese = strings.isChinese))
    }

    /**
     * 删除旧版本遗留的「项目名/文件名」记录。
     *
     * v1 时代文件内容单独存一份，与项目快照重复。现在唯一权威是快照，
     * 这些记录既不会被读取也占空间，因此启动时清理一次。
     *
     * [knownProjectNames] 显式传入而不是读 `projects`：这个方法在
     * `projects` 的初始化过程中被调用，此时那个字段还没赋值。
     */
    private fun removeLegacyFileRecords(knownProjectNames: List<String>) {
        val owners = knownProjectNames.toSet()
        store.keys("").forEach { key ->
            if (key.startsWith("project/") || key.startsWith("settings/")) return@forEach
            // 只有「<已知项目名>/<文件名>」这种形状才删，避免误伤别的记录。
            val owner = key.substringBefore('/')
            if ('/' in key && owner in owners) store.remove(key)
        }
    }

    /** 把项目快照还原成运行时对象。[fallbackIndex] 用于挑选强调色。 */
    private fun ProjectSnapshot.toProject(fallbackIndex: Int): MetroProject = MetroProject(
        name = name,
        summary = summary.ifEmpty { strings.untitledSummary },
        languages = languages.ifEmpty { "Lumi" },
        updatedAt = updatedAt ?: currentTimeMillis(),
        accent = accent?.let(::colorFromArgbLong)
            ?: MetroData.projectAccents[fallbackIndex % MetroData.projectAccents.size],
        files = files.map { MetroProjectFile(it.name, it.source) },
    )

    /**
     * 把一个项目整体写回存储。
     *
     * 所有改动（新建、改名、增删文件、编辑内容）都走这里，
     * 因此不会出现「项目列表更新了但文件没跟上」的中间状态。
     */
    private fun persistProject(project: MetroProject) {
        store.write(projectStorageKey(project.name), encodeProject(project))
    }

    /** 删除一个项目的存档记录。 */
    private fun removePersistedProject(name: String) {
        store.remove(projectStorageKey(name))
    }

    /**
     * 把「最近改动时间」推到当前时刻。
     *
     * 卡片上的「3 分钟前」由它算出来，因此编辑内容也要更新它，
     * 否则用户改完代码回到项目页，看到的还是「昨天」。
     */
    private fun touch(project: MetroProject) {
        project.updatedAt = currentTimeMillis()
        persistProject(project)
    }

    /**
     * 新建项目的对话框是否打开，以及里面正在填写的名字。
     *
     * 对话框的状态住在状态层，界面只负责把它画出来；
     * 这样「加号 → 填名字 → 确认」是一条可测试的纯状态流。
     */
    var newProjectOpen by mutableStateOf(false)
        private set

    var newProjectName by mutableStateOf("")
        private set

    /** 新建项目时选中的模板。默认空项目：与「新建项目不带文件」的既有预期一致。 */
    var newProjectTemplate by mutableStateOf(MetroData.ProjectTemplate.Empty)
        private set

    /** 名字不能为空（去掉首尾空格后），也不能与已有项目重名。 */
    val canCreateProject: Boolean
        get() = newProjectName.trim().isNotEmpty() &&
            projects.none { it.name == newProjectName.trim() }

    fun openNewProjectDialog() {
        newProjectName = ""
        newProjectTemplate = MetroData.ProjectTemplate.Empty
        newProjectOpen = true
    }

    fun dismissNewProjectDialog() {
        newProjectOpen = false
        newProjectName = ""
    }

    fun updateNewProjectName(value: String) {
        newProjectName = value
    }

    fun updateNewProjectTemplate(value: MetroData.ProjectTemplate) {
        newProjectTemplate = value
    }

    /**
     * 用对话框里填好的名字与模板新建项目。
     *
     * 模板只提供初始文件，因此「空项目 / Hello Lumi / 多文件示例」共用这一条路径；
     * 名字非法时什么都不做（按钮此时也是禁用的）。
     */
    fun confirmNewProject() {
        if (!canCreateProject) return
        val name = newProjectName.trim()
        val template = newProjectTemplate
        val index = projects.size
        val files = template.files(name, chinese = strings.isChinese)
            .map { (fileName, source) -> MetroProjectFile(fileName, source) }
        val project = MetroProject(
            name = name,
            summary = when (template) {
                MetroData.ProjectTemplate.Empty -> strings.untitledSummary
                MetroData.ProjectTemplate.Hello -> strings.templateHelloSummary
                MetroData.ProjectTemplate.MultiFile -> strings.templateMultiFileSummary
            },
            languages = "Lumi",
            updatedAt = currentTimeMillis(),
            accent = MetroData.projectAccents[index % MetroData.projectAccents.size],
            files = files,
        )
        projects += project
        // 立刻落盘：新建项目也要能扛住一次重启。
        persistProject(project)
        dismissNewProjectDialog()
        toast(strings.createdProject(name))
    }

    /**
     * 最近一次打开的项目名，供「编辑器」页显示「进行中的项目」。
     *
     * 打开过项目就有值；退出项目不清空，因为编辑器页要展示的是「上次进行到哪」。
     */
    var lastOpenedProject by mutableStateOf<String?>(null)
        private set

    /** 最近打开的那个项目；尚未打开过任何项目时为 null。 */
    val recentProject: MetroProject?
        get() = lastOpenedProject?.let { name -> projects.firstOrNull { it.name == name } }

    // ---- 编辑器 ----------------------------------------------------------

    /** 当前项目里的全部文件，顺序即标签页顺序。 */
    val projectFiles: List<MetroProjectFile> get() = recentProject?.files.orEmpty()

    /** 编辑器当前选中的文件名；空表示还没选，此时看第一个。 */
    var activeFileId by mutableStateOf<String?>(null)

    /** 选中 [name] 对应的文件作为编辑目标。 */
    fun selectFile(name: String) {
        activeFileId = name
    }

    // ---- 新建文件 --------------------------------------------------------

    /**
     * 新建文件的对话框是否打开，以及里面正在填写的名字。
     *
     * 与新建项目同一套模式：状态在状态层，界面只负责画出来，
     * 「加号 → 填名字 → 确认」因此是一条可测试的状态流。
     */
    var newFileOpen by mutableStateOf(false)
        private set

    var newFileName by mutableStateOf("")
        private set

    /**
     * 名字不能为空、不能与当前项目里的文件重名，且必须已经打开一个项目。
     *
     * 最后一条容易漏：没有项目时没有可写入的位置，
     * 光看「名字是否重复」会得出「可以创建」的错误结论。
     */
    val canCreateFile: Boolean
        get() {
            if (recentProject == null) return false
            val candidate = newFileName.trim()
            if (candidate.isEmpty()) return false
            return projectFiles.none { it.name == candidate }
        }

    fun openNewFileDialog() {
        newFileName = ""
        newFileOpen = true
    }

    fun dismissNewFileDialog() {
        newFileOpen = false
        newFileName = ""
    }

    fun updateNewFileName(value: String) {
        newFileName = value
    }

    /**
     * 用对话框里填好的名字新建文件，并立刻切到它。
     *
     * 新文件给一段最小可运行的 Lumi 骨架：空标签页对用户没有帮助，
     * 而「有一个 main 块」正好是可以直接点运行的最小示例。
     */
    fun confirmNewFile() {
        if (!canCreateFile) return
        val project = recentProject ?: return
        val name = newFileName.trim()
        val file = MetroProjectFile(name, newFileTemplate(name))
        project.files += file
        activeFileId = name
        // 快照是唯一权威：加进列表之后整项目写一次就够了。
        persistProject(project)
        dismissNewFileDialog()
        toast(strings.createdProject(name))
    }

    /** 新文件的初始内容：一个能直接跑通的最小 Lumi 程序。 */
    private fun newFileTemplate(name: String): String {
        val moduleName = name.substringBefore('.').ifEmpty { "Main" }
            .replaceFirstChar { it.uppercase() }
        return """
            module $moduleName

            val main = {
                println("Hello, Lumi")
            }
        """.trimIndent()
    }

    /** 当前正在编辑的文件；未选择时退回第一个。 */
    val activeFile: MetroProjectFile?
        get() = projectFiles.firstOrNull { it.name == activeFileId } ?: projectFiles.firstOrNull()

    // ---- 文件改名与删除 ------------------------------------------------

    /** 正在改名的文件（null 表示对话框没打开），以及输入中的新名字。 */
    var renamingFile by mutableStateOf<String?>(null)
        private set

    var renameFileDraft by mutableStateOf("")
        private set

    /** 新名字非空、不与别的文件重名；改回原名也算合法但没必要拦着。 */
    val canRenameFile: Boolean
        get() {
            val original = renamingFile ?: return false
            val candidate = renameFileDraft.trim()
            if (candidate.isEmpty()) return false
            if (candidate == original) return false
            return projectFiles.none { it.name == candidate }
        }

    fun openRenameFileDialog(name: String) {
        renamingFile = name
        renameFileDraft = name
    }

    fun dismissRenameFileDialog() {
        renamingFile = null
        renameFileDraft = ""
    }

    fun updateRenameFileDraft(value: String) {
        renameFileDraft = value
    }

    /**
     * 改名：换掉文件对象并把它在列表里的位置保持不变。
     *
     * [MetroProjectFile.name] 是 val，因此这里是「用新名字重建一个文件、
     * 保留原内容与保存状态」，而不是原地改字段——这样名字一旦生成就不会再变，
     * 标签页与持久化的 key 也就不会悄悄错位。
     */
    fun confirmRenameFile() {
        if (!canRenameFile) return
        val project = recentProject ?: return
        val original = renamingFile ?: return
        val nextName = renameFileDraft.trim()

        val index = project.files.indexOfFirst { it.name == original }
        if (index < 0) {
            dismissRenameFileDialog()
            return
        }

        val old = project.files[index]
        val replacement = MetroProjectFile(nextName, old.source)
        if (!old.isDirty) replacement.markSaved()
        project.files[index] = replacement

        if (activeFileId == original) activeFileId = nextName
        // 文件改名后整个项目重写一遍：存档是快照格式，文件列表一变就得刷新它。
        persistProject(project)
        dismissRenameFileDialog()
        toast(strings.renamedTo(nextName))
    }

    /** 删除文件；删掉的正好是当前文件时把光标移到剩下的第一个。 */
    fun deleteFile(name: String) {
        val project = recentProject ?: return
        val index = project.files.indexOfFirst { it.name == name }
        if (index < 0) return

        project.files.removeAt(index)

        if (activeFileId == name) {
            activeFileId = project.files.firstOrNull()?.name
        }
        persistProject(project)
        toast(strings.deleted(name))
    }

    // ---- 项目改名与删除 ------------------------------------------------

    var renamingProject by mutableStateOf<String?>(null)
        private set

    var renameProjectDraft by mutableStateOf("")
        private set

    val canRenameProject: Boolean
        get() {
            val original = renamingProject ?: return false
            val candidate = renameProjectDraft.trim()
            if (candidate.isEmpty()) return false
            if (candidate == original) return false
            return projects.none { it.name == candidate }
        }

    fun openRenameProjectDialog(name: String) {
        renamingProject = name
        renameProjectDraft = name
    }

    fun dismissRenameProjectDialog() {
        renamingProject = null
        renameProjectDraft = ""
    }

    fun updateRenameProjectDraft(value: String) {
        renameProjectDraft = value
    }

    /**
     * 项目改名。
     *
     * [MetroProject.name] 是 val，因此用「构造一个新项目、搬进原文件列表」
     * 的方式替换。存档与文件记录的 key 都带项目名，因此要逐个搬过去。
     */
    fun confirmRenameProject() {
        if (!canRenameProject) return
        val original = renamingProject ?: return
        val nextName = renameProjectDraft.trim()

        val index = projects.indexOfFirst { it.name == original }
        if (index < 0) {
            dismissRenameProjectDialog()
            return
        }

        val old = projects[index]
        val replacement = MetroProject(
            name = nextName,
            summary = old.summary,
            languages = old.languages,
            updatedAt = currentTimeMillis(),
            accent = old.accent,
            files = old.files.toList(),
        )
        projects[index] = replacement

        // 快照的 key 带项目名，因此旧记录删掉、新名字写一份即可。
        removePersistedProject(original)
        persistProject(replacement)

        if (lastOpenedProject == original) lastOpenedProject = nextName
        dismissRenameProjectDialog()
        toast(strings.renamedTo(nextName))
    }

    /** 删除项目，连同它的存档记录。 */
    fun deleteProject(name: String) {
        val index = projects.indexOfFirst { it.name == name }
        if (index < 0) return
        val project = projects[index]

        // 先删旧版遗留的散文件记录（如果还有），再删快照本身。
        project.files.forEach { file -> store.remove(storageKey(project.name, file.name)) }
        removePersistedProject(project.name)
        projects.removeAt(index)

        // 删掉的正是当前项目时退回项目页，否则编辑器会停在一个不存在的项目上。
        if (lastOpenedProject == name) {
            lastOpenedProject = null
            activeFileId = null
            if (page == MetroPage.Editor) goBackPage()
        }
        toast(strings.deletedProject(name))
    }

    // ---- 导入与导出 ----------------------------------------------------

    /** 导入对话框是否打开，以及里面的文本与上一次的失败原因。 */
    var importOpen by mutableStateOf(false)
        private set

    var importText by mutableStateOf("")
        private set

    var importError by mutableStateOf<String?>(null)
        private set

    fun openImportDialog() {
        importText = ""
        importError = null
        importOpen = true
    }

    fun dismissImportDialog() {
        importOpen = false
        importText = ""
        importError = null
    }

    fun updateImportText(value: String) {
        importText = value
        importError = null
    }

    /**
     * 确认导入：解析文本，成功就建一个新项目并进入它。
     *
     * 重名时自动加后缀，而不是覆盖已有项目——导入不该有破坏性。
     */
    fun confirmImport() {
        val snapshot = decodeProject(importText).getOrElse { error ->
            importError = error.message ?: strings.importUnparsable
            return
        }
        // 导入是「把别人的项目搬进来」，空项目没有意义，因此这里单独拦一下。
        if (snapshot.files.isEmpty()) {
            importError = strings.importNoFiles
            return
        }

        val name = uniqueProjectName(snapshot.name)
        val project = MetroProject(
            name = name,
            // 导入文本里的元信息优先，缺省时才用兜底文案。
            summary = snapshot.summary.ifEmpty { strings.importedSummary },
            languages = snapshot.languages.ifEmpty { "Lumi" },
            updatedAt = snapshot.updatedAt ?: currentTimeMillis(),
            accent = snapshot.accent?.let(::colorFromArgbLong)
                ?: MetroData.projectAccents[projects.size % MetroData.projectAccents.size],
            files = snapshot.files.map { MetroProjectFile(it.name, it.source) },
        )
        projects += project

        // 导入的内容立刻落盘：快照就是全部内容，一条记录即可。
        persistProject(project)

        dismissImportDialog()
        enterProject(project)
        toast(strings.imported(name))
    }

    /** 重名时追加 ` 2`、` 3`…，直到不冲突。 */
    private fun uniqueProjectName(base: String): String {
        if (projects.none { it.name == base }) return base
        var suffix = 2
        while (projects.any { it.name == "$base $suffix" }) suffix++
        return "$base $suffix"
    }

    /** 当前项目导出后的文本；没有项目时为 null。 */
    fun exportActiveProject(): String? {
        val project = recentProject ?: return null
        // 导出的就是内存里这份（每次编辑都已写回快照），因此直接编码即可。
        return encodeProject(project)
    }

    /** 导出对话框的内容；null 表示对话框没打开。 */
    var exportText by mutableStateOf<String?>(null)
        private set

    fun openExportDialog() {
        val text = exportActiveProject()
        if (text == null) {
            toast(strings.noProjectToExport)
            return
        }
        exportText = text
    }

    fun dismissExportDialog() {
        exportText = null
    }

    /**
     * 关掉所有对话框。
     *
     * 对话框现在由全屏宿主统一渲染（见 `MetroDialogHost`），不会再随页面一起
     * 卸载。切页时必须主动清掉，否则上一页的「新建文件」会浮在新页面上。
     */
    fun dismissAllDialogs() {
        newProjectOpen = false
        newFileOpen = false
        renamingProject = null
        renamingFile = null
        importOpen = false
        exportText = null
        pendingDelete = null
    }

    /** 把导出文本复制到剪贴板并关闭对话框。 */
    fun copyExportToClipboard() {
        val text = exportText ?: return
        Clipboard.write(text)
        exportText = null
        toast(strings.copiedToClipboard)
    }


    /**
     * 编辑当前文件的内容。
     *
     * 每次改动都立刻落盘：数据量很小（几份源码），
     * 这样即使直接关掉窗口也不会丢失，不需要额外的「保存」动作才能持久化。
     * 文件自己的 [MetroProjectFile.isDirty] 仍然记录「是否保存过」，
     * 供状态栏与关闭提示使用。
     */
    fun updateActiveSource(text: String) {
        val file = activeFile ?: return
        file.source = text
        // 内容变了就把「最近改动」推到当前时刻，卡片上的「3 分钟前」才是真的。
        recentProject?.let { touch(it) } ?: persistActiveFile()
    }

    /** 把当前文件写进平台存储。 */
    fun saveActiveFile() {
        val file = activeFile ?: return
        persistActiveFile()
        file.markSaved()
        toast(strings.saved(file.name))
    }

    private fun persistActiveFile() {
        val project = recentProject ?: return
        // 存档是整项目的快照，文件内容本来就在里面。
        // 因此这里只写一条记录——不再单独存一份文件，避免两处不一致。
        persistProject(project)
    }

    /**
     * 旧版本遗留的「项目名/文件名」记录形状。
     *
     * 现在只用于清理：`deleteProject` 时顺手删掉同名的历史残留。
     * 新写入的代码不应再调用它。
     */
    private fun storageKey(project: String, file: String): String = "$project/$file"

    /**
     * 打开项目时确认文件内容就是最近一次保存的状态。
     *
     * 快照里已经带着内容，因此这里不需要再读存储；
     * 保留这个函数是为了维持「进入项目 → 内容就绪」的调用形状，
     * 同时把「未保存」标记清掉。
     */
    private fun restoreSavedSources(project: MetroProject) {
        project.files.forEach { it.markSaved() }
    }

    // ---- 编辑器的面板与光标 ----------------------------------------------

    /**
     * 底部栏左侧的三个视图：源码、语法树、字节码。
     *
     * 它们不是三个页面，而是同一份源码的三种呈现，因此用枚举而不是页面。
     * 当前只实现了源码视图，其余两种先给出占位内容。
     */
    var editorPanel by mutableStateOf(EditorPanel.Source)

    /**
     * 光标位置，由编辑区上报。
     *
     * 目前编辑区是静态渲染（没有真正的文本输入），因此这里保存的是
     * 「用户最后点到的那一行列」，由点击行号槽或文本时更新。
     */
    var cursor by mutableStateOf(EditorCursor(line = 1, column = 1))

    /** 光标移到某一行列；行列都从 1 开始。 */
    fun moveCursor(line: Int, column: Int) {
        cursor = EditorCursor(line = line.coerceAtLeast(1), column = column.coerceAtLeast(1))
    }

    fun selectPanel(panel: EditorPanel) {
        editorPanel = panel
        // 切到语法树/字节码时按需分析当前文件：等到真要看才编译，输入时不做无用功。
        if (panel != EditorPanel.Source) analyzeActiveFile()
    }

    // ---- 查找与替换 ------------------------------------------------------

    /** 查找栏是否展开。 */
    var findOpen by mutableStateOf(false)
        private set

    var findQuery by mutableStateOf("")
        private set

    var replaceWith by mutableStateOf("")
        private set

    /** 区分大小写开关。 */
    var findCaseSensitive by mutableStateOf(false)
        private set

    /** 当前选中的命中序号；-1 表示没有。 */
    var findIndex by mutableStateOf(-1)
        private set

    fun toggleFindBar() {
        findOpen = !findOpen
        if (!findOpen) {
            findQuery = ""
            replaceWith = ""
            findIndex = -1
        }
    }

    fun closeFindBar() {
        findOpen = false
        findQuery = ""
        replaceWith = ""
        findIndex = -1
    }

    fun updateFindQuery(value: String) {
        findQuery = value
        findIndex = -1
    }

    fun updateReplaceWith(value: String) {
        replaceWith = value
    }

    fun toggleFindCaseSensitive() {
        findCaseSensitive = !findCaseSensitive
        findIndex = -1
    }

    /** 当前文件里全部命中，供查找栏显示计数与跳转。 */
    val findMatches: List<FindMatch>
        get() {
            val file = activeFile ?: return emptyList()
            return editorFindMatches(file.source, findQuery, findCaseSensitive)
        }

    /** 把光标移到下一个命中，并把该区间设成选区。 */
    fun findNext(forward: Boolean = true): FindMatch? {
        val file = activeFile ?: return null
        val matches = findMatches
        if (matches.isEmpty()) {
            findIndex = -1
            findSelection = null
            return null
        }
        val match = if (findIndex in matches.indices) {
            val next = findIndex + if (forward) 1 else -1
            matches[if (next in matches.indices) next else if (forward) 0 else matches.lastIndex]
        } else {
            nextMatch(matches, cursorOffset, forward) ?: matches.first()
        }
        findIndex = matches.indexOf(match)
        // 交给编辑区把这段设成选区；界面上因此会滚动并高亮到这一处。
        findSelection = match.range
        return match
    }

    /**
     * 查找栏请求选中的区间。
     *
     * 选区只能由文本域持有，因此这里只是「发一个意图」；
     * 编辑区观察它并落成真正的选区。每次跳转后立即清空，
     * 同一条命中连按两次「下一个」也能重新触发定位。
     */
    var findSelection by mutableStateOf<androidx.compose.ui.text.TextRange?>(null)
        private set

    /** 编辑区已采纳该选区，可以把它清掉了。 */
    fun consumeFindSelection() {
        findSelection = null
    }

    /** 用 [replaceWith] 替换当前选中的命中。 */
    fun replaceCurrentMatch() {
        val file = activeFile ?: return
        val matches = findMatches
        val match = matches.getOrNull(findIndex) ?: return
        val next = file.source.replaceRange(match.start, match.end, replaceWith)
        file.source = next
        persistActiveFile()
        findIndex = -1
    }

    /** 替换全部命中。 */
    fun replaceAllMatches() {
        val file = activeFile ?: return
        val matches = findMatches
        if (matches.isEmpty()) return
        file.source = replaceAll(file.source, matches, replaceWith)
        persistActiveFile()
        findIndex = -1
        toast(strings.replacedCount(matches.size))
    }

    /**
     * 编辑器里收到一个新的选区时同步过来。
     *
     * 查找栏跳转要改选区，但选区只能由编辑区自己持有；
     * 因此这里同时记录「当前选区」，让查找栏能算出下一步该跳到哪。
     */
    var cursorOffset by mutableStateOf(0)
        private set

    fun updateSelection(range: IntRange) {
        cursorOffset = range.first
        moveCursor(
            line = activeFile?.source?.take(range.first)?.count { it == '\n' }?.plus(1) ?: 1,
            column = 1,
        )
    }

    // ---- 编译器接入 ------------------------------------------------------

    /**
     * 当前文件的编译结果，按面板分别缓存。
     *
     * 只在切到对应面板或点「运行」时计算，而不是每次按键都编译：
     * 编辑器是打字的地方，编译是偶尔的动作。
     */
    var syntaxTree by mutableStateOf<String?>(null)
        private set

    var bytecode by mutableStateOf<String?>(null)
        private set

    /** 当前文件的诊断，供问题列表与状态栏显示。 */
    var issues by mutableStateOf<List<LumiIssue>>(emptyList())
        private set

    /** 最近一次运行的输出。 */
    var runOutput by mutableStateOf<List<String>>(emptyList())
        private set

    /** 分析当前项目，填充语法树与诊断。 */
    fun analyzeActiveFile() {
        if (activeFile == null) return
        val sources = projectSources()
        val result = LumiCompilerImpl.checkAll(sources)
        syntaxTree = result.syntaxTree
        issues = result.issues
        // 语法树有效时顺手把字节码也算出来：两者共用同一条管线，代价很小。
        bytecode = if (result.hasErrors) null else LumiCompilerImpl.compileAll(sources).bytecode
    }

    /**
     * 编译并运行**整个项目**，把输出与诊断写进状态。
     *
     * 不能只跑当前文件：项目的另一份文件可能就是当前文件 `import` 的模块，
     * 只交一份给编译器会得到「找不到模块」。整个项目一起编译才是语言里
     * `import 模块.*` 成立的前提。
     */
    fun runActiveFile() {
        if (activeFile == null) return
        val result = LumiCompilerImpl.runAll(projectSources())
        issues = result.issues
        runOutput = result.output
        if (result.hasErrors) {
            toast(strings.runFailed)
        } else {
            toast(strings.runFinished(result.exitCode))
        }
    }

    /** 当前项目的全部源文件；项目必须存在。 */
    private fun projectSources(): List<LumiSource> =
        projectFiles.map { LumiSource(it.name, it.source) }

    /**
     * 打开一个项目。
     *
     * 项目只有一层：点开卡片直接进入编辑器，把它的文件排成标签页，
     * 不再经过任何文件夹层级。
     */
    fun enterProject(project: MetroProject) {
        lastOpenedProject = project.name
        activeFileId = project.files.firstOrNull()?.name
        // 先把上次会话保存过的内容读回来，再进入编辑器。
        restoreSavedSources(project)
        openPage(MetroPage.Editor)
    }

    /**
     * 按名字打开项目。
     *
     * 供开始屏幕的图块使用：图块是静态描述，只能记住项目名，
     * 项目本身可能已被改名或删除，因此这里找不到就什么也不做。
     *
     * @return 是否找到并打开了该项目
     */
    fun openProjectByName(name: String): Boolean {
        val project = projects.firstOrNull { it.name == name } ?: return false
        enterProject(project)
        return true
    }

    // ---- 项目页的排序与搜索 ----------------------------------------------

    /** 项目卡片的排序方式。 */
    var projectSort by mutableStateOf(ProjectSort.Recent)
        private set

    /** 项目搜索关键词；空表示不过滤。 */
    var projectQuery by mutableStateOf("")
        private set

    /** 搜索框是否展开。 */
    var projectSearchOpen by mutableStateOf(false)
        private set

    /**
     * 项目页实际展示的卡片：先按 [projectQuery] 过滤，再按 [projectSort] 排序。
     *
     * 过滤与排序都放在这里而不是界面层：界面只负责画，规则只有一份，
     * 也方便单独测试。
     */
    val visibleProjects: List<MetroProject>
        get() {
            val filtered = projectQuery.trim().let { query ->
                if (query.isEmpty()) {
                    projects.toList()
                } else {
                    projects.filter { project ->
                        project.name.contains(query, ignoreCase = true) ||
                            project.summary.contains(query, ignoreCase = true)
                    }
                }
            }
            return when (projectSort) {
                ProjectSort.Recent -> filtered.sortedByDescending { it.updatedAt }
                ProjectSort.Name -> filtered.sortedBy { it.name.lowercase() }
            }
        }

    /** 切到下一种排序方式。 */
    fun cycleProjectSort() {
        projectSort = projectSort.next()
    }

    fun updateProjectQuery(value: String) {
        projectQuery = value
        if (value.isEmpty()) projectSearchOpen = false
    }

    /** 顶栏的搜索按钮：展开或收起搜索框。 */
    fun toggleProjectSearch() {
        projectSearchOpen = !projectSearchOpen
        if (!projectSearchOpen) projectQuery = ""
    }

    /**
     * 四个设置项。
     *
     * 每次改动都立刻写回存储：这些是「一次性设定、长期有效」的偏好，
     * 重启后还回到默认值会让人反复设置。
     */
    var showHiddenFiles by mutableStateOf(false)
        private set
    var thumbnailsEnabled by mutableStateOf(true)
        private set
    var confirmDelete by mutableStateOf(true)
        private set
    var compactSpacing by mutableStateOf(false)
        private set

    /** 编辑器缩进宽度（1 个 Tab 停靠 = 这么多空格）。 */
    var tabSize by mutableStateOf(4)
        private set

    /** 编辑器是否让长行自动折行。 */
    var softWrap by mutableStateOf(false)
        private set

    /**
     * 把上面的编辑器偏好收成一份度量。
     *
     * [LumiTheme] 需要一个不可变的 [LumiEditorMetrics]，而状态本身是可变的；
     * 这里按状态重新构造，只有真正改过的字段不同，其余用默认值。
     */
    val editorMetrics: LumiEditorMetrics
        get() = LumiEditorMetrics(tabSize = tabSize, indentSize = tabSize, softWrap = softWrap)

    /** 深浅色主题模式。 */
    var themeMode by mutableStateOf(LumiThemeMode.System)
        private set

    /** 主题强调色（含深浅两版，按当前主题取用）。 */
    var accentColor by mutableStateOf(LumiAccents.Default)
        private set

    /** 界面语言；默认跟随系统。 */
    var language by mutableStateOf(LumiLanguage.System)
        private set

    init {
        // 设置与项目列表都在构造时恢复，界面拿到的第一帧就是正确状态。
        loadSettings()
        // 语言可能刚从存储里恢复，把状态层用的文案跟着换过来。
        refreshStrings()
        // 上次退出时的语言可能与示例项目创建时不同；这里对齐一次，
        // 否则首屏就会出现「界面英文、卡片介绍却是中文」。
        relocalizeSampleProjects()
    }

    fun updateShowHiddenFiles(value: Boolean) {
        showHiddenFiles = value
        persistSettings()
    }

    fun updateThumbnailsEnabled(value: Boolean) {
        thumbnailsEnabled = value
        persistSettings()
    }

    fun updateConfirmDelete(value: Boolean) {
        confirmDelete = value
        persistSettings()
    }

    fun updateCompactSpacing(value: Boolean) {
        compactSpacing = value
        persistSettings()
    }

    fun updateTabSize(value: Int) {
        // 只接受 2/4/8：其他值会让 120 列参考线与实际字宽对不上。
        tabSize = value.coerceIn(2, 8)
        persistSettings()
    }

    fun updateSoftWrap(value: Boolean) {
        softWrap = value
        persistSettings()
    }

    fun updateThemeMode(value: LumiThemeMode) {
        themeMode = value
        persistSettings()
    }

    fun updateAccentColor(value: LumiAccents.Bucket) {
        accentColor = value
        persistSettings()
    }

    fun updateLanguage(value: LumiLanguage) {
        language = value
        pushedStrings = null
        refreshStrings()
        relocalizeSampleProjects()
        persistSettings()
    }

    /**
     * 把「原封未动的示例项目」换成当前语言的那一份。
     *
     * 示例项目的介绍与源码注释是存在磁盘上的，创建时写死当时的语言。
     * 不做这一步，切换语言后旧示例会一直停在旧语言上——用户看到的
     * 就是「界面是中文，卡片介绍却是英文」这种半新半旧的状态。
     *
     * 判定与替换都在 [MetroData.relocalizedSample] 里：内容动过就原样保留。
     */
    private fun relocalizeSampleProjects() {
        val chinese = strings.isChinese
        for (index in projects.indices) {
            val current = projects[index]
            val updated = MetroData.relocalizedSample(current, chinese) ?: continue
            projects[index] = updated
            persistProject(updated)
        }
    }

    /** 从存储恢复设置；没有记录时保持构造函数里的默认值。 */
    private fun loadSettings() {
        val text = store.read(SETTINGS_KEY) ?: return
        text.split('\n').forEach { line ->
            val sep = line.indexOf('=')
            if (sep <= 0) return@forEach
            val name = line.substring(0, sep)
            val raw = line.substring(sep + 1)
            val value = raw == "true"
            when (name) {
                "showHiddenFiles" -> showHiddenFiles = value
                "thumbnailsEnabled" -> thumbnailsEnabled = value
                "confirmDelete" -> confirmDelete = value
                "compactSpacing" -> compactSpacing = value
                // 枚举与颜色按名字恢复：存字面量而不是序号，
                // 将来调整枚举顺序不会让用户的设置串位。
                "themeMode" -> themeMode = LumiThemeMode.entries
                    .firstOrNull { it.name == raw } ?: themeMode
                "accentColor" -> LumiAccents.byName(raw)?.let { accentColor = it }
                // 数字按字符串存：将来放宽取值范围不需要迁移旧记录。
                "tabSize" -> raw.toIntOrNull()?.let { tabSize = it.coerceIn(2, 8) }
                "softWrap" -> softWrap = value
                "language" -> language = LumiLanguage.entries
                    .firstOrNull { it.name == raw } ?: language
            }
        }
    }

    private fun persistSettings() {
        store.write(
            SETTINGS_KEY,
            listOf(
                "showHiddenFiles=$showHiddenFiles",
                "thumbnailsEnabled=$thumbnailsEnabled",
                "confirmDelete=$confirmDelete",
                "compactSpacing=$compactSpacing",
                "themeMode=${themeMode.name}",
                "accentColor=${LumiAccents.nameOf(accentColor)}",
                "tabSize=$tabSize",
                "softWrap=$softWrap",
                "language=${language.name}",
            ).joinToString("\n"),
        )
    }

    /** 恢复默认设置，并把默认值写回存储。 */
    fun resetSettings() {
        showHiddenFiles = false
        thumbnailsEnabled = true
        confirmDelete = true
        compactSpacing = false
        tabSize = 4
        softWrap = false
        projectSort = ProjectSort.Recent
        themeMode = LumiThemeMode.System
        accentColor = LumiAccents.Default
        language = LumiLanguage.System
        persistSettings()
        toast(strings.settingsReset)
    }

    // ---- 删除前的确认 ----------------------------------------------------

    /**
     * 待确认的删除动作。
     *
     * 用一个数据类记住「要删什么」，而不是让界面自己弹确认框：
     * 这样「删除项目」与「删除文件」共用同一套确认流程，
     * 而且 `confirmDelete` 关掉时可以直接跳过。
     */
    var pendingDelete by mutableStateOf<PendingDelete?>(null)
        private set

    fun dismissPendingDelete() {
        pendingDelete = null
    }

    /** 真正执行待确认的删除。 */
    fun confirmPendingDelete() {
        val pending = pendingDelete ?: return
        pendingDelete = null
        when (pending) {
            is PendingDelete.Project -> deleteProject(pending.name)
            is PendingDelete.File -> deleteFile(pending.name)
        }
    }

    /**
     * 请求删除项目：开启「删除前确认」时先挂起等确认，否则直接删。
     */
    fun requestDeleteProject(name: String) {
        if (confirmDelete) pendingDelete = PendingDelete.Project(name) else deleteProject(name)
    }

    /** 请求删除文件，规则同上。 */
    fun requestDeleteFile(name: String) {
        if (confirmDelete) pendingDelete = PendingDelete.File(name) else deleteFile(name)
    }

    // ---- 外壳 ------------------------------------------------------------

    /** 侧栏是否展开；收起时变成图标轨道。 */
    var navExpanded by mutableStateOf(true)
        private set

    fun toggleNav() {
        navExpanded = !navExpanded
    }

    fun refresh() {
        toast(strings.refreshed)
    }

    fun newFolder() {
        toast(strings.newFolder)
    }

    /**
     * 尚未实现的占位动作。
     *
     * 命令栏与底部栏里还有一批按钮只是复刻外观、没有真实行为；
     * 它们统一走这里，界面上只需写 `state::placeholder` 配上标签，
     * 不必为每个按钮再包一层 lambda。
     */
    fun placeholder(label: String) {
        toast(label)
    }

    // ---- 瞬时反馈 --------------------------------------------------------

    var toastText by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null

    fun toast(message: String) {
        toastText = message
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(1400)
            toastText = null
        }
    }
}

@Composable
fun rememberMetroState(): MetroState {
    val scope = rememberCoroutineScope()
    return remember(scope) { MetroState(scope) }
}
