package lumi.vm

import lumi.core.CoreProgram
import lumi.eval.LumiTrap
import lumi.eval.internalErrorMessage
import lumi.eval.printTrap
import lumi.platform.Console

/** 编译并执行；返回进程退出码。 */
fun runVm(program: CoreProgram, console: Console): Int = try {
    runModule(compile(program), console)
    0
} catch (limit: VmCodeLimit) {
    // 编码上限不是用户程序的语义错误，措辞上不要混进「运行时错误」。
    console.errorLine("无法编译：${limit.message}")
    1
} catch (trap: LumiTrap) {
    printTrap(console, trap, trap.frames)
    1
} catch (failure: Throwable) {
    printTrap(console, LumiTrap(internalErrorMessage(failure), null, emptyList()), emptyList())
    1
}

