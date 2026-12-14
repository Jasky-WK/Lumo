package com.qingjizhang.app.vm

import android.net.Uri
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.autoIconKeyFor
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.ThemeMode
import com.qingjizhang.app.util.DateFmt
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
 * 搜索的组合筛选条件（v2.10.0 起，v2.40.0 · §8.1 扩成多维度）。
 *
 * 设计原则：每一项都有「不限制」的零值，[active] 统一判断是否启用；
 * 关键词与筛选是**取交集**——有关键词就先按关键词收窄，再叠筛选；
 * 没有关键词但有筛选时，直接在当前账本全部账单上筛（可以当「账单浏览器」用）。
 *
 * v2.40.0 的变化（对着厘米的 9 个筛选字段补齐）：
 * - 账户 / 分类 / 类型从**单选变多选**（"这个月餐饮和交通一起看"以前要查两次）；
 * - 新增**标签**筛选（`txn_tags` 一直在库里，只是没接到搜索上）；
 * - 时间新增**自定义区间**（以前只有 5 个预设，查「上上个季度」只能导 CSV）；
 * - 新增**排除关键词**（「餐饮 排除 咖啡」这类需求，以前只能人工筛）。
 */
data class SearchFilter(
    /** 0 不限 / 1 本月 / 2 上月 / 3 近三月 / 4 今年 / 5 自定义区间 */
    val timeKind: Int = 0,
    /** 自定义区间（timeKind == 5 时生效，含首尾两天） */
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
    /** 多选账户：空 = 不限。互转时转出 / 转入任一端命中即算 */
    val accountIds: Set<Long> = emptySet(),
    /** 多选分类：空 = 不限。选一级分类会连它的二级分类一起命中 */
    val categoryIds: Set<Long> = emptySet(),
    /** 多选类型（[TxnType] 的 name）：空 = 不限 */
    val types: Set<String> = emptySet(),
    /** 多选标签 id：空 = 不限。命中任一标签即算 */
    val tagIds: Set<Long> = emptySet(),
    /** 金额下限（分），0 = 不限；按「实际金额」比较（扣退款/优惠、加手续费后） */
    val minCents: Long = 0L,
    /** 金额上限（分），0 = 不限 */
    val maxCents: Long = 0L,
    /** 排除关键词：空格分隔，备注 / 对方 / 商家命中任一就剔除该笔 */
    val excludeWords: String = ""
) {
    val active: Boolean
        get() = timeKind != 0 || accountIds.isNotEmpty() || categoryIds.isNotEmpty() ||
            types.isNotEmpty() || tagIds.isNotEmpty() || minCents > 0 || maxCents > 0 ||
            excludeWords.isNotBlank()

    /** 筛选按钮上的角标数字：几项在生效（金额上下限合算一项） */
    val badgeCount: Int
        get() = listOf(
            timeKind != 0,
            accountIds.isNotEmpty(),
            categoryIds.isNotEmpty(),
            types.isNotEmpty(),
            tagIds.isNotEmpty(),
            minCents > 0 || maxCents > 0,
            excludeWords.isNotBlank()
        ).count { it }

    /** 排除词拆好（空白分隔，去重） */
    val excludeList: List<String>
        get() = excludeWords.split(' ', '　', ',', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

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
 * 把 [SearchFilter] 解析成实际窗口（v2.40.0 支持自定义区间）。
 * 自定义区间首尾顺序反了就地对调，终点 +1 天变成左闭右开 —— 与预设档位同一口径。
 */
internal fun searchWindowOf(filter: SearchFilter, today: LocalDate): Pair<Long, Long>? {
    if (filter.timeKind != 5) return searchTimeWindow(filter.timeKind, today)
    val s = filter.customStart ?: return null
    val e = filter.customEnd ?: return null
    val from = minOf(s, e)
    val to = maxOf(s, e)
    return DateFmt.toMillis(from) to DateFmt.toMillis(to.plusDays(1))
}

/**
 * 在给定账单集合上应用筛选（纯函数，可单测）。
 *
 * - 时间：左闭右开，与统计口径一致（月初 00:00 算进本月，下月 1 日 00:00 不算）
 * - 账户：转出或转入任一端命中即算（互转从当前账户看也应该被筛出来）
 * - 分类：选一级分类时连它的二级分类一起命中
 * - 类型 / 标签：多选命中任一即算
 * - 金额：按 [Repository.effectiveCents] 比较，和账单列表显示的数字一致
 * - 排除词：备注 / 对方 / 商家任一包含就剔除
 *
 * @param tagLinks 账单 id → 标签 id 列表（标签筛选用；不传就跳过滤标签这一层）
 */
internal fun filterBySearch(
    txns: List<Txn>,
    filter: SearchFilter,
    cats: List<Category>,
    today: LocalDate = LocalDate.now(),
    tagLinks: Map<Long, List<Long>> = emptyMap()
): List<Txn> {
    if (!filter.active) return txns
    val window = searchWindowOf(filter, today)
    // 选中的分类 + 它们的子分类，取并集
    val catIds: Set<Long>? = if (filter.categoryIds.isNotEmpty()) {
        buildSet {
            filter.categoryIds.forEach { id ->
                add(id)
                cats.forEach { if (it.parentId == id) add(it.id) }
            }
        }
    } else null
    val typeNames = filter.types.ifEmpty { null }
    val tagIds = filter.tagIds.ifEmpty { null }
    val excludes = filter.excludeList

    return txns.filter { t ->
        if (window != null && (t.dateMillis < window.first || t.dateMillis >= window.second)) return@filter false
        if (filter.accountIds.isNotEmpty() &&
            t.accountId !in filter.accountIds && t.transferToAccountId !in filter.accountIds
        ) return@filter false
        if (catIds != null && t.categoryId !in catIds) return@filter false
        if (typeNames != null && t.type.name !in typeNames) return@filter false
        if (tagIds != null) {
            val mine = tagLinks[t.id].orEmpty()
            if (mine.none { it in tagIds }) return@filter false
        }
        val amount = Repository.effectiveCents(t)
        if (filter.minCents > 0 && amount < filter.minCents) return@filter false
        if (filter.maxCents > 0 && amount > filter.maxCents) return@filter false
        if (excludes.isNotEmpty()) {
            val hay = t.note + " " + t.counterparty + " " + t.merchant
            if (excludes.any { hay.contains(it, ignoreCase = true) }) return@filter false
        }
        true
    }
}

fun AppViewModel.setSearchFilter(filter: SearchFilter) {
    _searchFilter.value = filter
}

fun AppViewModel.clearSearchFilter() {
    _searchFilter.value = SearchFilter.EMPTY
}

// ---------------- 保存筛选为「智能账单」（v2.40.0 · §8.1） ----------------

/**
 * 一条保存下来的筛选组合。
 *
 * 不建表：这类东西数量少（十几条封顶）、结构简单、只跟本机有关，
 * 建表就要走迁移和备份校验两套联动，收益不抵成本。存 prefs 的 JSON 数组就够了。
 */
data class SavedSearch(
    val id: String,
    val name: String,
    val filter: SearchFilter
)

/** 筛选条件 → JSON（org.json 只在 Android 侧用，单测不碰序列化） */
internal fun SearchFilter.toJson(): String {
    val o = org.json.JSONObject()
    o.put("timeKind", timeKind)
    o.put("customStart", customStart?.toEpochDay() ?: -1L)
    o.put("customEnd", customEnd?.toEpochDay() ?: -1L)
    o.put("accountIds", org.json.JSONArray(accountIds.toList()))
    o.put("categoryIds", org.json.JSONArray(categoryIds.toList()))
    o.put("types", org.json.JSONArray(types.toList()))
    o.put("tagIds", org.json.JSONArray(tagIds.toList()))
    o.put("minCents", minCents)
    o.put("maxCents", maxCents)
    o.put("excludeWords", excludeWords)
    return o.toString()
}

internal fun parseSearchFilter(raw: String): SearchFilter? = runCatching {
    val o = org.json.JSONObject(raw)
    fun longs(key: String): Set<Long> {
        val a = o.optJSONArray(key) ?: return emptySet()
        return (0 until a.length()).map { a.optLong(it) }.filter { it > 0L }.toSet()
    }
    fun strings(key: String): Set<String> {
        val a = o.optJSONArray(key) ?: return emptySet()
        return (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet()
    }
    fun day(key: String): LocalDate? = o.optLong(key, -1L).takeIf { it >= 0 }?.let { LocalDate.ofEpochDay(it) }
    SearchFilter(
        timeKind = o.optInt("timeKind", 0),
        customStart = day("customStart"),
        customEnd = day("customEnd"),
        accountIds = longs("accountIds"),
        categoryIds = longs("categoryIds"),
        types = strings("types"),
        tagIds = longs("tagIds"),
        minCents = o.optLong("minCents", 0L),
        maxCents = o.optLong("maxCents", 0L),
        excludeWords = o.optString("excludeWords", "")
    )
}.getOrNull()

// ---------------- 智能账单读写 ----------------

internal fun AppViewModel.loadSavedSearches(): List<SavedSearch> {
    val raw = prefs.getString("saved_searches", null) ?: return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val filter = o.optString("filter").let { if (it.isEmpty()) return@mapNotNull null else parseSearchFilter(it) }
                ?: return@mapNotNull null
            SavedSearch(o.optString("id"), o.optString("name"), filter)
        }
    }.getOrDefault(emptyList())
}

internal fun AppViewModel.persistSavedSearches(list: List<SavedSearch>) {
    val arr = org.json.JSONArray()
    list.forEach { s ->
        arr.put(
            org.json.JSONObject()
                .put("id", s.id)
                .put("name", s.name)
                .put("filter", s.filter.toJson())
        )
    }
    prefs.edit().putString("saved_searches", arr.toString()).apply()
    _savedSearches.value = list
}

/** 把当前筛选存成一条智能账单；名字为空就用「筛选 N」兜底 */
fun AppViewModel.saveCurrentSearch(name: String) {
    val f = _searchFilter.value
    if (!f.active) {
        toast("先设置几项筛选条件再保存")
        return
    }
    val list = _savedSearches.value
    val label = name.trim().ifBlank { "筛选 ${list.size + 1}" }
    val item = SavedSearch(
        id = "s" + System.currentTimeMillis(),
        name = label.take(20),
        filter = f
    )
    persistSavedSearches(list + item)
    toast("已保存「$label」")
}

fun AppViewModel.deleteSavedSearch(id: String) {
    persistSavedSearches(_savedSearches.value.filterNot { it.id == id })
}

/** 应用一条智能账单：条件装回去，关键词清空（智能账单本身就是一个组合条件） */
fun AppViewModel.applySavedSearch(s: SavedSearch) {
    _searchQuery.value = ""
    _searchFilter.value = s.filter
}

internal data class SearchPage(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.EMPTY,
    val ledgerId: Long = 0L,
    val hits: List<SearchHit> = emptyList(),
    val hasMore: Boolean = false
)

internal class SearchMatcher(val query: String, categories: List<Category>, accounts: List<Account>) {
    private fun matches(text: String) = text.contains(query, ignoreCase = true)

    private val directCategories = categories.filter { matches(it.name) }.mapTo(hashSetOf()) { it.id }
    private val children = categories.filter { it.parentId in directCategories }.mapTo(hashSetOf()) { it.id }
    val categoryIds = (directCategories + children).toList()
    val accountIds = accounts.filter { matches(it.name) }.map { it.id }
    val escaped = buildString {
        query.forEach { char ->
            if (char == '%' || char == '_' || char == '\\') append('\\')
            append(char)
        }
    }
    val amount = query.replace("¥", "").replace("￥", "").replace(",", "").replace(" ", "")
        .takeIf { it.isNotEmpty() && it.any(Char::isDigit) && it.all { char -> char in '0'..'9' || char == '.' } && it.count { char -> char == '.' } <= 1 }
    val types = buildList {
        if (matches("支出")) add(TxnType.EXPENSE.name)
        if (matches("收入")) add(TxnType.INCOME.name)
        if (matches("互转") || matches("转账")) add(TxnType.TRANSFER.name)
        if (matches("借贷")) add(TxnType.LEND_BORROW.name)
    }
    val direction = when {
        query == "借出" -> Direction.LEND.name
        query == "借入" -> Direction.BORROW.name
        else -> ""
    }

    fun hit(txn: Txn): SearchHit {
        val reasons = buildList {
            if (amount != null) {
                val fraction = (txn.amountCents % 100).toString().padStart(2, '0')
                if ("${txn.amountCents / 100}.$fraction".contains(amount)) add("金额")
            }
            if (matches(txn.note)) add("备注")
            if (matches(txn.counterparty)) add("对方")
            if (matches(txn.merchant)) add("商家")
            if (txn.categoryId in directCategories) add("分类")
            if (txn.categoryId in children) add("大类")
            if (txn.accountId in accountIds) add("账户")
            if (txn.transferToAccountId in accountIds) add("转入账户")
            if (txn.type.name in types || (txn.type == TxnType.LEND_BORROW && txn.direction.name == direction)) add("类型")
        }
        return SearchHit(txn, reasons.ifEmpty { listOf("关键词") })
    }
}

internal fun searchPage(
    candidates: List<Txn>, matcher: SearchMatcher?, filter: SearchFilter, categories: List<Category>,
    today: LocalDate, links: Map<Long, List<Long>>, ledgerId: Long
): SearchPage {
    val rows = filterBySearch(candidates, filter, categories, today, links)
    val hits = rows.take(SEARCH_LIMIT).map { matcher?.hit(it) ?: SearchHit(it, listOf("筛选")) }
    return SearchPage(matcher?.query.orEmpty(), filter, ledgerId, hits, rows.size > SEARCH_LIMIT)
}

internal fun searchNet(hits: List<SearchHit>): Long = hits.sumOf { hit ->
    val txn = hit.txn
    when (txn.type) {
        TxnType.EXPENSE -> -Repository.effectiveCents(txn)
        TxnType.INCOME -> Repository.effectiveCents(txn)
        else -> 0L
    }
}
