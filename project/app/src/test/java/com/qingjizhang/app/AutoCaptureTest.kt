package com.qingjizhang.app

import com.qingjizhang.app.data.AutoCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.13.0：自动记账的文本解析测试。
 *
 * 这些用例来自微信 / 支付宝 / 银行短信的真实通知格式（以及它们的变体）。
 * 原则是「宁可漏，不可错」：识别不了返回 null 是可以接受的，识别错了是致命的。
 */
class AutoCaptureTest {

    /** 应该能识别的用例用它：识别不出来会让测试直接失败，返回值非空 */
    private fun parseOk(title: String, text: String): AutoCapture.Draft =
        requireNotNull(parse(title, text)) { "应该能识别：$title / $text" }

    private fun parse(title: String, text: String): AutoCapture.Draft? =
        AutoCapture.parse(
            AutoCapture.Input(
                title = title,
                text = text,
                source = AutoCapture.Source.NOTIFICATION,
                happenedAt = 1_700_000_000_000L
            )
        )

    // ---------------- 微信 ----------------

    @Test
    fun `微信支付通知能识别出支出金额`() {
        val d = parseOk("微信支付", "已支付¥32.00")
        assertEquals(3200L, d.amountCents)
        assertTrue(d.isExpense)
        assertTrue("置信度应足够高", d.confidence >= 80)
    }

    @Test
    fun `微信向商户支付能带出商户名`() {
        val d = parseOk("微信支付", "向瑞幸咖啡支付¥32.00")
        assertEquals("瑞幸咖啡", d.merchant)
        assertEquals(3200L, d.amountCents)
    }

    @Test
    fun `微信收款算收入`() {
        val d = parseOk("微信支付", "微信支付收款¥100.00")
        assertEquals(10000L, d.amountCents)
        assertFalse("收款不该记成支出", d.isExpense)
    }

    // ---------------- 支付宝 ----------------

    @Test
    fun `支付宝支付成功通知`() {
        val d = parseOk("支付宝", "支付成功 ¥25.50")
        assertEquals(2550L, d.amountCents)
        assertTrue(d.isExpense)
    }

    @Test
    fun `支付宝口语化文案也能识别`() {
        val d = parseOk("支付宝", "你已成功付款 32.00 元")
        assertEquals(3200L, d.amountCents)
    }

    @Test
    fun `付款给某某能提商户`() {
        val d = parseOk("支付宝", "付款给张三 50元")
        assertEquals("张三", d.merchant)
        assertEquals(5000L, d.amountCents)
    }

    @Test
    fun `退款算收入`() {
        val d = parseOk("支付宝", "退款成功 ¥32.00")
        assertEquals(3200L, d.amountCents)
        assertFalse(d.isExpense)
    }

    // ---------------- 银行短信 ----------------

    @Test
    fun `银行短信的元金额也能识别`() {
        val d = parseOk("95588", "您尾号1234的储蓄卡消费支出32.00元，余额1000.00元")
        assertEquals("尾号不能被当成金额", 3200L, d.amountCents)
        assertTrue(d.isExpense)
    }

    @Test
    fun `带千分位的金额能正确解析`() {
        val d = parseOk("银行", "消费支出 12,345.67 元")
        assertEquals(1234567L, d.amountCents)
    }

    // ---------------- 干扰项 ----------------

    @Test
    fun `时间数字不会被当成金额`() {
        val d = parseOk("微信支付", "19:31 支付成功 ¥8.00")
        assertEquals(800L, d.amountCents)
    }

    @Test
    fun `优惠券通知不识别`() {
        assertNull(parse("支付宝", "你有一张 5 元优惠券即将过期，支付可用"))
    }

    @Test
    fun `验证码不识别`() {
        assertNull(parse("银行", "验证码 123456，您正在进行支付操作"))
    }

    @Test
    fun `账单提醒不识别`() {
        assertNull(parse("信用卡", "您的账单已出，本期应还 3200.00 元"))
    }

    @Test
    fun `只有金额没有支付动作不识别`() {
        assertNull(parse("微信", "今日步数 8000"))
    }

    @Test
    fun `零元和异常大额都不识别`() {
        assertNull(parse("微信支付", "已支付¥0.00"))
        assertNull(parse("微信支付", "已支付¥9999999.00"))
    }

    // ---------------- 格式兼容 ----------------

    @Test
    fun `全角数字与符号能识别`() {
        val d = parseOk("支付宝", "支付成功 ￥３２．５０")
        assertEquals(3250L, d.amountCents)
    }

    @Test
    fun `没有小数点的整数金额`() {
        val d = parseOk("微信支付", "已支付¥8")
        assertEquals(800L, d.amountCents)
    }

    @Test
    fun `备注会带上原文便于确认`() {
        val d = parseOk("支付宝", "支付成功 ¥25.50")
        assertTrue("备注不该是空的", d.note.isNotEmpty())
    }

    @Test
    fun `剪贴板来源也能解析`() {
        val d = requireNotNull(
            AutoCapture.parse(
                AutoCapture.Input(
                    title = "",
                    text = "微信支付 已支付¥66.00",
                    source = AutoCapture.Source.CLIPBOARD
                )
            )
        ) { "剪贴板文本应该能识别" }
        assertEquals(AutoCapture.Source.CLIPBOARD, d.source)
        assertEquals(6600L, d.amountCents)
    }

    @Test
    fun `太短的文本直接返回空`() {
        assertNull(parse("", "支付"))
    }
}
