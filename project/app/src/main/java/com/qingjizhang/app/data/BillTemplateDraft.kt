package com.qingjizhang.app.data

/**
 * 套用模板的结果（v2.42.0 · §8.6）。
 *
 * 单独抽成纯数据对象，是为了让「模板填进面板」这件事可以单测 ——
 * 真机上点一下模板只看得到字段变了，看不出「分类已经被删了就悄悄换成未分类」这类行为。
 *
 * 与 [Txn] 的区别：这里**没有日期、没有 id、没有口径**。模板不管「哪一天」，
 * 套用永远是「记在今天」，用户要改日期就在面板里改 —— 模板不替用户做这类决定。
 */
data class TemplateDraft(
    val type: TxnType,
    val amountCents: Long,
    val categoryId: Long,
    val accountId: Long,
    val note: String,
    val merchant: String,
    val tagIds: List<Long>,
    // v2.50.0：口径与优惠也进模板。这五个字段不影响「属于哪一类账」，只影响「这笔账怎么算」，
    // 但它们恰恰是每次都要重拨的那几个开关（房租不计入预算、报销要记退款……），
    // 所以必须一起记住，否则模板只算记住了一半。
    val excludeFromStats: Boolean,
    val excludeFromBudget: Boolean,
    val refundCents: Long,
    val feeCents: Long,
    val discountCents: Long
)

/** `tagIdsCsv` → id 列表。空串 / 脏数据一律当「没有标签」，绝不抛异常 */
internal fun parseTemplateTagIds(csv: String): List<Long> =
    csv.split(',')
        .mapNotNull { it.trim().toLongOrNull() }
        .filter { it > 0L }
        .distinct()

internal fun joinTemplateTagIds(ids: List<Long>): String =
    ids.filter { it > 0L }.distinct().joinToString(",")

/**
 * 模板 → 面板预填值。
 *
 * 三条清洗规则，都是为了「模板放久了还能用」：
 * 1. **分类 / 账户被删了就清空**（置 0 = 让用户在这笔里重选）。带一个不存在的 id 进面板，
 *    面板会显示空白分类但保存时写进一个悬空 id，统计里就多出一个「未分类」黑洞。
 * 2. **标签被删了就丢掉**，其余保留；全部删光就是没有标签。
 * 3. **金额 ≤ 0 视为不预填**，不是「填 0 元」—— 0 元金额会让保存按钮变灰，
 *    用户还以为模板坏了。
 *
 * [validCategoryIds] / [validAccountIds] / [validTagIds] 传当前账本里现存的 id 集合。
 */
fun BillTemplate.draftOf(
    validCategoryIds: Set<Long>,
    validAccountIds: Set<Long>,
    validTagIds: Set<Long>
): TemplateDraft = TemplateDraft(
    // 互转 / 借贷没有模板（见 BillTemplate 类注释），历史脏数据兜底成支出
    type = if (type == TxnType.INCOME) TxnType.INCOME else TxnType.EXPENSE,
    amountCents = amountCents.coerceAtLeast(0L),
    categoryId = if (categoryId in validCategoryIds) categoryId else 0L,
    accountId = if (accountId in validAccountIds) accountId else 0L,
    note = note,
    merchant = merchant,
    tagIds = parseTemplateTagIds(tagIdsCsv).filter { it in validTagIds },
    excludeFromStats = excludeFromStats,
    excludeFromBudget = excludeFromBudget,
    // 负数一律归零：模板是「上一次怎么记」，但金额的符号由 type 表达，
    // 带负号进面板会让「实计金额」算出比原价还高，看着像记账坏了
    refundCents = refundCents.coerceAtLeast(0L),
    feeCents = feeCents.coerceAtLeast(0L),
    discountCents = discountCents.coerceAtLeast(0L)
)

/**
 * 模板 → **一键记账**的预填值（v2.97.0 · 随手记）。
 *
 * 与 [draftOf] 的区别只有一条：**能不能不打开面板就直接落库**。
 * 面板里「分类没选 / 金额为 0」是合法中间态（用户接着填就是了），
 * 一键记账没有下一步，缺任何一项都会写出一笔脏账：
 * - 金额 ≤ 0 → 0 元账单，统计里多一条没有意义的记录；
 * - 分类为空 → 「未分类」黑洞；
 * - 账户为空 → 余额不动，用户以为记上了。
 *
 * 所以这三项缺一不可，返回 null 让调用方**退回面板**（套用模板让用户补齐），
 * 而不是猜一个值写进去。
 */
fun BillTemplate.quickEntryOrNull(
    validCategoryIds: Set<Long>,
    validAccountIds: Set<Long>,
    validTagIds: Set<Long>
): TemplateDraft? {
    val draft = draftOf(validCategoryIds, validAccountIds, validTagIds)
    if (draft.amountCents <= 0L) return null
    if (draft.categoryId <= 0L) return null
    if (draft.accountId <= 0L) return null
    return draft
}

/**
 * 横条上显示哪几条。
 *
 * 面板顶部空间有限，最多给 [limit] 个（默认 8）。因为 SQL 已经按
 * 「置顶 → 用得多的 → 新建的」排好序，这里只是截断，不再二次排序。
 * 置顶的那几条无论多少都保留 —— 用户主动钉上去的，被截掉就没意义了。
 */
fun visibleTemplates(all: List<BillTemplate>, limit: Int = 8): List<BillTemplate> {
    if (all.size <= limit) return all
    val pinned = all.filter { it.pinned }
    if (pinned.size >= limit) return pinned.take(limit)
    val picked = all.filter { !it.pinned }.take(limit - pinned.size).mapTo(mutableSetOf()) { it.id }
    return all.filter { it.pinned || it.id in picked }
}
