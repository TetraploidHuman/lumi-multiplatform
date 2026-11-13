package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 每个页面共用的骨架：顶部一条命令栏，下面是内容。
 *
 * 命令栏原先写在各页面内部，每页都要重复一遍布局，按钮组也容易各自漂移。
 * 收成骨架之后，页面只声明三件事：标题、这一页需要的快捷按钮、以及内容本身。
 *
 * [title] 是页面名，[subtitle] 是可选的次要信息（例如正在编辑哪个项目），
 * 两者一起呈现在标题栏左侧。
 *
 * 命令栏用与标签栏相同的底色，两者视觉上连成一片；
 * 因此这里不再画分隔线，靠底色差异区分外壳与内容区。
 *
 * [leading] 用来替换默认标题，供需要面包屑的页面使用；与 [title] 二选一。
 */
@Composable
fun MetroPageScaffold(
    title: String,
    buttons: List<MetroBarButton>,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Metro.ContentBg)) {
        MetroCommandBar(
            buttons = buttons,
            leading = leading ?: { MetroBarTitle(title, subtitle) },
        )
        content()
    }
}
