package com.qingjizhang.app

import com.qingjizhang.app.ui.keypadPress
import com.qingjizhang.app.ui.prettyExpr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.33.0：常驻运算符键盘的状态机测试。
 *
 * 键盘从「数字 / 计算器两套布局」合并成一套之后，金额、算式、待替换标记三份状态
 * 必须一起变（见 `keypadPress`）。这里按「用户一连串按键」写用例，
 * 而不是逐个函数测 —— 状态机真正会出错的地方在按键之间。
 */
class KeypadPressTest {

    /** 模拟连按：从空面板开始 */
    private fun taps(vararg keys: String, amount: String = "", expr: String = "", pending: Boolean = false): Triple<String, String, Boolean> {
        var a = amount
        var e = expr
        var p = pending
        keys.forEach { k ->
            val r = keypadPress(a, e, k, p)
            a = r.amount
            e = r.expr
            p = r.replacePending
        }
        return Triple(a, e, p)
    }

    // ---------------- 基本输入 ----------------

    @Test
    fun 数字直接拼金额_不产生算式() {
        val (a, e, _) = taps("1", "2", ".")
        assertEquals("12.", a)
        assertEquals("", e)
    }

    @Test
    fun 首次按运算符_拿当前金额起算() {
        val (a, e, _) = taps("+", amount = "12.5")
        assertEquals("12.5", a)   // 金额不动，等求值时才改
        assertEquals("12.5+", e)
    }

    @Test
    fun 空金额按运算符_从零起算() {
        val (_, e, _) = taps("+")
        assertEquals("0+", e)
    }

    // ---------------- 算式内的数字与小数点 ----------------

    @Test
    fun 算式里连按两个运算符_后者替换前者() {
        val (_, e, _) = taps("+", "-", amount = "9")
        assertEquals("9-", e)
    }

    @Test
    fun 算式里每段只允许一个小数点() {
        val (_, e, _) = taps("1", ".", "5", ".", amount = "1", expr = "1+")
        // 起点是 1+1.5，再多按一个点应该被忽略
        assertEquals("1+1.5", e)
    }

    @Test
    fun 算式里小数最多两位() {
        val (_, e, _) = taps("1", ".", "2", "3", "4", expr = "3+")
        assertEquals("3+1.23", e)   // 第三位小数按不进去
    }

    @Test
    fun 算式里一段整数最多九位() {
        val (_, e, _) = taps("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", expr = "5+")
        assertEquals("5+123456789", e)
    }

    @Test
    fun 算式里段首零被新数字顶替() {
        val (_, e, _) = taps("0", "5", expr = "12+")
        assertEquals("12+5", e)
    }

    @Test
    fun 运算符后按小数点_补成零点几() {
        val (_, e, _) = taps(".", expr = "7*")
        assertEquals("7*0.", e)
    }

    // ---------------- 求值与退格 ----------------

    @Test
    fun 等号按优先级求值() {
        // 2 + 3 × 4 = 14（厘米记账是左到右的 20，这里刻意不抄）
        val (a, e, _) = taps("2", "+", "3", "*", "4", "=")
        assertEquals("14", a)
        assertEquals("", e)
    }

    @Test
    fun 除零不当崩_结果为0() {
        val (a, _, _) = taps("8", "/", "0", "=")
        assertEquals("0", a)
    }

    @Test
    fun 等号在金额态不改任何东西() {
        val (a, e, _) = taps("=", amount = "88.5")
        assertEquals("88.5", a)
        assertEquals("", e)
    }

    @Test
    fun 退格在算式末删一位() {
        val (_, e, _) = taps("del", expr = "12+34")
        assertEquals("12+3", e)
    }

    @Test
    fun 退格把算式删空后_回到金额态() {
        // 12+ → 12 → 1 → 空：删空即作废整段算式，金额保持原值（12.5）
        val (a, e, _) = taps("del", "del", "del", amount = "12.5", expr = "12+")
        assertEquals("12.5", a)
        assertEquals("", e)
    }

    @Test
    fun 退格在金额态删一位() {
        val (a, e, _) = taps("del", amount = "123")
        assertEquals("12", a)
        assertEquals("", e)
    }

    // ---------------- 清空与编辑态 ----------------

    @Test
    fun 清空把金额和算式一起清掉() {
        val (a, e, p) = taps("clear", amount = "12", expr = "12+3", pending = true)
        assertEquals("", a)
        assertEquals("", e)
        assertFalse(p)
    }

    @Test
    fun 改旧账时首键整体替换_但在算式里不生效() {
        // 金额态：替换旧金额
        val replaced = keypadPress("88.00", "", "5", replacePending = true)
        assertEquals("5", replaced.amount)
        assertFalse(replaced.replacePending)
        // 算式态：只往算式末尾追加，不会把整段算式清掉
        val appended = keypadPress("88.00", "3+", "5", replacePending = true)
        assertEquals("88.00", appended.amount)
        assertEquals("3+5", appended.expr)
    }

    @Test
    fun 按运算符会清掉待替换标记() {
        val r = keypadPress("88.00", "", "+", replacePending = true)
        assertFalse(r.replacePending)
        assertEquals("88.00+", r.expr)
    }

    // ---------------- 上屏 ----------------

    @Test
    fun 算式上屏用乘除减号() {
        assertEquals("12.5+3×2", prettyExpr("12.5+3*2"))
        assertEquals("10÷4−1", prettyExpr("10/4-1"))
        assertTrue(prettyExpr("1+2").none { it == '*' || it == '/' })
    }
}
