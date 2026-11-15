package org.tetraploid.lumimultiplatform.ui.metro

/**
 * 等待用户确认的删除动作。
 *
 * 用密封类型而不是两个独立的布尔标记：待确认的动作只可能有一个，
 * 而密封类型正好表达「非此即彼」，界面侧也能用 `when` 穷举。
 */
sealed interface PendingDelete {
    /** 要删除的对象名字。 */
    val name: String

    data class Project(override val name: String) : PendingDelete
    data class File(override val name: String) : PendingDelete
}

/** 设置的存储 key；与项目记录分开，避免被项目枚举时扫到。 */
internal const val SETTINGS_KEY = "settings/preferences"
