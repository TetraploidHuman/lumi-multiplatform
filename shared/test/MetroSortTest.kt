package org.tetraploid.lumimultiplatform.ui.metro

import kotlin.test.Test
import kotlin.test.assertEquals

class MetroSortTest {

    /** 录入顺序刻意与字母序相反，两种排序才会给出不同的结果。 */
    private val folder = MetroTile.folder(
        "docs",
        listOf(MetroTile("charlie.txt"), MetroTile("Bravo.txt"), MetroTile("alpha.txt")),
    )

    @Test
    fun `按名称排序忽略大小写且为升序`() {
        val sorted = folder.children.sortedFor(MetroSortKey.Name, ascending = true)
        assertEquals(listOf("alpha.txt", "Bravo.txt", "charlie.txt"), sorted.map { it.name })
    }

    @Test
    fun `按日期排序时录入越晚越新`() {
        val newestFirst = folder.children.sortedFor(MetroSortKey.Date, ascending = false)
        assertEquals(listOf("alpha.txt", "Bravo.txt", "charlie.txt"), newestFirst.map { it.name })

        val oldestFirst = folder.children.sortedFor(MetroSortKey.Date, ascending = true)
        assertEquals(listOf("charlie.txt", "Bravo.txt", "alpha.txt"), oldestFirst.map { it.name })
    }

    @Test
    fun `切换排序键在名称与日期之间往返`() {
        assertEquals(MetroSortKey.Date, MetroSortKey.Name.next())
        assertEquals(MetroSortKey.Name, MetroSortKey.Date.next())
    }
}
