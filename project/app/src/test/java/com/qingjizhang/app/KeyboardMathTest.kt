package com.qingjizhang.app

import com.qingjizhang.app.ui.applyKey
import com.qingjizhang.app.ui.evalExpression
import com.qingjizhang.app.ui.keypadAmount
import com.qingjizhang.app.ui.trimNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * v2.9.2：记账键盘计算的回归测试（从 AddEntrySheet 抽出为纯函数之后补的）。
 *
 * 覆盖：数字/小数点/退格输入、两位小数截断、9 位上限、改旧账时的整体替换、
 * 金额文本美化、四则运算优先级与除零。
 */
class KeyboardMathTest {

    // ---------------- applyKey ----------------

    @Test
    fun applyKey_数字累加() {
        assertEquals("12", applyKey("1", "2"))
        assertEquals("125", applyKey("12", "5"))
    }

    @Test
    fun applyKey_前导零不保留() {
        assertEquals("5", applyKey("0", "5"))
        assertEquals("0", applyKey("0", "0"))
    }

    @Test
    fun applyKey_只允许一个小数点() {
        assertEquals("1.2", applyKey("1.2", "."))
        assertEquals("0.", applyKey("", "."))
        assertEquals("0.5", applyKey("0.", "5"))
    }

    @Test
    fun applyKey_小数最多两位() {
        assertEquals("12.34", applyKey("12.34", "5"))
        assertEquals("0.99", applyKey("0.99", "9"))
    }

    @Test
    fun applyKey_退格() {
        assertEquals("1", applyKey("12", "del"))
        assertEquals("", applyKey("", "del"))
    }

    @Test
    fun applyKey_最多九位数字() {
        val nine = "123456789"
        // 已经 9 位，再按数字应保持原样
        assertEquals(nine, applyKey(nine, "5"))
        // 小数部分也算数字位：12345678.9 已经有 9 位，再按就保持原样
        assertEquals("12345678.9", applyKey("12345678.9", "9"))
    }

    @Test
    fun applyKey_双零键() {
        assertEquals("1200", applyKey("12", "00"))
        assertEquals("0", applyKey("0", "00"))
        assertEquals("", applyKey("", "00"))
    }

    // ---------------- keypadAmount ----------------

    @Test
    fun keypadAmount_改旧账时首键整体替换() {
        val (v1, p1) = keypadAmount("88.00", "7", replacePending = true)
        assertEquals("7", v1)
        assertFalse(p1)
    }

    @Test
    fun keypadAmount_改旧账时小数点从零开始() {
        val (v, p) = keypadAmount("88.00", ".", replacePending = true)
        assertEquals("0.", v)
        assertFalse(p)
    }

    @Test
    fun keypadAmount_改旧账时退格仍是删除一位() {
        val (v, p) = keypadAmount("88", "del", replacePending = true)
        assertEquals("8", v)
        assertFalse(p)
    }

    @Test
    fun keypadAmount_普通输入等价于applyKey() {
        val (v, p) = keypadAmount("12", "3", replacePending = false)
        assertEquals("123", v)
        assertFalse(p)
    }

    // ---------------- trimNumber ----------------

    @Test
    fun trimNumber_整数去掉小数部分() {
        assertEquals("12", trimNumber(12.0))
        assertEquals("0", trimNumber(0.0))
    }

    @Test
    fun trimNumber_保留两位并四舍五入() {
        assertEquals("12.34", trimNumber(12.34))
        assertEquals("12.35", trimNumber(12.345))
    }

    @Test
    fun trimNumber_非法值归零() {
        assertEquals("0", trimNumber(Double.NaN))
        assertEquals("0", trimNumber(Double.POSITIVE_INFINITY))
    }

    // ---------------- evalExpression ----------------

    @Test
    fun eval_先乘除后加减() {
        assertEquals(18.5, evalExpression("12.5+3*2"), 1e-9)
        assertEquals(14.0, evalExpression("2+3*4"), 1e-9)
        assertEquals(5.0, evalExpression("10-10/2"), 1e-9)
    }

    @Test
    fun eval_除以零返回零() {
        assertEquals(0.0, evalExpression("10/0"), 1e-9)
    }

    @Test
    fun eval_尾部运算符被忽略() {
        assertEquals(5.0, evalExpression("5-"), 1e-9)
        assertEquals(5.0, evalExpression("5+"), 1e-9)
    }

    @Test
    fun eval_空表达式与纯运算符() {
        assertEquals(0.0, evalExpression(""), 1e-9)
        assertEquals(0.0, evalExpression("+"), 1e-9)
    }

    @Test
    fun eval_单个数字() {
        assertEquals(42.5, evalExpression("42.5"), 1e-9)
    }
}
