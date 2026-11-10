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

/** Which part of the current grid is being iterated, so animations know where to go. */
enum class NavDirection { None, Forward, Back }

/**
 * Screen state for the Metroversal reproduction.
 *
 * Navigation is a real stack over a folder tree: descending into a folder keeps
 * every ancestor in the breadcrumb, Back and Forward walk the visited locations,
 * and the grid always shows the entries of the current location.
 */
@Stable
class MetroState(private val scope: CoroutineScope) {

    // ---- navigation ------------------------------------------------------

    var location by mutableStateOf(MetroData.initialLocation)
        private set

    private var history = listOf(MetroData.initialLocation)
    private var historyIndex = 0

    /** Drives the slide animation of the grid. */
    var direction by mutableStateOf(NavDirection.None)
        private set

    val crumbs: List<String> get() = location.crumbs
    val canGoBack: Boolean get() = historyIndex > 0
    val canGoForward: Boolean get() = historyIndex < history.lastIndex

    /** Descend into a folder. */
    fun openTile(tile: MetroTile) {
        if (!tile.isFolder) {
            toast("${tile.name} is a file")
            return
        }
        if (tile.children.isEmpty()) {
            toast("${tile.name} is empty")
            return
        }
        push(MetroData.childLocation(location, tile), NavDirection.Forward)
    }

    /** Click a breadcrumb; the trailing crumb is the current folder so it is a no-op. */
    fun navigateToCrumb(index: Int) {
        if (index >= location.crumbs.lastIndex) return
        push(MetroData.crumbLocation(location, index), NavDirection.Back)
    }

    /** Up button: leave the current folder. */
    fun goUp() {
        if (location.crumbs.size <= 1) {
            toast("Already at the top")
            return
        }
        push(MetroData.crumbLocation(location, location.crumbs.size - 2), NavDirection.Back)
    }

    fun goBack() {
        if (!canGoBack) return
        historyIndex--
        location = history[historyIndex]
        direction = NavDirection.Back
        selectedTile = null
    }

    fun goForward() {
        if (!canGoForward) return
        historyIndex++
        location = history[historyIndex]
        direction = NavDirection.Forward
        selectedTile = null
    }

    private fun push(next: MetroLocation, dir: NavDirection) {
        history = history.subList(0, historyIndex + 1) + next
        historyIndex = history.lastIndex
        location = next
        direction = dir
        selectedTile = null
    }

    // ---- sidebar ---------------------------------------------------------

    var navIndex by mutableStateOf(MetroData.selectedNav)

    fun selectNav(index: Int) {
        navIndex = index
        push(MetroData.rootFor(MetroData.navItems[index].first), NavDirection.Forward)
    }

    /** Jump to a sidebar entry by its label; ignored when the label is unknown. */
    fun selectNavByLabel(label: String) {
        val index = MetroData.navItems.indexOfFirst { it.first == label }
        if (index >= 0) selectNav(index)
    }

    // ---- sorting ---------------------------------------------------------

    var sortAscending by mutableStateOf(true)
        private set
    var sortAlphabetical by mutableStateOf(true)
        private set

    val sortLabel: String get() = if (sortAlphabetical) "Name" else "Date"

    fun toggleSort() {
        sortAscending = !sortAscending
        if (!sortAscending) sortAlphabetical = false else sortAlphabetical = true
    }

    /** Entries of the current location, ordered per the sort row. */
    val visibleTiles: List<MetroTile>
        get() {
            val entries = location.entries
            val sorted = if (sortAlphabetical) entries else entries.reversed()
            return if (sortAscending) sorted else sorted.reversed()
        }

    // ---- selection -------------------------------------------------------

    var selectedTile by mutableStateOf<String?>(null)

    // ---- chrome ----------------------------------------------------------

    /** Sidebar visibility, toggled by the hamburger button. */
    var navExpanded by mutableStateOf(true)
        private set

    fun toggleNav() {
        navExpanded = !navExpanded
    }

    /** Pointer to the nav entry that should render as the active icon in rail mode. */
    val activeNavLabel: String get() = MetroData.navItems[navIndex].first

    var bottomAction by mutableStateOf(MetroData.selectedBottom)
    var listView by mutableStateOf(false)
    var wallpaper by mutableStateOf(MetroWallpaper.default)

    fun selectBottomAction(index: Int) {
        bottomAction = index
        toast(MetroData.bottomActions[index])
    }

    fun cycleWallpaper() {
        val all = MetroWallpaper.entries
        wallpaper = all[(all.indexOf(wallpaper) + 1) % all.size]
    }

    fun refresh() {
        selectedTile = null
        toast("Refreshed")
    }

    fun newFolder() {
        toast("New folder")
    }

    // ---- transient feedback ---------------------------------------------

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
