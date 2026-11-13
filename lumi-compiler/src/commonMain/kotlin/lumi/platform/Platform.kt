package lumi.platform

/**
 * 宿主平台抽象。
 *
 * 用**函数记录**而不是 Kotlin 的 `interface` + 实现类：内核只需要「一组能用的操作」，
 * 于是宿主就是几个函数值的组合。Lumi 里对应的正是
 * `val Console = type { val writeLine; val write; … }`（字段是函数类型的积类型），
 * 构造时写 `Console(writeLine = { … }, …)`——没有任何继承关系。
 *
 * 编译器内核（`lumi.*` 的其余部分）只依赖这两个记录，不直接触碰任何宿主 API。
 * 当前宿主在 `nativeMain`：Kotlin/Native 编出 Linux 原生可执行文件。
 * 测试里可注入内存实现，完全不需要真实文件系统。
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

/** 只读文件系统。Lumi 的编译期不需要写文件，输出交给 [Console]。 */
class FileSystem(
    /** 读取文本；失败返回 null（具体原因由调用方组织成诊断）。 */
    val readText: (String) -> String?,
    /** 展开一个可以是文件、也可以是目录的输入路径，返回 .lm 源文件列表。 */
    val collectSources: (String) -> List<String>,
)
