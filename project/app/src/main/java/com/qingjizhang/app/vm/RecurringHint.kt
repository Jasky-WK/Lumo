package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Freq
import com.qingjizhang.app.data.RecurringRule
import com.qingjizhang.app.data.TxnType

/**
 * v2.95.0 · **重复订阅提示**（存根 05·P1）。
 *
 * 场景：用户在同一个分类下开了好几条月度周期 —— 视频会员换平台、云盘叠着买、
 * 两个健身 App 忘了退。他们不缺「一共花多少」，缺的是「这里有重复」。
 *
 * 判断规则（宁可漏，不可误报）：
 * - 只看**启用中**、**支出**、**每月一次**的规则（`interval == 1`）；
 * - 同一分类下 ≥ 2 条才算重复 —— 一周两次的买菜不是重复，是两个额度；
 * - 可省金额 = 组内除最贵那条以外的合计（默认「留最贵的那个」是最保守的假设：
 *   贵的通常功能最全，砍掉它不一定省得下来）。
 *
 * 只提示、不改数据：真正的取消订阅得用户自己去平台退，我们连登录都没有。
 */
object RecurringHint {

    data class Hint(
        val categoryId: Long,
        /** 该分类下这几条规则的名字，用「 / 」连起来 */
        val names: List<String>,
        val count: Int,
        /** 保留最贵那条之后，每月能省下的钱（分） */
        val saveCents: Long
    )

    fun analyze(rules: List<RecurringRule>): Hint? {
        val monthly = rules.filter {
            it.enabled &&
                it.type == TxnType.EXPENSE &&
                it.freq == Freq.MONTHLY &&
                it.interval == 1 &&
                it.categoryId != 0L
        }
        return monthly
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sortedByDescending { it.amountCents } }
            .filter { it.value.size >= 2 }
            .map { (catId, list) ->
                Hint(
                    categoryId = catId,
                    names = list.map { it.name.ifBlank { "未命名规则" } },
                    count = list.size,
                    // 保留第一条（最贵的），其余相加
                    saveCents = list.drop(1).sumOf { it.amountCents }
                )
            }
            .filter { it.saveCents > 0L }
            .maxByOrNull { it.saveCents }
    }
}
