package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
 * Metroversal 复刻界面的状态。
 *
 * 导航是文件夹树上的真实栈：进入文件夹时每一层祖先都留在面包屑里，
 * 后退/前进沿访问过的位置行走，网格始终显示当前位置的条目。
 */
@Stable
class MetroState(private val scope: CoroutineScope) {

    // ---- 导航 ------------------------------------------------------------

    var location by mutableStateOf(MetroData.initialLocation)
        private set

    private var history = listOf(MetroData.initialLocation)
    private var historyIndex = 0

    /** 驱动网格滑动动画。 */
    var direction by mutableStateOf(NavDirection.None)
        private set

    val crumbs: List<String> get() = location.crumbs
    val canGoBack: Boolean get() = historyIndex > 0
    val canGoForward: Boolean get() = historyIndex < history.lastIndex

    /** 进入文件夹；无法进入时说明原因。 */
    fun openTile(tile: MetroTile) {
        when {
            !tile.isFolder -> toast("${tile.name} is a file")
            tile.children.isEmpty() -> toast("${tile.name} is empty")
            else -> push(MetroData.childLocation(location, tile), NavDirection.Forward)
        }
    }

    /** 点击面包屑；最后一段就是当前文件夹，因此是空操作。 */
    fun navigateToCrumb(index: Int) {
        if (index < location.crumbs.lastIndex) {
            push(MetroData.crumbLocation(location, index), NavDirection.Back)
        }
    }

    /** 向上按钮：离开当前文件夹。 */
    fun goUp() {
        val crumbs = location.crumbs
        if (crumbs.size <= 1) toast("Already at the top")
        else push(MetroData.crumbLocation(location, crumbs.size - 2), NavDirection.Back)
    }

    fun goBack() = stepHistory(-1)

    fun goForward() = stepHistory(+1)

    private fun stepHistory(delta: Int) {
        val target = historyIndex + delta
        if (target !in history.indices) return
        historyIndex = target
        settle(history[target], if (delta < 0) NavDirection.Back else NavDirection.Forward)
    }

    private fun push(next: MetroLocation, direction: NavDirection) {
        history = history.subList(0, historyIndex + 1) + next
        historyIndex = history.lastIndex
        settle(next, direction)
    }

    private fun settle(next: MetroLocation, nextDirection: NavDirection) {
        location = next
        direction = nextDirection
        selectedTile = null
    }

    // ---- 侧栏 ------------------------------------------------------------

    var navIndex by mutableStateOf(MetroData.selectedNav)

    fun selectNav(index: Int) {
        navIndex = index
        push(MetroData.rootFor(MetroData.navItems[index].label), NavDirection.Forward)
    }

    /** 按名称跳到侧栏条目；名称为未知时忽略。 */
    fun selectNavByLabel(label: String) {
        MetroData.navIndexOf(label).takeIf { it >= 0 }?.let(::selectNav)
    }

    // ---- 排序 ------------------------------------------------------------

    /**
     * 排序行：点击在「名称」与「日期」之间切换。
     *
     * 名称用升序（A→Z），日期用降序（新→旧），方向完全由键决定，
     * 所以箭头与标签永远一致，不需要再记一个可能与之矛盾的方向变量。
     * 排序只作用于显示，不改动目录树本身。
     */
    var sortKey by mutableStateOf(MetroSortKey.Name)
        private set

    val sortLabel: String get() = sortKey.label

    val sortAscending: Boolean get() = sortKey == MetroSortKey.Name

    fun toggleSort() {
        sortKey = sortKey.next()
    }

    /** 当前位置的条目，按当前排序键排列。 */
    val visibleTiles: List<MetroTile>
        get() = location.entries.sortedFor(sortKey, sortAscending)

    // ---- 选中 ------------------------------------------------------------

    var selectedTile by mutableStateOf<String?>(null)

    // ---- 外壳 ------------------------------------------------------------

    /** 侧栏是否可见，由汉堡按钮切换。 */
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
        toast("Refreshed")
    }

    fun newFolder() {
        toast("New folder")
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
