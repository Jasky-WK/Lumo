package com.qingjizhang.app.vm

import android.net.Uri
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.autoIconKeyFor
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.ThemeMode
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReceiptStore
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 搜索命令（SQL 下推 + 命中原因，P2-1 拆出）
 */

fun AppViewModel.setSearchQuery(q: String) {
        _searchQuery.value = q
    }

/**
 * v2.10.0：搜索的组合筛选条件（时间 / 账户 / 分类 / 金额区间）。
 *
 * 设计原则：每一项都有「不限制」的零值，[active] 统一判断是否启用；
 * 关键词与筛选是**取交集**——有关键词就先按关键词收窄，再叠筛选；
 * 没有关键词但有筛选时，直接在当前账本全部账单上筛（可以当「账单浏览器」用）。
 */
data class SearchFilter(
    /** 0 不限 / 1 本月 / 2 上月 / 3 近三月 / 4 今年 */
    val timeKind: Int = 0,
    val accountId: Long = 0L,
    /** 一级分类 id：命中时连同它的二级分类一起算 */
    val categoryId: Long = 0L,
    /** 金额下限（分），0 = 不限；按「实际金额」比较（扣退款/优惠、加手续费后） */
    val minCents: Long = 0L,
    /** 金额上限（分），0 = 不限 */
    val maxCents: Long = 0L
) {
    val active: Boolean
        get() = timeKind != 0 || accountId != 0L || categoryId != 0L || minCents > 0 || maxCents > 0

    /** 筛选按钮上的角标数字：几项在生效 */
    val badgeCount: Int
        get() = listOf(
            timeKind != 0,
            accountId != 0L,
            categoryId != 0L,
            minCents > 0 || maxCents > 0
        ).count { it }

    companion object {
        val EMPTY = SearchFilter()
    }
}

/**
 * 时间档位 → [start, end) 毫秒区间。0 / 未知档位返回 null（表示不限）。
 *
 * 抽成纯函数是为了单测能固定「今天」，不依赖真实系统时间；
 * 跨年边界（12 月的「本月」「近三月」）也靠这里的 LocalDate 运算保证正确。
 */
internal fun searchTimeWindow(timeKind: Int, today: LocalDate): Pair<Long, Long>? {
    val monthStart = today.withDayOfMonth(1)
    val (start, end) = when (timeKind) {
        1 -> monthStart to monthStart.plusMonths(1)
        2 -> monthStart.minusMonths(1) to monthStart
        3 -> monthStart.minusMonths(2) to monthStart.plusMonths(1)
        4 -> LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year + 1, 1, 1)
        else -> return null
    }
    return DateFmt.toMillis(start) to DateFmt.toMillis(end)
}

/**
 * 在给定账单集合上应用筛选（纯函数，可单测）。
 *
 * - 时间：左闭右开，与统计口径一致（月初 00:00 算进本月，下月 1 日 00:00 不算）
 * - 账户：转出或转入任一端命中即算（互转从当前账户看也应该被筛出来）
 * - 分类：选一级分类时连它的二级分类一起命中
 * - 金额：按 [Repository.effectiveCents] 比较，和账单列表显示的数字一致
 */
internal fun filterBySearch(
    txns: List<Txn>,
    filter: SearchFilter,
    cats: List<Category>,
    today: LocalDate = LocalDate.now()
): List<Txn> {
    if (!filter.active) return txns
    val window = searchTimeWindow(filter.timeKind, today)
    val catIds: Set<Long>? = if (filter.categoryId != 0L) {
        buildSet {
            add(filter.categoryId)
            cats.forEach { if (it.parentId == filter.categoryId) add(it.id) }
        }
    } else null

    return txns.filter { t ->
        if (window != null && (t.dateMillis < window.first || t.dateMillis >= window.second)) return@filter false
        if (filter.accountId != 0L &&
            t.accountId != filter.accountId && t.transferToAccountId != filter.accountId
        ) return@filter false
        if (catIds != null && t.categoryId !in catIds) return@filter false
        val amount = Repository.effectiveCents(t)
        if (filter.minCents > 0 && amount < filter.minCents) return@filter false
        if (filter.maxCents > 0 && amount > filter.maxCents) return@filter false
        true
    }
}

fun AppViewModel.setSearchFilter(filter: SearchFilter) {
    _searchFilter.value = filter
}

fun AppViewModel.clearSearchFilter() {
    _searchFilter.value = SearchFilter.EMPTY
}

    /** 搜索命中的类型（枚举名）：查询词是指定名称的子串时命中对应类型 */
internal fun AppViewModel.searchTypes(q: String): List<String> = buildList {
        if ("支出".contains(q)) add(TxnType.EXPENSE.name)
        if ("收入".contains(q)) add(TxnType.INCOME.name)
        if ("互转".contains(q)) add(TxnType.TRANSFER.name)
        if ("借贷".contains(q) || "借出".contains(q) || "借入".contains(q)) {
            add(TxnType.LEND_BORROW.name)
        }
    }

    /** LIKE 转义：% _ \ 三个通配符按 ESCAPE '\' 转掉，用户输入按字面匹配 */
internal fun AppViewModel.escapeLike(s: String): String =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /**
     * 搜索结果补「命中原因」（金额 / 备注 / 对方 / 分类 / 大类 / 账户 / 类型）。
     * 结果集已被 SQL 收窄，这里只做纯内存判定，返回带原因的命中列表（按时间倒序）。
     */
fun AppViewModel.buildHits(txns: List<Txn>, q: String): List<SearchHit> {
        val query = q.trim()
        if (query.isEmpty()) return emptyList()
        val cats = categories.value
        val accs = accounts.value
        val numeric = query.replace("¥", "").replace(",", "").replace(" ", "")
            .toDoubleOrNull()?.let { Math.round(it * 100) }
        val typeNames = mapOf(
            TxnType.EXPENSE to "支出", TxnType.INCOME to "收入",
            TxnType.TRANSFER to "互转", TxnType.LEND_BORROW to "借贷"
        )

        return txns.mapNotNull { t ->
            val reasons = mutableListOf<String>()
            if (numeric != null && numeric > 0) {
                val amountText = Money.text(t.amountCents)
                if (amountText.contains(numeric.let { Money.text(it) }) ||
                    t.amountCents.toString() == numeric.toString()
                ) reasons += "金额"
            }
            if (t.note.isNotBlank() && t.note.contains(query)) reasons += "备注"
            if (t.counterparty.isNotBlank() && t.counterparty.contains(query)) reasons += "对方"
            // v2.37.0：搜索结果也命中商家（为 §5.3 的商家排行铺路，先让「搜店名」能用）
            if (t.merchant.isNotBlank() && t.merchant.contains(query)) reasons += "商家"

            val catName = cats.firstOrNull { it.id == t.categoryId }?.name
            val parentName = cats.firstOrNull { it.id == (cats.firstOrNull { c -> c.id == t.categoryId }?.parentId ?: 0L) }?.name
            if (catName != null && catName.contains(query)) reasons += "分类"
            if (parentName != null && parentName.contains(query)) reasons += "大类"

            val accName = accs.firstOrNull { it.id == t.accountId }?.name
            if (accName != null && accName.contains(query)) reasons += "账户"

            val typeName = typeNames[t.type] ?: ""
            if (typeName.contains(query)) reasons += "类型"
            if (t.type == TxnType.LEND_BORROW) {
                if ((if (t.direction == Direction.LEND) "借出" else "借入").contains(query)) reasons += "类型"
            }

            if (reasons.isEmpty()) null else SearchHit(t, reasons.distinct())
        }.sortedByDescending { it.txn.dateMillis }
    }
