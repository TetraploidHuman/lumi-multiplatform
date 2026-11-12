package org.tetraploid.lumimultiplatform.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 应用内的全部目的地。
 *
 * 路由是数据而不是回调：谁想跳转，就报出一个目的地，
 * 不需要知道页面栈住在哪一层。
 */
sealed interface LumiDestination {
    /** 开始屏幕。 */
    data object Start : LumiDestination

    /** 文件浏览器，[navLabel] 是进入时要定位的侧栏条目。 */
    data class Files(val navLabel: String? = null) : LumiDestination
}

/**
 * 导航函数，由 `App` 提供，任何深度的节点都可以直接调用。
 *
 * 以前这组回调被逐层写成参数（`App` → 页面 → 内容 → 分组 → 图块），
 * 中间每一层都只是为了把参数递下去而存在。路由放进
 * CompositionLocal 之后，中间层不再携带任何与自身无关的参数。
 *
 * 默认实现是空操作，预览与单独渲染某个页面时无需搭建导航。
 */
val LocalNavigate = staticCompositionLocalOf<(LumiDestination) -> Unit> { {} }
