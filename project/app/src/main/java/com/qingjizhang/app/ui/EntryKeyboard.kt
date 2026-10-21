package com.qingjizhang.app.ui

/**
 * v2.9.2：记账键盘的纯计算逻辑（从 AddEntrySheet 抽出，便于单测）。
 *
 * 四件事：数字 / 小数点 / 退格输入（[applyKey]）、改旧账时的整体替换
 * （[keypadAmount]）、金额文本美化（[trimNumber]）、四则运算求值（[evalExpression]）。
 * 不依赖 Compose，可直接 JUnit 测试。
 */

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
