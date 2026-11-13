package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 每个页面共用的骨架：顶部一条命令栏，下面是内容。
 *
 * 命令栏原先写在各页面内部，每页都要重复一遍布局，按钮组也容易各自漂移。
 * 收成骨架之后，页面只声明三件事：标题（图标 + 文字）、这一页需要的
 * 快捷按钮、以及内容本身。
 *
 * 命令栏用与标签栏相同的底色，两者视觉上连成一片；
 * 因此这里不再画分隔线，靠底色差异区分外壳与内容区。
 *
 * [leading] 用来替换默认标题，供需要面包屑的页面使用；与 [title] 二选一。
 */
@Composable
fun MetroPageScaffold(
    title: String,
    icon: ImageVector,
    buttons: List<MetroBarButton>,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Metro.ContentBg)) {
        MetroCommandBar(
            buttons = buttons,
            leading = leading ?: { MetroBarTitle(icon, title) },
        )
        content()
    }
}
