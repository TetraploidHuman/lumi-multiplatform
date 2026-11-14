package lumi.platform

/**
 * 宿主平台抽象。
 *
 * 用**函数记录**而不是 Kotlin 的 `interface` + 实现类：内核只需要「一组能用的操作」，
 * 于是宿主就是几个函数值的组合。Lumi 里对应的正是
 * `val Console = type { val writeLine; val write; … }`（字段是函数类型的积类型），
 * 构造时写 `Console(writeLine = { … }, …)`——没有任何继承关系。
 *
 * 编译器内核（`lumi.*` 的其余部分）只依赖这两个记录，不直接触碰任何宿主 API，
 * 因此 `commonMain` 是唯一的源集，没有 `jvmMain` / `wasmJsMain` 之类的平台代码。
 *
 * **为什么不用 `expect` / `actual`**：这里的差异来自「谁在调用」而不是「跑在哪个平台」。
 * 同一个 JVM 进程里，编辑器要把输出收进内存面板、CLI 要打到终端、测试要断言字符串，
 * 三种行为必须能同时存在。`expect`/`actual` 每个 target 只允许一份实现，
 * 用在这里会让编辑器永远拿不到程序输出。
 *
 * 真正按平台不同的能力（持久化、剪贴板）才用 `expect`/`actual`，
 * 见前端 `shared/src/Platform.kt`。
 *
 * 目前 `lumi-adapter` 注入的是内存实现，`FileSystem` 尚未被任何调用方构造。
 */
class Console(
    /** 输出一行。 */
    val writeLine: (String) -> Unit,
    /** 输出但不换行（`print` 需要）。 */
    val write: (String) -> Unit,
    /** 错误输出一行。 */
    val errorLine: (String) -> Unit,
    /** 读取一行；输入结束返回 null。 */
    val readLine: () -> String?,
)

/**
 * 只读文件系统。Lumi 的编译期不需要写文件，输出交给 [Console]。
 *
 * 目前没有调用方：前端把源码以字符串直接交给编译器，不经过磁盘。
 * 将来若要让 CLI 版读真实文件，就在这里注入基于平台 API 的实现，
 * 编译器内核仍然不用改。
 */
class FileSystem(
    /** 读取文本；失败返回 null（具体原因由调用方组织成诊断）。 */
    val readText: (String) -> String?,
    /** 展开一个可以是文件、也可以是目录的输入路径，返回 .lm 源文件列表。 */
    val collectSources: (String) -> List<String>,
)
