package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 项目卡片的排序方式。
 *
 * 只有两种：按最近改动、按名称。再多就会变成需要额外解释的选项，
 * 而项目页要的是「一眼找到刚才在做的那个」。
 */
enum class ProjectSort(val label: String) {
    /** 最近改动的排前面——默认，符合「继续上次工作」的使用节奏。 */
    Recent("按最近改动"),

    /** 按名称字典序，名字多时方便定位。 */
    Name("按名称"),
    ;

    /** 点一次按钮切到下一种。 */
    fun next(): ProjectSort = if (this == Recent) Name else Recent
}
