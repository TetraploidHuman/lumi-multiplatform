package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.tetraploid.lumimultiplatform.ProjectStorage
import org.tetraploid.lumimultiplatform.lumi.LumiCompilerImpl
import org.tetraploid.lumimultiplatform.lumi.LumiIssue
import org.tetraploid.lumimultiplatform.lumi.LumiSource

/** 当前网格往哪个方向翻页，供动画判断滑动方向。 */
enum class NavDirection { None, Forward, Back }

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
class MetroState(private val scope: CoroutineScope) {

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
        selectedTile = null
        direction = NavDirection.Forward
    }

    /** 返回上一个页面；已在栈底时说明原因。 */
    fun goBackPage() {
        if (!canGoBackPage) {
            toast("已经在起始页面")
            return
        }
        history.removeAt(history.lastIndex)
        selectedTile = null
        direction = NavDirection.Back
    }

    // ---- 文件夹层级 ------------------------------------------------------

    /**
     * 一页里文件夹层级的访问轨迹。
     *
     * 轨迹是不可变的，跳转只是换一个新的轨迹，回溯与前进都是取下标。
     */
    private data class FolderTrail(val history: List<MetroLocation>, val index: Int) {
        val location: MetroLocation get() = history[index]

        /** 记下一次跳转，并丢弃前进方向上残留的历史。 */
        fun push(next: MetroLocation): FolderTrail =
            FolderTrail(history.take(index + 1) + next, index + 1)

        /** 沿历史前后走 [delta] 步；越界时保持原样。 */
        fun step(delta: Int): FolderTrail {
            val target = index + delta
            return if (target in history.indices) copy(index = target) else this
        }

        companion object {
            /** 一页刚打开时的轨迹：只有它自己的根位置。 */
            fun of(page: MetroPage) =
                MetroData.navItemFor(page).location.let { FolderTrail(listOf(it), 0) }
        }
    }

    /**
     * 每个页面各自的浏览轨迹。
     *
     * 分开保存有一个关键作用：切页动画期间旧页仍在组合，若两页共用一个
     * `location`，旧页会拿到新页的条目，网格因此误播一次重排动画——
     * 那正是「切菜单时闪过一下文件夹动画」的来源。
     */
    private val trails = mutableStateMapOf<MetroPage, FolderTrail>()

    /**
     * 项目卡片列表。
     *
     * 新建项目会往这里追加一张卡片，因此它是可变状态；
     * 初始内容来自 [MetroData.defaultProjects]。
     */
    private val projects = mutableStateListOf<MetroProject>().apply {
        addAll(MetroData.defaultProjects)
    }

    val projectCards: List<MetroProject> get() = projects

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

    /** 名字不能为空（去掉首尾空格后），也不能与已有项目重名。 */
    val canCreateProject: Boolean
        get() = newProjectName.trim().isNotEmpty() &&
            projects.none { it.name == newProjectName.trim() }

    fun openNewProjectDialog() {
        newProjectName = ""
        newProjectOpen = true
    }

    fun dismissNewProjectDialog() {
        newProjectOpen = false
        newProjectName = ""
    }

    fun updateNewProjectName(value: String) {
        newProjectName = value
    }

    /**
     * 用对话框里填好的名字新建项目。
     *
     * 新项目是空的（没有文件），因此进入编辑器后显示空状态引导。
     * 名字非法时什么都不做（按钮此时也是禁用的）。
     */
    fun confirmNewProject() {
        if (!canCreateProject) return
        val name = newProjectName.trim()
        val index = projects.size
        val project = MetroProject(
            name = name,
            summary = "尚未添加说明。",
            languages = "Kotlin",
            updated = "刚刚",
            accent = MetroData.projectAccents[index % MetroData.projectAccents.size],
        )
        projects += project
        dismissNewProjectDialog()
        toast("已创建 $name")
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
        // 新文件立刻落盘，关掉窗口也不会丢。
        ProjectStorage.write(storageKey(project.name, name), file.source)
        dismissNewFileDialog()
        toast("已创建 $name")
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
        persistActiveFile()
    }

    /** 把当前文件写进平台存储。 */
    fun saveActiveFile() {
        val file = activeFile ?: return
        persistActiveFile()
        file.markSaved()
        toast("已保存 ${file.name}")
    }

    private fun persistActiveFile() {
        val project = recentProject ?: return
        val file = activeFile ?: return
        ProjectStorage.write(storageKey(project.name, file.name), file.source)
    }

    /** 存储键：项目名 + 文件名，两个项目里的同名文件不会互相覆盖。 */
    private fun storageKey(project: String, file: String): String = "$project/$file"

    /**
     * 打开项目时把之前保存过的内容读回来。
     *
     * 只在进入项目时做一次：之后内存里的状态就是权威副本，
     * 每次编辑再写回去。
     */
    private fun restoreSavedSources(project: MetroProject) {
        project.files.forEach { file ->
            ProjectStorage.read(storageKey(project.name, file.name))?.let { saved ->
                file.source = saved
                file.markSaved()
            }
        }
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

    /** 分析当前文件，填充语法树与诊断。 */
    fun analyzeActiveFile() {
        val file = activeFile ?: return
        val source = LumiSource(file.name, file.source)
        val result = LumiCompilerImpl.check(source)
        syntaxTree = result.syntaxTree
        issues = result.issues
        // 语法树有效时顺手把字节码也算出来：两者共用同一条管线，代价很小。
        bytecode = if (result.hasErrors) null else LumiCompilerImpl.compile(source).bytecode
    }

    /** 编译并运行当前文件，把输出与诊断写进状态。 */
    fun runActiveFile() {
        val file = activeFile ?: return
        val result = LumiCompilerImpl.run(LumiSource(file.name, file.source))
        issues = result.issues
        runOutput = result.output
        if (result.hasErrors) {
            toast("运行失败")
        } else {
            toast("运行完成（退出码 ${result.exitCode}）")
        }
    }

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

    /** 取某页的轨迹；尚未访问过的页面返回它的根位置。 */
    private fun trailOf(target: MetroPage): FolderTrail =
        trails[target] ?: FolderTrail.of(target)

    /** 某页当前的浏览位置。 */
    fun locationOf(target: MetroPage): MetroLocation = trailOf(target).location

    /** 某页当前的面包屑。 */
    fun crumbsOf(target: MetroPage): List<String> = locationOf(target).crumbs

    /** 某页当前位置的条目，新创建的排在前面。 */
    fun visibleTilesOf(target: MetroPage): List<MetroTile> =
        locationOf(target).entries.sortedByNewest()

    /** 当前页的位置、面包屑与条目，供命令栏与底部栏直接读取。 */
    val location: MetroLocation get() = locationOf(page)
    val crumbs: List<String> get() = crumbsOf(page)
    val visibleTiles: List<MetroTile> get() = visibleTilesOf(page)

    /** 驱动网格滑动动画。 */
    var direction by mutableStateOf(NavDirection.None)
        private set

    /** 当前页的文件夹层级上是否还能退回上一层。 */
    val canGoUpFolder: Boolean get() = location.crumbs.size > 1

    /** 当前页的文件夹层级上是否还能后退／前进。 */
    val canGoBackFolder: Boolean get() = trailOf(page).index > 0
    val canGoForwardFolder: Boolean get() = trailOf(page).index < trailOf(page).history.lastIndex

    /** 把新的轨迹写回当前页。 */
    private fun commit(next: FolderTrail, nextDirection: NavDirection) {
        trails[page] = next
        selectedTile = null
        direction = nextDirection
    }

    /** 进入文件夹；无法进入时说明原因。 */
    fun openTile(tile: MetroTile) {
        when {
            !tile.isFolder -> toast("${tile.name} 是文件")
            tile.children.isEmpty() -> toast("${tile.name} 是空的")
            else -> commit(trailOf(page).push(location.enter(tile)), NavDirection.Forward)
        }
    }

    /** 点击面包屑；最后一段就是当前文件夹，因此是空操作。 */
    fun navigateToCrumb(index: Int) {
        if (index >= location.crumbs.lastIndex) return
        commit(trailOf(page).push(location.upTo(index)), NavDirection.Back)
    }

    /** 向上按钮：离开当前文件夹。 */
    fun goUpFolder() {
        if (!canGoUpFolder) {
            toast("已经在最顶层")
            return
        }
        commit(trailOf(page).push(location.up()), NavDirection.Back)
    }

    fun goBackFolder() = stepFolder(-1)

    fun goForwardFolder() = stepFolder(+1)

    private fun stepFolder(delta: Int) {
        val trail = trailOf(page)
        if (trail.step(delta) === trail) return
        commit(trail.step(delta), if (delta < 0) NavDirection.Back else NavDirection.Forward)
    }

    // ---- 设置页的开关 ----------------------------------------------------

    var showHiddenFiles by mutableStateOf(false)
    var thumbnailsEnabled by mutableStateOf(true)
    var confirmDelete by mutableStateOf(true)
    var compactSpacing by mutableStateOf(false)

    // ---- 选中 ------------------------------------------------------------

    var selectedTile by mutableStateOf<String?>(null)

    // ---- 外壳 ------------------------------------------------------------

    /** 侧栏是否展开；收起时变成图标轨道。 */
    var navExpanded by mutableStateOf(true)
        private set

    fun toggleNav() {
        navExpanded = !navExpanded
    }

    var bottomAction by mutableStateOf(MetroData.selectedBottom)
    var listView by mutableStateOf(false)
    var wallpaper by mutableStateOf(MetroWallpaper.default)

    fun selectBottomAction(index: Int) {
        bottomAction = index
        toast(MetroData.bottomActions[index])
    }

    fun cycleWallpaper() {
        wallpaper = wallpaper.next()
    }

    fun refresh() {
        selectedTile = null
        toast("已刷新")
    }

    fun newFolder() {
        toast("新建文件夹")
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
