# Lumi Multiplatform

[English](#english) · [中文](#中文)

---

## English

### What this is

This project has two parts: **a small, elegant code editor** and **a small, elegant programming language**.

The editor is built with Compose Multiplatform. Its design language takes its cue from Windows 10 Mobile
(Windows Phone) and its UWP (Universal Windows Platform) apps — the operating system I once loved most. The UI is
not identical to UWP apps, of course: it also carries some of my thinking about *Multiplatform*. Feature-wise it stays
modest — basic editing and running, nothing more — because I have a habit of accidentally spending most of my time on
the UI (alas).

The language is called **Lumi**, Finnish for *snow*. The name comes from my favourite phone, the Nokia Lumia line,
which ran Windows 10 Mobile (laughs).

### Why Kotlin

Kotlin shaped how I see programming languages. I first met it about three years ago, back in my last year of high
school, and have been stumbling along with it ever since. For a while I was a complete enthusiast, always wanting to
go *Kotlin ALL IN* (let's not bring up the embarrassing part).

I started with Android development — I still remember how miserable Gradle dependency downloads could be — and later
learned Compose Multiplatform, which blew the range of possible targets wide open. To me, CMP's design is not like
UWP's pursuit of uniformity everywhere; it is pragmatic and respects platform differences, reusing as much code as it
reasonably can across platforms.

### Modules

| Module | What it holds |
|---|---|
| [`shared`](./shared) | Compose UI, design system, editor, internationalisation, platform-specific glue |
| [`lumi-compiler`](./lumi-compiler) | The Lumi language: lexer → parser → type checking → Core IR → bytecode / interpreter |
| [`lumi-adapter`](./lumi-adapter) | The only bridge between the UI and the compiler |
| [`desktopApp`](./desktopApp) | Desktop entry point (JVM) |
| [`androidApp`](./androidApp) | Android entry point |
| [`webApp`](./webApp) | Web entry point (Kotlin/Wasm) |

The split matters: `shared` never imports `lumi.*` directly. Everything goes through `lumi-adapter`, so the compiler
can be replaced without touching a single line of UI code.

### The editor

- **Metro shell** — title bar, acrylic navigation panel, start screen with live tiles, page transitions
- **Design system** — colour tokens derived from Material Design 3's tone scale, with contrast checked in tests
- **Themes** — light / dark / follow-system, plus a selectable accent colour
- **Editor** — syntax highlighting, bracket matching, code folding, find and replace, undo/redo, indentation,
  completion, multi-cursor editing
- **Projects** — create from a template, rename, import/export, persistence per platform
- **Languages** — Chinese and English, including follow-system

### The language

Lumi is deliberately small. The interesting part is that it is *complete*: a real pipeline rather than a toy lexer.
**[Read the language guide →](./lumi-compiler/LANGUAGE.md)**

- **Values, not references** — `==` is structural equality; `List.set` returns a new list
- **Expression-oriented** — blocks, `if`, `match` and `for` all produce values
- **Hindley–Milner inference** with an optional type-annotation escape hatch
- **Algebraic data types** — `val Shape = type { Circle(r: Int); Empty }` with exhaustive `match`
- **Two independent backends** — a tree-walking interpreter and a register-based VM, checked against each other
  byte for byte in tests

```lumi
module Main

val main = {
    println("Hello, Lumi")
    println(twice(21))
}

val twice(x) = {
    x * 2
}
```

### Building

The `kotlin` (macOS / Linux) and `kotlin.bat` (Windows) scripts are self-bootstrapping wrappers for the Kotlin
Toolchain: they download the pinned version on first use, so no separate installation is needed.

```bash
./kotlin build              # whole project
./kotlin test               # all tests
./kotlin test -m shared     # a single module
```

On Windows:

```powershell
.\kotlin.bat build
.\kotlin.bat test
```

### Running

```bash
./kotlin run -m desktopApp
./kotlin run -m androidApp
./kotlin run -m webApp
```

### Using the language from a terminal

`lumi-compiler` also works as a standalone CLI, independent of any UI:

```bash
parse <path>...      # lex and parse, dump the syntax tree
check <path>...      # full type check, no execution
core  <path>...      # print the typed Core IR
bytecode <path>...   # compile to register bytecode, disassemble
run   <path>...      # check, then execute (--backend=tree-walk|vm)
doctor               # verify the prelude and builtin tables agree
```

---

## 中文

### 这是什么

本项目有两部分：**一个小而优雅的代码编辑器**，和**一门小而优雅的编程语言**。

编辑器用 Compose Multiplatform 开发，设计语言灵感来自 Windows 10 Mobile（Windows Phone）及其UWP（Universal Windows Platform）应用——那是我曾经最喜欢的操作系统。当然，UI 并不完全与 UWP 应用一样，其中也蕴含了我对所谓「Multiplatform」的一些思考。功能做得比较简单，只有基础的编辑能力与运行能力，因为我总是会不小心把大部分时间花在 UI 上面（无奈）。

编程语言名为 **Lumi**，芬兰语中「雪」的意思。名字来源于我曾经最喜欢的手机——NOKIA Lumia 系列，
它搭载的就是 Windows 10 Mobile 操作系统（笑）。

### 为什么是 Kotlin

可以说 Kotlin 影响了我对编程语言的审美。我从大概 3 年前就接触到了 Kotlin（那会还在上高三），
之后跌跌撞撞学到了现在。曾经有段时间非常狂热，总想要 Kotlin ALL IN（不提羞耻的往事了）。

我最先是接触了 Android 开发（依旧记得 Gradle 的依赖下载很糟心），后来学习了 Compose Multiplatform，开发平台就大幅衍生了。在我看来，CMP 的设计不像 UWP 那样追求处处统一，而是务实地尊重了平台差异，在不同平台中尽可能复用代码。

### 模块划分

| 模块 | 内容 |
|---|---|
| [`shared`](./shared) | Compose UI、设计系统、编辑器、国际化、平台相关实现 |
| [`lumi-compiler`](./lumi-compiler) | Lumi 语言：词法 → 语法 → 类型检查 → Core IR → 字节码 / 解释执行 |
| [`lumi-adapter`](./lumi-adapter) | UI 与编译器之间唯一的桥 |
| [`desktopApp`](./desktopApp) | 桌面入口（JVM） |
| [`androidApp`](./androidApp) | Android 入口 |
| [`webApp`](./webApp) | Web 入口（Kotlin/Wasm） |

这个划分是刻意的：`shared` 从不直接 import `lumi.*`，一切都经过 `lumi-adapter`，
因此换掉整个编译器实现时，UI 代码一行都不用动。

### 编辑器

- **Metro 外壳**——标题栏、亚克力导航面板、带实时磁贴的开始屏幕、页面切换动画
- **设计系统**——颜色令牌由 Material Design 3 的 tone 体系推导，并在测试里校验对比度
- **主题**——浅色 / 深色 / 跟随系统，另有可选的强调色
- **编辑能力**——语法高亮、括号配对、代码折叠、查找替换、撤销重做、缩进、补全、多光标
- **项目**——从模板新建、重命名、导入导出、按平台持久化
- **多语言**——中文与英文，支持跟随系统

### 语言

Lumi 刻意做得很小。有意思的地方在于它是**完整**的：一条真正的编译流水线，而不是玩具词法器。
**[阅读语言指南 →](./lumi-compiler/LANGUAGE.md)**

- **值语义**——`==` 是结构相等；`List.set` 返回新列表
- **面向表达式**——块、`if`、`match`、`for` 都有值
- **Hindley–Milner 类型推断**，并提供可选的类型注解作为逃生舱
- **代数数据类型**——`val Shape = type { Circle(r: Int); Empty }`，配合穷尽性检查的 `match`
- **两个独立后端**——树遍历解释器与寄存器虚拟机，测试里逐字节比对两者结果

```lumi
module Main

val main = {
    println("Hello, Lumi")
    println(twice(21))
}

val twice(x) = {
    x * 2
}
```

### 构建

`kotlin`（macOS / Linux）与 `kotlin.bat`（Windows）是 Kotlin Toolchain 的自举包装脚本：
首次运行时会下载固定版本的工具链，因此无需另外安装。

```bash
./kotlin build              # 整个项目
./kotlin test               # 全部测试
./kotlin test -m shared     # 单个模块
```

Windows 下：

```powershell
.\kotlin.bat build
.\kotlin.bat test
```

### 运行

```bash
./kotlin run -m desktopApp
./kotlin run -m androidApp
./kotlin run -m webApp
```

### 在终端里使用这门语言

`lumi-compiler` 同时是一个独立于任何界面的命令行工具：

```bash
parse <路径>...      # 词法与语法，打印语法树
check <路径>...      # 完整类型检查，不执行
core  <路径>...      # 打印类型化后的 Core IR
bytecode <路径>...   # 编译到寄存器字节码并反汇编
run   <路径>...      # 检查后执行（--backend=tree-walk|vm）
doctor               # 核对前奏与内建表是否对齐
```

---

Learn more about
[Kotlin Multiplatform](https://www.jetbrains.com.cn/en-us/help/kotlin-multiplatform-dev/get-started.html),
[Kotlin Toolchain](https://kotlin-toolchain.org/dev/),
[Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/),
[Kotlin/Wasm](https://kotl.in/wasm/).
