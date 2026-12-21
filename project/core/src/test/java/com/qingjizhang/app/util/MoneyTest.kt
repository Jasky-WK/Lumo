package com.qingjizhang.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 从 app 的 LogicTest 迁入的金额 / 日期纯函数测试，确保抽到 :core 后行为不变 */
class MoneyTest {

    @Test
    fun moneyTextAndParse() {
        assertEquals("1,234.56", Money.text(123456))
        assertEquals("0.00", Money.text(0))
        assertEquals("0.05", Money.text(5))
        assertEquals("¥12,000.00", Money.withSymbol(1200000))
        assertEquals("-1.00", Money.text(-100))
        assertEquals("1,235", Money.textInt(123456)) // textInt 按 Math.round 四舍五入到元

        assertEquals(123456L, Money.parse("1234.56"))
        assertEquals(123456L, Money.parse("1,234.56"))
        assertEquals(123456L, Money.parse("¥1234.56"))
        assertEquals(1200000L, Money.parse("12000"))
        assertEquals(5L, Money.parse("0.05"))
        assertEquals(30L, Money.parse("0.30"))
        assertEquals(1999L, Money.parse("19.99"))
        assertEquals("19.99", Money.text(1999))

        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("."))
        assertNull(Money.parse("-5"))
    }

    @Test
    fun moneySignedAndShort() {
        assertEquals("+1.00", Money.signed(100))
        assertEquals("-1.00", Money.signed(-100))
        assertEquals("1.3万", Money.short(1300000))
        assertEquals("19.99", Money.short(1999))
    }
}
