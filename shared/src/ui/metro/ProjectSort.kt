package org.tetraploid.lumimultiplatform.ui.metro

import org.tetraploid.lumimultiplatform.ui.design.LumiStrings

/**
 * 项目卡片的排序方式。
 *
 * 只有两种：按最近改动、按名称。再多就会变成需要额外解释的选项，
 * 而项目页要的是「一眼找到刚才在做的那个」。
 *
 * 显示名由界面层按语言取（见 [label]），不挂在枚举上：
 * 枚举属于状态层，不该知道当前界面用哪种语言。
 */
enum class ProjectSort {
    /** 最近改动的排前面——默认，符合「继续上次工作」的使用节奏。 */
    Recent,

    /** 按名称字典序，名字多时方便定位。 */
    Name,
    ;

    /** 点一次按钮切到下一种。 */
    fun next(): ProjectSort = if (this == Recent) Name else Recent

    /** 当前界面语言下的显示名。 */
    fun label(s: LumiStrings): String = when (this) {
        Recent -> s.sortByRecent
        Name -> s.sortByName
    }
}
