package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        resetFolderHistory(MetroData.navItemFor(next).location)
        direction = NavDirection.Forward
    }

    /** 返回上一个页面；已在栈底时说明原因。 */
    fun goBackPage() {
        if (!canGoBackPage) {
            toast("已经在起始页面")
            return
        }
        history.removeAt(history.lastIndex)
        resetFolderHistory(MetroData.navItemFor(page).location)
        direction = NavDirection.Back
    }

    // ---- 文件夹层级 ------------------------------------------------------

    /**
     * 当前页面里文件夹层级的访问栈。
     *
     * 与页面栈分开：页面栈回答「哪个页面」，这里回答「页面内的哪一层文件夹」，
     * 因此面包屑的后退不会把你带到别的页面去。
     */
    private val folderHistory = mutableStateListOf(MetroData.navItemFor(MetroPage.Projects).location)
    private var folderIndex = 0

    var location by mutableStateOf(MetroData.navItemFor(MetroPage.Projects).location)
        private set

    /** 驱动网格滑动动画。 */
    var direction by mutableStateOf(NavDirection.None)
        private set

    val crumbs: List<String> get() = location.crumbs

    /** 文件夹层级上是否还能退回上一层。 */
    val canGoUpFolder: Boolean get() = location.crumbs.size > 1

    /** 文件夹层级上是否还能后退／前进。 */
    val canGoBackFolder: Boolean get() = folderIndex > 0
    val canGoForwardFolder: Boolean get() = folderIndex < folderHistory.lastIndex

    /** 进入文件夹；无法进入时说明原因。 */
    fun openTile(tile: MetroTile) {
        when {
            !tile.isFolder -> toast("${tile.name} 是文件")
            tile.children.isEmpty() -> toast("${tile.name} 是空的")
            else -> pushFolder(location.enter(tile), NavDirection.Forward)
        }
    }

    /** 点击面包屑；最后一段就是当前文件夹，因此是空操作。 */
    fun navigateToCrumb(index: Int) {
        if (index >= location.crumbs.lastIndex) return
        pushFolder(location.upTo(index), NavDirection.Back)
    }

    /** 向上按钮：离开当前文件夹。 */
    fun goUpFolder() {
        if (!canGoUpFolder) {
            toast("已经在最顶层")
            return
        }
        pushFolder(location.up(), NavDirection.Back)
    }

    fun goBackFolder() = stepFolder(-1)

    fun goForwardFolder() = stepFolder(+1)

    private fun stepFolder(delta: Int) {
        val target = folderIndex + delta
        if (target !in folderHistory.indices) return
        folderIndex = target
        location = folderHistory[target]
        selectedTile = null
        direction = if (delta < 0) NavDirection.Back else NavDirection.Forward
    }

    /** 记下一次文件夹跳转，并丢弃前进方向上残留的历史。 */
    private fun pushFolder(next: MetroLocation, nextDirection: NavDirection) {
        while (folderHistory.size > folderIndex + 1) folderHistory.removeAt(folderHistory.lastIndex)
        folderHistory += next
        folderIndex = folderHistory.lastIndex
        location = next
        selectedTile = null
        direction = nextDirection
    }

    /** 切页时重置文件夹层级，避免把上一页的路径带过来。 */
    private fun resetFolderHistory(next: MetroLocation) {
        folderHistory.clear()
        folderHistory += next
        folderIndex = 0
        location = next
        selectedTile = null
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
     * 当前位置的条目，新创建的排在前面。
     *
     * 排序规则只有一条，因此不再需要排序状态或切换入口；
     * 需要换顺序时改这里一个函数即可。
     */
    val visibleTiles: List<MetroTile> get() = location.entries.sortedByNewest()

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
