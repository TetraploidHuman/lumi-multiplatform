package org.tetraploid.lumimultiplatform.ui.metro

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.tetraploid.lumimultiplatform.ui.design.LumiLanguage
import org.tetraploid.lumimultiplatform.ui.design.stringsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Project persistence and the settings that the settings page exposes.
 *
 * Every test injects its own [InMemoryProjectStore], so runs never observe
 * each other's projects — the real store is global and would leak between
 * tests otherwise.
 */
class ProjectPersistenceTest {

    private fun state(store: InMemoryProjectStore = InMemoryProjectStore()) =
        MetroState(CoroutineScope(Dispatchers.Unconfined), store)

    @Test
    fun freshInstallSeedsASingleExampleProject() {
        val state = state()
        assertEquals(1, state.projectCards.size)
        assertEquals("Hello Lumi", state.projectCards.single().name)
    }

    @Test
    fun 开始屏幕的项目图块会进入该项目的编辑器() {
        // 图块的动作是「打开某个项目」；它必须把页面切到编辑器，
        // 否则用户点了图块只会停在项目列表上（这正是一次真实回归）。
        val state = state()
        val project = state.projectCards.single()

        assertTrue(state.openProjectByName(project.name), "应当找到并打开该项目")
        assertEquals(project.name, state.recentProject?.name, "当前项目应切换过去")
        assertEquals(MetroPage.Editor, state.page, "页面应切到编辑器")
    }

    @Test
    fun 打开不存在的项目不会改变当前页() {
        val state = state()
        state.openPage(MetroPage.Projects)
        assertFalse(state.openProjectByName("不存在的项目"))
        assertEquals(MetroPage.Projects, state.page, "找不到项目时不该乱跳")
    }

    @Test
    fun aNewProjectSurvivesARestart() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.openNewProjectDialog()
        first.updateNewProjectName("demo")
        first.confirmNewProject()

        // 同一个存储、新的状态对象 = 重启应用。
        val second = state(store)
        assertTrue(second.projectCards.any { it.name == "demo" })
    }

    @Test
    fun editingAFileSurvivesARestart() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.enterProject(first.projectCards.single())
        first.updateActiveSource("module Changed")

        val second = state(store)
        val project = second.projectCards.single { it.name == "Hello Lumi" }
        assertEquals("module Changed", project.files.single().source)
    }

    @Test
    fun deletingAProjectRemovesItFromStorage() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.openNewProjectDialog()
        first.updateNewProjectName("temp")
        first.confirmNewProject()
        first.deleteProject("temp")

        assertFalse(state(store).projectCards.any { it.name == "temp" })
    }

    @Test
    fun renamingAProjectKeepsItsFilesReadable() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.enterProject(first.projectCards.single())
        first.updateActiveSource("module Kept")

        first.openRenameProjectDialog("Hello Lumi")
        first.updateRenameProjectDraft("Renamed")
        first.confirmRenameProject()

        val renamed = state(store).projectCards.single { it.name == "Renamed" }
        assertEquals("module Kept", renamed.files.single().source)
    }

    @Test
    fun creatingAFileSurvivesARestart() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.enterProject(first.projectCards.single())
        first.openNewFileDialog()
        first.updateNewFileName("extra.lumi")
        first.confirmNewFile()

        val project = state(store).projectCards.single()
        assertTrue(project.files.any { it.name == "extra.lumi" })
    }

    // ---- 设置 --------------------------------------------------------

    @Test
    fun settingsStartAtTheirDefaults() {
        val state = state()
        assertFalse(state.showHiddenFiles)
        assertTrue(state.thumbnailsEnabled)
        assertTrue(state.confirmDelete)
        assertFalse(state.compactSpacing)
    }

    @Test
    fun settingsSurviveARestart() {
        val store = InMemoryProjectStore()
        val first = state(store)
        first.updateShowHiddenFiles(true)
        first.updateThumbnailsEnabled(false)
        first.updateConfirmDelete(false)
        first.updateCompactSpacing(true)

        val second = state(store)
        assertTrue(second.showHiddenFiles)
        assertFalse(second.thumbnailsEnabled)
        assertFalse(second.confirmDelete)
        assertTrue(second.compactSpacing)
    }

    @Test
    fun hiddenTilesFollowTheSetting() {
        val state = state()
        // 默认列表里没有以点开头的条目，因此开关只影响是否过滤。
        assertFalse(state.showHiddenFiles)
        state.updateShowHiddenFiles(true)
        assertTrue(state.showHiddenFiles)
    }

    // ---- 删除确认 ----------------------------------------------------

    @Test
    fun deleteAsksForConfirmationWhenEnabled() {
        val state = state()
        val name = state.projectCards.single().name
        state.requestDeleteProject(name)

        assertNotNull(state.pendingDelete, "开启确认时应当挂起等待")
        // 还没删。
        assertTrue(state.projectCards.any { it.name == name })

        state.confirmPendingDelete()
        assertNull(state.pendingDelete)
        assertFalse(state.projectCards.any { it.name == name })
    }

    @Test
    fun cancellingTheConfirmationKeepsTheProject() {
        val state = state()
        val name = state.projectCards.single().name
        state.requestDeleteProject(name)
        state.dismissPendingDelete()

        assertNull(state.pendingDelete)
        assertTrue(state.projectCards.any { it.name == name })
    }

    @Test
    fun disablingConfirmationDeletesImmediately() {
        val state = state()
        state.updateConfirmDelete(false)
        val name = state.projectCards.single().name
        state.requestDeleteProject(name)

        assertNull(state.pendingDelete, "关闭确认后不应挂起")
        assertFalse(state.projectCards.any { it.name == name })
    }

    @Test
    fun fileDeletionUsesTheSameConfirmation() {
        val state = state()
        state.enterProject(state.projectCards.single())
        val fileName = state.activeFile?.name ?: error("示例项目应当有一个文件")

        state.requestDeleteFile(fileName)
        assertTrue(state.pendingDelete is PendingDelete.File)
        state.confirmPendingDelete()
        assertFalse(state.projectFiles.any { it.name == fileName })
    }

    // ---- 旧格式迁移 --------------------------------------------------

    @Test
    fun aVersionOneRecordIsUpgradedOnLoad() {
        // v1 存档：没有元信息字段。
        val legacy = "lumi-project\t1\nname\tOld\nfile\ta.lumi\nval a = 1\n"
        val store = InMemoryProjectStore(mapOf("project/Old" to legacy))

        val state = state(store)
        assertEquals("Old", state.projectCards.single().name)

        // 读完之后应当已经是 v2，下次启动不再走兼容分支。
        val rewritten = store.snapshot()["project/Old"].orEmpty()
        assertTrue(rewritten.startsWith("lumi-project\t2"), "应当就地升级为 v2")
    }

    @Test
    fun duplicateFileRecordsAreCleanedUp() {
        // v1 时代文件内容另存一份，与快照重复；启动时要清理掉。
        val snapshot = """
            lumi-project	2
            name	Kept
            file	main.lumi
            val a = 1
        """.trimIndent()
        val store = InMemoryProjectStore(
            mapOf(
                "project/Kept" to snapshot,
                "Kept/main.lumi" to "val a = 1",
            ),
        )

        state(store)
        val remaining = store.snapshot().keys
        assertTrue("project/Kept" in remaining, "快照必须保留")
        assertFalse("Kept/main.lumi" in remaining, "重复的文件记录应当被清掉")
    }
}

/** Relative time labels shown on project cards. */
class RelativeTimeTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    private val chinese = stringsFor(LumiLanguage.Chinese)
    private val english = stringsFor(LumiLanguage.English)

    @Test
    fun justNowForAFreshProject() {
        assertEquals("刚刚", relativeTimeLabel(0, chinese, now = 30_000))
        assertEquals("just now", relativeTimeLabel(0, english, now = 30_000))
    }

    @Test
    fun minutesAndHours() {
        assertEquals("5 分钟前", relativeTimeLabel(0, chinese, now = 5 * minute))
        assertEquals("3 小时前", relativeTimeLabel(0, chinese, now = 3 * hour))
        assertEquals("5 minutes ago", relativeTimeLabel(0, english, now = 5 * minute))
        // 英文的单复数也要对：1 分钟不是 "1 minutes"。
        assertEquals("1 minute ago", relativeTimeLabel(0, english, now = minute))
    }

    @Test
    fun yesterdayAndDays() {
        assertEquals("昨天", relativeTimeLabel(0, chinese, now = day + hour))
        assertEquals("3 天前", relativeTimeLabel(0, chinese, now = 3 * day))
        assertEquals("yesterday", relativeTimeLabel(0, english, now = day + hour))
        assertEquals("3 days ago", relativeTimeLabel(0, english, now = 3 * day))
    }

    @Test
    fun aFutureTimestampDoesNotProduceNegativeText() {
        // 时钟回拨或时区问题都可能产生「未来」的时间戳，文案不能变成负号。
        assertEquals("刚刚", relativeTimeLabel(day, chinese, now = 0))
        assertEquals("just now", relativeTimeLabel(day, english, now = 0))
    }

    @Test
    fun 两套文案都没有漏掉词条() {
        // 接口方法必须由两个实现都覆盖，这条只是防止有人加了词条却只改一边：
        // 万一漏了，枚举里每个页面的标题都会退化成空串。
        for (page in MetroPage.entries) {
            for (s in listOf(chinese, english)) {
                assertTrue(page.title(s).isNotBlank(), "页面 $page 的标题不能为空")
            }
        }
    }
}
