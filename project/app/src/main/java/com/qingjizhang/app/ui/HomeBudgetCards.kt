package com.qingjizhang.app.ui

import androidx.compose.ui.graphics.Color
import com.qingjizhang.app.util.Money

/**
 * 首页模块用到的几个**共享令牌**。
 *
 * v2.67.0：原来这个文件里还画着「预算半宽卡 + 攒钱半宽卡」（`HomeCardsRow` / `BudgetPagerCard` /
 * `SavingCard`…）。六模块合并成一条横滑带之后，卡片视觉全部搬进了 [HomeModuleStrip]，
 * 这里只留两张卡都要用的东西：
 *
 * - [amountText]：卡面上的金额写法（一万以内只到元）
 * - [BudgetOk] / [BudgetWarn] / [BudgetOver]：预算三档色，预算中心页也在用
 * - [SavingGreen]：攒钱固定绿，攒钱页也在用
 *
 * 颜色都**不吃主题色**：主题可选黄色 / 粉色，卡面压白字会读不出来。
 */

/**
 * 卡里的金额：一万以内**只到元**（¥1,890），超过才用「万」。
 *
 * 不用 Money.text 是因为它带两位小数（¥1,890.00），9 个字符在 22sp 下正好顶到卡边；
 * 也不直接全用 Money.short，因为 3,200 会原样输出成带小数的长串。
 */
internal fun amountText(cents: Long): String {
    val yuan = Math.abs(cents) / 100
    return if (yuan >= 10_000) Money.short(cents)
    else String.format(java.util.Locale.CHINA, "%,d", yuan)
}

/** 预算三档色：够用 / 快用完（≥80%）/ 超支 */
internal val BudgetOk = listOf(Color(0xFF3D74E8), Color(0xFF6390F0))
internal val BudgetWarn = listOf(Color(0xFFD08F1E), Color(0xFFE9B84A))
internal val BudgetOver = listOf(Color(0xFFD3543F), Color(0xFFEB7C67))

/** 攒钱固定绿：钱在攒起来，和被花掉是两件事。攒钱页（SavingScreen）共用同一组色 */
internal val SavingGreen = listOf(Color(0xFF2B8F62), Color(0xFF4BB684))
