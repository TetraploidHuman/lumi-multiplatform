package org.tetraploid.lumimultiplatform.ui.metro

import kotlin.test.Test
import kotlin.test.assertEquals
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
        summary = "",
        languages = "",
        updated = "",
        accent = Metro.Accent,
        files = snapshot.files.map { MetroProjectFile(it.name, it.source) },
    )

    @Test
    fun encodeThenDecodeRoundTrips() {
        val original = snapshot()
        val decoded = decodeProject(encodeProject(asProject(original))).getOrThrow()
        assertEquals(original, decoded)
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
    fun aProjectWithoutFilesIsRejected() {
        val result = decodeProject("lumi-project\t1\nname\tEmpty\n")
        assertTrue(result.isFailure)
    }

    @Test
    fun tabsInNamesAreRejected() {
        assertTrue(!isExportableName("bad\tname"))
        assertTrue(isExportableName("good name"))
    }
}
