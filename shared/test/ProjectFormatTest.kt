package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The import/export text format.
 *
 * A round trip is the only assertion that matters: whatever the format looks
 * like, encode then decode has to return the same project.
 */
class ProjectFormatTest {

    private fun snapshot() = ProjectSnapshot(
        name = "Demo",
        files = listOf(
            FileSnapshot("main.lumi", "module Main\n\nval main = {\n    println(1)\n}"),
            FileSnapshot("lexer.lumi", "module Lexer"),
        ),
    )

    private fun asProject(snapshot: ProjectSnapshot) = MetroProject(
        name = snapshot.name,
        summary = snapshot.summary,
        languages = snapshot.languages,
        updatedAt = snapshot.updatedAt ?: 0L,
        // 主题令牌现在要组合环境，测试里用固定色；本用例不校验颜色取值。
        accent = Color(0xFF5B92C0),
        files = snapshot.files.map { MetroProjectFile(it.name, it.source) },
    )

    @Test
    fun encodeThenDecodeRoundTrips() {
        val original = snapshot()
        val decoded = decodeProject(encodeProject(asProject(original))).getOrThrow()
        // 强调色与时间戳由 encode 从项目对象上取，snapshot 里没有这两个字段，
        // 因此只比较「名字 + 文件」这部分。
        assertEquals(original.name, decoded.name)
        assertEquals(original.files, decoded.files)
    }

    @Test
    fun metadataSurvivesTheRoundTrip() {
        val project = MetroProject(
            name = "WithMeta",
            summary = "一句话说明",
            languages = "Lumi、Kotlin",
            updatedAt = 1_700_000_000_000,
            accent = colorFromArgbLong(0xFF4A9BD8),
            files = listOf(MetroProjectFile("a.lumi", "val a = 1")),
        )
        val decoded = decodeProject(encodeProject(project)).getOrThrow()
        assertEquals("一句话说明", decoded.summary)
        assertEquals("Lumi、Kotlin", decoded.languages)
        assertEquals(1_700_000_000_000, decoded.updatedAt)
        assertEquals(0xFF4A9BD8, decoded.accent)
    }

    @Test
    fun versionOneStillLoads() {
        // v1 没有元信息字段，旧存档必须还能读回来。
        val legacy = "lumi-project\t1\nname\tOld\nfile\ta.lumi\nval a = 1\n"
        val decoded = decodeProject(legacy).getOrThrow()
        assertEquals("Old", decoded.name)
        assertEquals("val a = 1", decoded.files.single().source)
        assertNull(decoded.accent)
    }

    @Test
    fun multiLineSourcesSurviveTheRoundTrip() {
        val source = "line1\nline2\n\nline4"
        val project = ProjectSnapshot("P", listOf(FileSnapshot("a.lumi", source)))
        val decoded = decodeProject(encodeProject(asProject(project))).getOrThrow()
        assertEquals(source, decoded.files.single().source)
    }

    @Test
    fun garbageIsRejectedWithAReason() {
        val result = decodeProject("not a project")
        assertTrue(result.isFailure)
        assertEquals("不是 Lumi 项目文件", result.exceptionOrNull()?.message)
    }

    @Test
    fun aFutureVersionIsRejected() {
        val result = decodeProject("lumi-project\t99\nname\tX\n")
        assertTrue(result.isFailure)
    }

    @Test
    fun anEmptyProjectStillDecodes() {
        // 新建的项目默认没有文件，存档必须能读回这种状态，
        // 否则「刚建的项目重启后消失」。
        val decoded = decodeProject("lumi-project\t1\nname\tEmpty\n").getOrThrow()
        assertEquals("Empty", decoded.name)
        assertTrue(decoded.files.isEmpty())
    }

    @Test
    fun tabsInNamesAreRejected() {
        assertTrue(!isExportableName("bad\tname"))
        assertTrue(isExportableName("good name"))
    }
}
