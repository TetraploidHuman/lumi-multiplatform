package lumi.lex

import lumi.diag.Span

/** 词法单元种类。关键字各自成类，parser 因此可以直接 `expect(TokenKind.IN)` 而不必比字符串。 */
enum class TokenKind {
    // 字面量与名字
    INT, FLOAT, STRING, CHAR, IDENT,

    // 关键字
    VAL, VAR, TYPE, MODULE, IMPORT, IN, DO, MATCH, IF, ELSE, FOR, BREAK, CONTINUE, RETURN,
    TRUE, FALSE, AND, OR, NOT, ALT, THIS, WHERE,

    // 符号
    LPAREN, RPAREN, LBRACE, RBRACE, LBRACKET, RBRACKET,
    COMMA, DOT, COLON, ASSIGN,
    EQ, NE, LT, LE, GT, GE, ARROW,
    PLUS, MINUS, STAR, SLASH, PERCENT,
    DOTDOT, DOTDOTLT, UNDERSCORE,

    EOF,
}

/** 字符串字面量的一段：纯文本，或 `${...}` 里的一个表达式源码切片。 */
sealed interface StringPart

class StringText(val text: String) : StringPart

/** [span] 精确覆盖 `${` 与 `}` 之间的表达式文本，供二次词法/语法分析使用。 */
class StringExpr(val span: Span) : StringPart

class Token(
    val kind: TokenKind,
    /** 原始词素，用于错误信息。 */
    val text: String,
    val span: Span,
    /** 该 token 之前是否出现过换行——跨行续写规则依赖它。 */
    val nlBefore: Boolean,
    val intValue: Long = 0L,
    /**
     * 正数 `9223372036854775808`：本身超出 `Long`，只在一元 `-` 下折成最小值。
     * 单独出现仍是错误。
     */
    val minNegand: Boolean = false,
    val floatValue: Double = 0.0,
    val charValue: Char = ' ',
    val stringParts: List<StringPart> = emptyList(),
)

/** 关键字表。`it` 故意不在其中：它是普通标识符，由闭包语法赋予隐式含义。 */
internal val KEYWORDS: Map<String, TokenKind> = mapOf(
    "val" to TokenKind.VAL,
    "var" to TokenKind.VAR,
    "type" to TokenKind.TYPE,
    "module" to TokenKind.MODULE,
    "import" to TokenKind.IMPORT,
    "in" to TokenKind.IN,
    "do" to TokenKind.DO,
    "match" to TokenKind.MATCH,
    "if" to TokenKind.IF,
    "else" to TokenKind.ELSE,
    "for" to TokenKind.FOR,
    "break" to TokenKind.BREAK,
    "continue" to TokenKind.CONTINUE,
    "return" to TokenKind.RETURN,
    "true" to TokenKind.TRUE,
    "false" to TokenKind.FALSE,
    "and" to TokenKind.AND,
    "or" to TokenKind.OR,
    "not" to TokenKind.NOT,
    "alt" to TokenKind.ALT,
    "this" to TokenKind.THIS,
    "where" to TokenKind.WHERE,
)
