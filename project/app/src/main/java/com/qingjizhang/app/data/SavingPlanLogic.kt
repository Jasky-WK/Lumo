package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 攒钱计划的口径（v2.64.0）。
 *
 * ## 一句话
 * 把「已经进账的钱」按来源规则归拢起来累计，看离目标还有多远。**不动余额、不造流水。**
 *
 * ## 来源规则（之间是「或」）
 * 1. 收入账单：`includeIncome` + 分类集合（绑一级分类含其下二级）。
 *    分类集合为空 = 所有收入分类都算 —— 「把工资和奖金都算进来」这种用法很常见，
 *    要是强制选分类，用户得一个个点完才能建计划。
 * 2. 互转转入：`includeTransfer` + 转入账户集合。
 *    这里**空集合 = 命中不到任何账单**：互转是自己账户之间搬钱，不指定账户就把所有
 *    转入都算进来等于在数左手倒右手，没有意义。
 *
 * ## 两个时间
 * - `startMillis..endMillis`：统计时段（含首尾两天）；
 * - `targetDateMillis`：目标日期，只用于「还剩几天 / 已过期」提示，**不参与筛选**。
 *
 * 口径与统计一致：`inStatsAccountScope` 排除「不计入净资产」账户的流水，
 * 金额用 `effectiveCents`（收入扣掉退款 / 优惠并加手续费）。
 */
object SavingLogic {

    private const val DAY_MS = 86_400_000L

    /** "1,2,3" -> {1,2,3}；空串 / 脏数据都安全 */
    fun csvIds(csv: String): Set<Long> =
        csv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it > 0L }
            .toSet()

    /** 集合 -> "1,2,3"（升序，保证同一条计划在不同设备上写法一致） */
    fun toCsv(ids: Collection<Long>): String =
        ids.filter { it > 0L }.distinct().sorted().joinToString(",")

    /**
     * 把选中的分类展开成「自己 + 所有二级」。
     *
     * 与预算共用 `Repository.matchesBudgetFilters` 的那套语义：绑一级分类就是这个大类，
     * 不是只算直接挂在大类上那几笔（v2.63.1 修过的坑）。
     */
    fun expandCategories(selected: Set<Long>, categoryParents: Map<Long, Long>): Set<Long> {
        if (selected.isEmpty()) return emptySet()
        val out = HashSet<Long>(selected)
        categoryParents.forEach { (child, parent) -> if (parent in selected) out += child }
        return out
    }

    /** 这笔账单算不算进这个计划 */
    fun matches(
        plan: SavingPlan,
        t: Txn,
        excludedAccountIds: Set<Long> = emptySet(),
        categoryParents: Map<Long, Long> = emptyMap()
    ): Boolean {
        if (t.dateMillis < plan.startMillis) return false
        if (t.dateMillis >= plan.endMillis + DAY_MS) return false
        if (!Repository.inStatsAccountScope(t, excludedAccountIds)) return false
        return when (t.type) {
            TxnType.INCOME -> {
                if (!plan.includeIncome) return false
                val picked = csvIds(plan.categoryIdsCsv)
                // 空集合 = 所有收入分类
                picked.isEmpty() || t.categoryId in expandCategories(picked, categoryParents)
            }
            TxnType.TRANSFER -> {
                if (!plan.includeTransfer) return false
                val accounts = csvIds(plan.toAccountIdsCsv)
                // 空集合 = 不命中：自己账户之间的搬运不指定账户就是在数左手倒右手
                accounts.isNotEmpty() && t.transferToAccountId in accounts
            }
            else -> false
        }
    }

    /** 累计攒下的钱（分） */
    fun savedCents(
        plan: SavingPlan,
        txns: List<Txn>,
        excludedAccountIds: Set<Long> = emptySet(),
        categoryParents: Map<Long, Long> = emptyMap()
    ): Long = txns.filter { matches(plan, it, excludedAccountIds, categoryParents) }
        .sumOf { Repository.effectiveCents(it) }

    /** 命中的笔数（卡片上写「共 12 笔」） */
    fun hitCount(
        plan: SavingPlan,
        txns: List<Txn>,
        excludedAccountIds: Set<Long> = emptySet(),
        categoryParents: Map<Long, Long> = emptyMap()
    ): Int = txns.count { matches(plan, it, excludedAccountIds, categoryParents) }

    /** 离目标日期还有几天；不设目标日期返回 null，已过期返回负数 */
    fun daysLeft(plan: SavingPlan, today: LocalDate): Long? {
        if (plan.targetDateMillis <= 0L) return null
        val target = DateFmt.dateOf(plan.targetDateMillis)
        return ChronoUnit.DAYS.between(today, target)
    }

    /** 一条计划的进度：金额、比例、是否达标 */
    fun progress(
        plan: SavingPlan,
        txns: List<Txn>,
        excludedAccountIds: Set<Long> = emptySet(),
        categoryParents: Map<Long, Long> = emptyMap()
    ): SavingProgress {
        var saved = 0L
        var count = 0
        txns.forEach { t ->
            if (matches(plan, t, excludedAccountIds, categoryParents)) {
                saved += Repository.effectiveCents(t)
                count++
            }
        }
        return SavingProgress(plan, saved, count)
    }

    fun progressOf(
        plans: List<SavingPlan>,
        txns: List<Txn>,
        excludedAccountIds: Set<Long> = emptySet(),
        categoryParents: Map<Long, Long> = emptyMap()
    ): List<SavingProgress> = plans.map { progress(it, txns, excludedAccountIds, categoryParents) }
}

/**
 * 攒钱计划的进度快照。
 *
 * 注意 [done] 用计划自己的勾选状态，**不**由金额自动推导：
 * 攒到 99% 但用户已经用这笔钱买了东西，那就该能手动勾完成；
 * 反过来达标后也不自动打勾 —— 「钱够了」和「这件事结束了」是两件事。
 */
data class SavingProgress(
    val plan: SavingPlan,
    val savedCents: Long,
    val hitCount: Int = 0
) {
    val targetCents: Long get() = plan.targetCents

    /** 进度比例（超额封顶 100%，条不画出界） */
    val ratio: Float
        get() = if (targetCents <= 0L) 0f
        else (savedCents.toFloat() / targetCents).coerceIn(0f, 1f)

    val reached: Boolean get() = targetCents > 0L && savedCents >= targetCents

    val remainingCents: Long get() = (targetCents - savedCents).coerceAtLeast(0L)

    val overCents: Long get() = (savedCents - targetCents).coerceAtLeast(0L)

    val percent: Int get() = (ratio * 100).toInt()

    /** 已完成的计划进度条一律灰掉，避免「绿条 + 已完成」两种信号打架 */
    val active: Boolean get() = !plan.done
}
