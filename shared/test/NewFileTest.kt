package org.tetraploid.lumimultiplatform.ui.metro

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.tetraploid.lumimultiplatform.lumi.LumiCompilerImpl
import org.tetraploid.lumimultiplatform.lumi.LumiSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 新建文件的状态流测试。
 *
 * 这些用例直接驱动 `MetroState`，不涉及界面：
 * 「加号 → 填名字 → 确认」本来就应该是一条可测试的状态变换。
 */
class NewFileTest {

    /**
     * 构造一个已经进入空项目的状态。
     *
     * 用普通 [CoroutineScope] 而不是 `MainScope`：状态的 toast 只在协程里延时，
     * 测试不关心它，而 `MainScope` 在无 UI 的测试环境里没有 dispatcher。
     */
    private fun stateWithProject(): MetroState {
        // 用内存存储：真实存储是全局的，测试之间会互相看到对方留下的项目。
        val state = MetroState(CoroutineScope(Dispatchers.Unconfined), InMemoryProjectStore())
        // 建一个空项目并进入它，复现「新建项目之后」的状态。
        state.openNewProjectDialog()
        state.updateNewProjectName("demo")
        state.confirmNewProject()
        state.enterProject(state.projectCards.last())
        return state
    }

    @Test
    fun `新建项目是空的但可以新建文件`() {
        val state = stateWithProject()
        assertEquals("demo", state.recentProject?.name)
        assertTrue(state.projectFiles.isEmpty(), "新建项目应当没有文件")

        state.openNewFileDialog()
        assertTrue(state.newFileOpen, "加号应当打开对话框")
        state.updateNewFileName("main.lm")
        assertTrue(state.canCreateFile, "合法名字应当可以创建")

        state.confirmNewFile()
        assertEquals(1, state.projectFiles.size, "创建后文件应出现在列表里")
        assertEquals("main.lm", state.activeFile?.name, "新文件应当被自动选中")
        assertFalse(state.newFileOpen, "创建后对话框应当关闭")
    }

    @Test
    fun `空名字不能创建`() {
        val state = stateWithProject()
        state.openNewFileDialog()
        state.updateNewFileName("   ")
        assertFalse(state.canCreateFile)

        state.confirmNewFile()
        assertTrue(state.projectFiles.isEmpty(), "空名字不应该创建任何文件")
    }

    @Test
    fun `重名不能创建`() {
        val state = stateWithProject()
        state.openNewFileDialog()
        state.updateNewFileName("main.lm")
        state.confirmNewFile()

        state.openNewFileDialog()
        state.updateNewFileName("main.lm")
        assertFalse(state.canCreateFile, "同名文件应当被拒绝")

        state.confirmNewFile()
        assertEquals(1, state.projectFiles.size, "仍然只有一个文件")
    }

    @Test
    fun `新文件的内容是可以直接运行的 Lumi 程序`() {
        val state = stateWithProject()
        state.openNewFileDialog()
        state.updateNewFileName("hello.lm")
        state.confirmNewFile()

        val file = assertNotNull(state.activeFile)
        // 直接把模板交给编译器：能编过、能跑出输出，才算「可用的起点」。
        val result = LumiCompilerImpl.run(LumiSource(file.name, file.source))
        assertFalse(result.hasErrors, "新文件模板不应有诊断：${result.issues}")
        assertTrue(result.output.isNotEmpty(), "模板应当能打印出内容：${result.output}")
    }

    @Test
    fun `取消对话框不留下状态`() {
        val state = stateWithProject()
        state.openNewFileDialog()
        state.updateNewFileName("temp.lm")
        state.dismissNewFileDialog()

        assertFalse(state.newFileOpen)
        assertEquals("", state.newFileName, "取消后名字应当清空")
        assertTrue(state.projectFiles.isEmpty())
    }

    @Test
    fun `新建项目默认不带文件`() {
        val state = stateWithProject()
        assertEquals(MetroData.ProjectTemplate.Empty, state.newProjectTemplate)
        assertTrue(state.projectFiles.isEmpty())
    }

    @Test
    fun `选择Hello模板后新建的项目自带可运行文件`() {
        val state = MetroState(CoroutineScope(Dispatchers.Unconfined), InMemoryProjectStore())
        state.openNewProjectDialog()
        state.updateNewProjectName("demo")
        state.updateNewProjectTemplate(MetroData.ProjectTemplate.Hello)
        state.confirmNewProject()
        state.enterProject(state.projectCards.last())

        val file = assertNotNull(state.projectFiles.singleOrNull())
        assertEquals("main.lumi", file.name)
        val result = LumiCompilerImpl.run(LumiSource(file.name, file.source))
        assertFalse(result.hasErrors, "模板应当能编译：${result.issues}")
        assertEquals(listOf("Hello, Lumi"), result.output)
    }

    @Test
    fun `选择多文件模板后新建的项目有两个文件`() {
        val state = MetroState(CoroutineScope(Dispatchers.Unconfined), InMemoryProjectStore())
        state.openNewProjectDialog()
        state.updateNewProjectName("demo")
        state.updateNewProjectTemplate(MetroData.ProjectTemplate.MultiFile)
        state.confirmNewProject()
        state.enterProject(state.projectCards.last())

        assertEquals(
            listOf("main.lumi", "greeting.lumi"),
            state.projectFiles.map { it.name },
            "多文件模板应当产出入口与库两个标签页",
        )
        // 入口排在第一个，进入项目就落在可运行的 main 上。
        assertEquals("main.lumi", state.activeFile?.name)
    }

    @Test
    fun `没有项目时不能创建文件`() {
        // 空存储：没有可恢复的项目，但仍会给出一个 Hello Lumi 示例，
        // 因此这里断言的是「还没进入任何项目」，而不是「列表为空」。
        val state = MetroState(CoroutineScope(Dispatchers.Unconfined), InMemoryProjectStore())
        assertNull(state.recentProject)
        state.openNewFileDialog()
        state.updateNewFileName("main.lm")
        assertFalse(state.canCreateFile, "没有项目时没有可写入的位置")
    }
}
