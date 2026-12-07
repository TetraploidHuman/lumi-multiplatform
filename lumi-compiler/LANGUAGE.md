# The Lumi Language

[English](#english) · [中文](#中文)

A small, statically typed, expression-oriented language with value semantics.

Every example on this page is compiled and executed by
[`SampleSourceTest`](../shared/test/SampleSourceTest.kt) or the compiler's own suites, so nothing here is aspirational.

---

## English

### Hello, Lumi

```lumi
module Main

val main = {
    println("Hello, Lumi")
    println(1 + 2 * 3)
}
```

Every file starts with exactly one `module` declaration. `main` must be a zero-argument block, and a program has
exactly one of them.

### Values, not references

This is the language's central promise: a value never changes behind your back.

```lumi
val xs = listOf(1, 2, 3)
println(xs.set(0, 9))   // [9, 2, 3]
println(xs)             // [1, 2, 3]  — the original is untouched
```

`==` is structural equality, and it works on lists, characters and your own types:

```lumi
val P = type { val x: Int }

println(P(1) == P(1))          // true
println(listOf(1, 2) == listOf(1, 2))  // true
println('a' == 'a')            // true
```

### Bindings

`val` is a binding; `var` is a rebindable one. **`var` only exists inside blocks** — module top level is `val` only.

```lumi
val answer = 42

val main = {
    var total = 0
    for i in 1..3 do total = total + i
    println(total)   // 6
}
```

Assignment is a statement, not an expression, so `x = y = z` is not something you can write.

### Everything is an expression

Blocks, `if`, `match` and `for` all produce values. A block's value is its last *expression*; if the last thing is a
declaration, the block is `()`.

```lumi
val x = if 1 < 2 do 10 else 20      // 10

val y = if 1 < 2 do {
    10
} else {
    20
}
```

The `do` keyword is not decoration: `{` after a condition would otherwise be ambiguous with a trailing closure
(`if xs.any { it > 0 } do …`).

### Types

Product types are a flat set of fields:

```lumi
val Point = type {
    val x: Int
    val y: Int
}

val origin = Point(0, 0)
println(origin.x)             // 0
println(Point(y = 2, x = 1))  // Point(1, 2)
```

Type parameters are inferred from usage, so the same `type` works at any element type:

```lumi
val Box = type {
    val v: a
}

println(Box(1))     // Box(1)
println(Box("s"))   // Box(s)
```

Sum types list their variants, with optional payloads:

```lumi
val Shape = type {
    Circle(r: Int)
    Empty
}

val area(s) = {
    s match {
        Circle(r) do r * r
        Empty do 0
    }
}
```

`match` must be **exhaustive** — leaving out a variant is a compile error, not a runtime surprise.

`Option` is built in, with `Some(v)` and `None`:

```lumi
val describe(x) = {
    x match {
        Some(v) do "值 ${v}"
        None do "empty"
    }
}
```

### Functions

A function is just a `val` bound to a block. Named parameters, default values and recursion all follow from that.

```lumi
val twice(x) = {
    x * 2
}

val greet(name, greeting: String = "hi") = {
    greeting + " " + name
}

println(greet("x"))                        // hi x
println(greet(name = "x", greeting = "yo")) // yo x
```

Functions return functions:

```lumi
val add(a) = {
    { b in a + b }
}

println(add(1)(2))   // 3
```

Type annotation is optional everywhere and only adds a constraint:

```lumi
val f(x: Int) = { x + 1 }
val g: (Int) -> Int = { x in x + 1 }
```

### Extension methods

You can add methods to any type, including built-in ones:

```lumi
val Point = type { val x: Int }

val Point.doubled = {
    Point(this.x * 2)
}

println(Point(3).doubled())   // Point(6)
```

### Lists

Lumi has no list literal — `[1, 2, 3]` is not syntax. Use `listOf`:

```lumi
val xs = listOf(1, 2, 3)

xs.len()          // 3
xs.get(0)         // 1
xs.isEmpty()      // false
xs.reverse()      // [3, 2, 1]
xs.map { it * 2 } // [2, 4, 6]
xs.filter { it > 1 }
xs.fold(0) { acc, x in acc + x }
xs.any { it > 2 }
xs.all { it > 0 }
```

A trailing closure binds to the last parameter. Inside a one-argument closure you may write `it` instead of naming the
parameter.

### Loops

```lumi
for i in 1..3 do println(i)        // 1 2 3
for i in 1..<3 do println(i)       // 1 2
for i in 3..1 step -1 do println(i)  // 3 2 1
for i in 1..10 step 3 do println(i)  // 1 4 7 10

var n = 0
for n < 3 do n = n + 1             // condition form
```

`break`, `continue` and `return` work as you would expect. `return` is an expression, so it can appear anywhere —
including in the middle of a `match` arm.

### `alt`: unwrap or fall back

`alt` returns the `Some` payload, or evaluates its right side when the value is `None`. The right side is only
evaluated when needed.

```lumi
println(listOf(1).first() alt 0)   // 1
println(listOf().first() alt 0)    // 0
```

### Built-in types

| Type | Literals / notes |
|---|---|
| `Int` | `42`, `-7`, `0xFF`; 64-bit signed; overflow traps |
| `Float64` | `1.5`, `1e7` |
| `Bool` | `true`, `false` |
| `Char` | `'a'` |
| `String` | `"text"`, with `${expr}` interpolation and `\n` `\t` `\"` `\\` |
| `Unit` | `()` |
| `List<T>` | via `listOf(...)` |
| `Option<T>` | `Some(v)` / `None` |

Methods on built-ins:

```lumi
3.abs()        // Int
3.toFloat()
65.toChar()    // 'A'
3.7.toInt()    // 3
'A'.toInt()    // 65
"hello".len()  // 5
"hello".charAt(1)  // 'e'
```

### Operators

```
+  -  *  /  %          arithmetic
==  !=  <  <=  >  >=   comparison
and  or  not           boolean
alt                    Option fallback
```

Arithmetic does **not** mix `Int` and `Float64`: `1 + 1.5` is a type error. Integer division truncates toward zero, and
dividing by zero traps.

### Modules

One `module` per file, and a module may span several files as long as the name is declared once.

```lumi
// greeting.lumi
module Greeting

val greet(name) = {
    "hi " + name
}
```

```lumi
// main.lumi
module Main

import Greeting.*

val main = {
    println(greet("lumi"))
}
```

`import Module.*` brings in that module's types, values and extension methods. A program has exactly one `main`, so
the compiler enforces that across all imported files.

### Formatting

- string interpolation uses `${expr}` — a bare `$name` is **not** interpolation, it prints a literal `$`
- `//` line comments and `/* … */` block comments
- indentation is 4 spaces by convention; the editor inserts them for you

### What is deliberately not here

Lumi is small on purpose. There is no `while` loop (use the `for` condition form), no bitwise operators, and no
exceptions — `panic` traps and unwinds the call stack, printing where it happened. Generic *functions* are not
supported (`val id(x: a) = …` is an error), though `type` declarations may use type parameters, which are inferred at
each use site.

---

## 中文

一门小巧、静态类型、面向表达式、使用值语义的语言。

### Hello, Lumi

```lumi
module Main

val main = {
    println("Hello, Lumi")
    println(1 + 2 * 3)
}
```

每个文件必须以且只以一个 `module` 声明开始。`main` 必须是一个零参块，整个程序恰好有一个。

### 值语义

这是这门语言最重要的承诺：值不会在你背后改变。

```lumi
val xs = listOf(1, 2, 3)
println(xs.set(0, 9))   // [9, 2, 3]
println(xs)             // [1, 2, 3]——原列表没变
```

`==` 是结构相等，对列表、字符和你自己的类型都成立：

```lumi
val P = type { val x: Int }

println(P(1) == P(1))                  // true
println(listOf(1, 2) == listOf(1, 2))  // true
println('a' == 'a')                    // true
```

### 绑定

`val` 是绑定，`var` 是可重新赋值的绑定。**`var` 只能出现在块内**，模块顶层只允许 `val`。

```lumi
val answer = 42

val main = {
    var total = 0
    for i in 1..3 do total = total + i
    println(total)   // 6
}
```

赋值是语句而不是表达式，所以写不出 `x = y = z`。

### 一切皆表达式

块、`if`、`match`、`for` 都有值。块的值是它最后一条**表达式**；若最后一条是声明，块的值是 `()`。

```lumi
val x = if 1 < 2 do 10 else 20      // 10

val y = if 1 < 2 do {
    10
} else {
    20
}
```

`do` 不是装饰：否则条件后面的 `{` 会与尾随闭包歧义（`if xs.any { it > 0 } do …`）。

### 类型

积类型就是一串字段：

```lumi
val Point = type {
    val x: Int
    val y: Int
}

val origin = Point(0, 0)
println(origin.x)             // 0
println(Point(y = 2, x = 1))  // Point(1, 2)
```

类型参数由使用处推断，所以同一个 `type` 对任意元素类型都成立：

```lumi
val Box = type {
    val v: a
}

println(Box(1))     // Box(1)
println(Box("s"))   // Box(s)
```

和类型列出它的各个变体，载荷可选：

```lumi
val Shape = type {
    Circle(r: Int)
    Empty
}

val area(s) = {
    s match {
        Circle(r) do r * r
        Empty do 0
    }
}
```

`match` 必须**穷尽**——漏掉一个变体是编译错误，而不是运行时意外。

`Option` 是内置的，含 `Some(v)` 与 `None`：

```lumi
val describe(x) = {
    x match {
        Some(v) do "值 ${v}"
        None do "空"
    }
}
```

### 函数

函数就是一个绑定到块的 `val`。命名实参、默认值、递归都由这一点自然得出。

```lumi
val twice(x) = {
    x * 2
}

val greet(name, greeting: String = "hi") = {
    greeting + " " + name
}

println(greet("x"))                         // hi x
println(greet(name = "x", greeting = "yo")) // yo x
```

函数可以返回函数：

```lumi
val add(a) = {
    { b in a + b }
}

println(add(1)(2))   // 3
```

类型注解处处可选，写了只是给推断加一条约束：

```lumi
val f(x: Int) = { x + 1 }
val g: (Int) -> Int = { x in x + 1 }
```

### 扩展方法

可以给任何类型加方法，包括内置类型：

```lumi
val Point = type { val x: Int }

val Point.doubled = {
    Point(this.x * 2)
}

println(Point(3).doubled())   // Point(6)
```

### 列表

Lumi 没有列表字面量——`[1, 2, 3]` 不是语法，请用 `listOf`：

```lumi
val xs = listOf(1, 2, 3)

xs.len()          // 3
xs.get(0)         // 1
xs.isEmpty()      // false
xs.reverse()      // [3, 2, 1]
xs.map { it * 2 } // [2, 4, 6]
xs.filter { it > 1 }
xs.fold(0) { acc, x in acc + x }
xs.any { it > 2 }
xs.all { it > 0 }
```

尾随闭包绑定到最后一个形参。单参闭包里可以写 `it` 而不必给形参起名。

### 循环

```lumi
for i in 1..3 do println(i)          // 1 2 3
for i in 1..<3 do println(i)         // 1 2
for i in 3..1 step -1 do println(i)  // 3 2 1
for i in 1..10 step 3 do println(i)  // 1 4 7 10

var n = 0
for n < 3 do n = n + 1               // 条件形式
```

`break`、`continue`、`return` 都按常规工作。`return` 是表达式，因此可以出现在任意位置——包括 `match` 分支中间。

### `alt`：取值或兜底

`alt` 返回 `Some` 里的值；是 `None` 时才求值右侧。右侧只在需要时计算。

```lumi
println(listOf(1).first() alt 0)   // 1
println(listOf().first() alt 0)    // 0
```

### 内置类型

| 类型 | 字面量 / 说明 |
|---|---|
| `Int` | `42`、`-7`、`0xFF`；64 位有符号；溢出会 trap |
| `Float64` | `1.5`、`1e7` |
| `Bool` | `true`、`false` |
| `Char` | `'a'` |
| `String` | `"文本"`，支持 `${expr}` 插值与 `\n` `\t` `\"` `\\` |
| `Unit` | `()` |
| `List<T>` | 通过 `listOf(...)` |
| `Option<T>` | `Some(v)` / `None` |

内置类型上的方法：

```lumi
3.abs()        // Int
3.toFloat()
65.toChar()    // 'A'
3.7.toInt()    // 3
'A'.toInt()    // 65
"hello".len()  // 5
"hello".charAt(1)  // 'e'
```

### 运算符

```
+  -  *  /  %          算术
==  !=  <  <=  >  >=   比较
and  or  not           布尔
alt                    Option 兜底
```

算术**不会**混用 `Int` 与 `Float64`：`1 + 1.5` 是类型错误。整数除法向零截断，除零会 trap。

### 模块

一个文件一个 `module`，同名的多个文件会算作重复声明。

```lumi
// greeting.lumi
module Greeting

val greet(name) = {
    "hi " + name
}
```

```lumi
// main.lumi
module Main

import Greeting.*

val main = {
    println(greet("lumi"))
}
```

`import 模块.*` 会把该模块的类型、值与扩展方法一并引入。整个程序恰好一个 `main`，编译器会跨所有文件检查这一点。

### 书写约定

- 字符串插值用 `${expr}`——裸的 `$name` **不是**插值，会原样打印 `$`
- `//` 行注释与 `/* … */` 块注释
- 缩进约定为 4 个空格，编辑器会自动插入

### 刻意没有的东西

Lumi 是刻意做小的。没有 `while` 循环（用 `for` 的条件形式）、没有位运算符、也没有异常——`panic` 会 trap 并展开调用栈，打印出发生的位置。
泛型**函数**不支持（`val id(x: a) = …` 会报错），但 `type` 声明可以使用类型参数，
它们在每次使用时被推断出来。
