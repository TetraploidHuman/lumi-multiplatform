package lumi.driver

import lumi.core.CoreProgram
import lumi.eval.runProgram
import lumi.platform.Console
import lumi.vm.runVm

/**
 * 执行后端：一个名字加一个执行函数。
 *
 * 前端只认 [CoreProgram]，因此换执行方式是纯粹的加法——`lex` / `parse` / `sema`
 * 一行都不用动。这也是「执行是独立的一层」这句话在代码里的落点。
 *
 * - `tree-walk`：直接递归解释 Core IR，最直白；
 * - `vm`：Core IR 先编译成定长指令，再由一个取指循环执行。
 */
class Backend(
    /** 展示名，`lumi run --backend=<name>` 会用到。 */
    val name: String,
    /** 执行程序；返回进程退出码（0 表示成功）。 */
    val execute: (CoreProgram, Console) -> Int,
)

private val BACKENDS = listOf(
    Backend("tree-walk", execute = { program, console -> runProgram(program, console) }),
    Backend("vm", ::runVm),
)

/** `lumi run` 默认用的后端。 */
const val DEFAULT_BACKEND: String = "tree-walk"

/** 所有能用的后端名，用于 `--backend=` 的报错信息。 */
val KNOWN_BACKENDS: List<String> = BACKENDS.map { it.name }

fun createBackend(name: String): Backend? = BACKENDS.firstOrNull { it.name == name }
