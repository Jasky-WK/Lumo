package com.qingjizhang.app.ui

/**
 * v2.9.2：记账键盘的纯计算逻辑（从 AddEntrySheet 抽出，便于单测）。
 *
 * 五件事：数字 / 小数点 / 退格输入（[applyKey]）、改旧账时的整体替换
 * （[keypadAmount]）、金额文本美化（[trimNumber]）、四则运算求值（[evalExpression]）、
 * 常驻运算符键盘的状态机（[keypadPress]，v2.33.0）。
 * 不依赖 Compose，可直接 JUnit 测试。
 */

/** 键盘里的运算符键（ASCII 存储，显示时走 [prettyExpr]） */
/**
 * 四则运算符的内部键名。**顺序即键盘左列的竖排顺序**（+ − × ÷），
 * 用 List 而不是 Set 就是为了让键盘能直接 `forEach` 排版。
 */
internal val KEYPAD_OPS = listOf("+", "-", "*", "/")

/** 算式最长字符数。超过就不再追加 —— 金额行只有一行，再长也只能省略号 */
internal const val EXPR_MAX_LEN = 24

/** 算式上屏用的符号：`* / -` 换成 `× ÷ −`（用户认得的写法） */
internal fun prettyExpr(expr: String): String =
    expr.replace("*", "×").replace("/", "÷").replace("-", "−")

/**
 * 一次按键之后的完整键盘状态。
 *
 * 三份状态必须一起变：金额、算式、以及「编辑旧账时首键整体替换」的标记。
 * 拆成三个散落的 var 时最容易漏掉其中一份（比如按了运算符却没清替换标记，
 * 之后按数字会把算式清掉换成单个数字）。
 */
internal data class KeypadResult(
    /** 没有算式时上屏的金额文本 */
    val amount: String,
    /** 算式；空 = 不在算式态 */
    val expr: String,
    val replacePending: Boolean = false
)

/**
 * v2.33.0：常驻运算符键盘的纯状态机。
 *
 * 运算符不用再切「计算器模式」——任何时刻按 `+ - × ÷` 都会把当前金额接进算式，
 * 之后按的数字进算式，按 `=` 或直接保存时才求值写回金额。
 * 求值仍走 [evalExpression] 的优先级版（`2+3×4 = 14`，不是左到右的 20）。
 *
 * 键名：[clear] 清空、[del] 退格、`=` 求值，其余为数字 / 小数点 / 运算符。
 */
internal fun keypadPress(
    amount: String,
    expr: String,
    key: String,
    replacePending: Boolean = false
): KeypadResult {
    if (key == "clear") return KeypadResult("", "", false)
    val inExpr = expr.isNotEmpty()
    return when (key) {
        "=" -> if (!inExpr) KeypadResult(amount, "", false)
        else KeypadResult(trimNumber(evalExpression(expr)), "", false)

        "del" -> {
            if (!inExpr) {
                KeypadResult(applyKey(amount, "del"), "", false)
            } else {
                val next = expr.dropLast(1)
                // 退到只剩一个孤零零的运算符（或空）时，整段算式作废，回到金额输入
                if (next.isEmpty() || next.all { it in "+-*/" }) KeypadResult(amount, "", false)
                else KeypadResult(amount, next, false)
            }
        }

        in KEYPAD_OPS -> {
            val base = if (inExpr) expr else amount.ifBlank { "0" }
            KeypadResult(amount, appendOp(base, key), false)
        }

        // 数字 / 小数点
        else -> if (inExpr) {
            KeypadResult(amount, appendDigit(expr, key), false)
        } else {
            val (next, pending) = keypadAmount(amount, key, replacePending)
            KeypadResult(next, "", pending)
        }
    }
}

/** 算式里最后一段数字（`12+3.5` → `3.5`） */
private fun exprTail(expr: String): String =
    expr.split(Regex("[+\\-*/]")).lastOrNull() ?: ""

private fun appendDigit(expr: String, d: String): String {
    if (expr.length >= EXPR_MAX_LEN) return expr
    // 刚开头或刚按完运算符：这一段从零开始
    if (expr.isEmpty() || expr.last() in "+-*/") {
        return if (d == ".") expr + "0." else expr + d
    }
    val tail = exprTail(expr)
    if (d == ".") return if (tail.contains(".")) expr else expr + "."
    val dot = tail.indexOf('.')
    if (dot >= 0) {
        // 小数最多两位，和金额输入一致
        if (tail.length - dot - 1 >= 2) return expr
    } else if (tail.length >= 9) {
        return expr
    }
    // 一段里单独的 0 被新数字顶替：按 0 再按 5 应该是 5，不是 05
    return if (tail == "0") expr.dropLast(1) + d else expr + d
}

private fun appendOp(expr: String, op: String): String {
    if (expr.isEmpty()) return "0$op"
    var e = expr
    if (e.last() == '.') e += "0"
    if (e.last() in "+-*/") e = e.dropLast(1)
    if (e.length >= EXPR_MAX_LEN) return e
    return e + op
}

internal fun applyKey(current: String, key: String): String {
    var v = current
    when (key) {
        "del" -> v = if (v.isEmpty()) "" else v.dropLast(1)
        "." -> if (!v.contains(".")) v = if (v.isEmpty()) "0." else "$v."
        "00" -> if (v.isNotEmpty() && v != "0") v += "00"
        else -> v = if (v == "0") key else v + key
    }
    val dot = v.indexOf('.')
    if (dot >= 0 && v.length - dot > 3) v = v.substring(0, dot + 3)
    if (v.replace(".", "").length > 9) return current
    return v
}

internal fun keypadAmount(current: String, key: String, replacePending: Boolean): Pair<String, Boolean> {
    if (replacePending) {
        return when {
            key == "del" -> applyKey(current, key) to false
            key == "." -> "0." to false
            key.length == 1 && key[0].isDigit() -> key to false
            else -> applyKey(current, key) to false
        }
    }
    return applyKey(current, key) to false
}

internal fun trimNumber(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "0"
    val rounded = Math.round(v * 100) / 100.0
    return if (rounded == Math.floor(rounded)) rounded.toLong().toString()
    else rounded.toString()
}

internal fun evalExpression(expr: String): Double {
    val clean = expr.replace("×", "*").replace("÷", "/").replace("−", "-")
        .filter { it.isDigit() || it == '.' || it == '+' || it == '-' || it == '*' || it == '/' }
        .trimEnd('+', '-', '*', '/', '.')
    if (clean.isBlank()) return 0.0
    val tokens = Regex("(\\d+\\.?\\d*)|[+\\-*/]").findAll(clean).map { it.value }.toList()
    if (tokens.isEmpty()) return 0.0
    val nums = mutableListOf<Double>()
    val ops = mutableListOf<String>()
    var expectNum = true
    tokens.forEach { tk ->
        if (tk[0].isDigit() || tk[0] == '.') {
            nums += tk.toDoubleOrNull() ?: 0.0
            expectNum = false
        } else if (!expectNum) {
            ops += tk
            expectNum = true
        }
    }
    if (nums.isEmpty()) return 0.0
    if (nums.size == 1) return nums[0]
    val n = mutableListOf(nums[0])
    val o = mutableListOf<String>()
    for (i in ops.indices) {
        val b = nums.getOrNull(i + 1) ?: break
        if (ops[i] == "*" || ops[i] == "/") {
            val a = n.removeAt(n.size - 1)
            n += if (ops[i] == "*") a * b else if (b == 0.0) 0.0 else a / b
        } else {
            o += ops[i]
            n += b
        }
    }
    var r = n[0]
    for (i in o.indices) {
        val b = n.getOrNull(i + 1) ?: break
        r = if (o[i] == "+") r + b else r - b
    }
    return r
}
