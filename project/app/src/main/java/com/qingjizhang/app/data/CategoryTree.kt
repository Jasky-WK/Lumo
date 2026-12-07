package com.qingjizhang.app.data

/**
 * 分类树的**唯一取法**（v2.86.0）。
 *
 * 以前「分类上卷到一级」「占位子分类『无』显示成父名」「哪些账单算同一桶」
 * 这三件事在 `StatsBundle`、`CatStyle.catTitleName`、明细页的二级小计里各写了一遍，
 * 三处对不齐就会出现「排行一行、点进去另一行」。
 *
 * 规则只有四条：
 * 1. 名字：占位「无」→ 父名；id 悬空 / 为 0 → 「未分类」
 * 2. 大类桶 = 一级 id（二级与占位都上卷）
 * 3. 明细桶 = 一级直挂与它下面的「无」**合并**成同一个桶（都是「没细分」）
 * 4. 桶是不是「没细分」——用于在明细档标「未细分」，而不是凭空多一行「无」
 */
object CategoryTree {

    const val UNCATEGORIZED = "未分类"

    /** 显示名。占位「无」显示为所属一级分类的名字（与列表页 `catTitleName` 同一套规则）。 */
    fun name(catById: Map<Long, Category>, id: Long): String {
        if (id == 0L) return UNCATEGORIZED
        val c = catById[id] ?: return UNCATEGORIZED
        return if (c.name == Repository.PLACEHOLDER_CHILD) {
            catById[c.parentId]?.name ?: UNCATEGORIZED
        } else c.name
    }

    /** 大类桶：二级 / 占位都上卷到一级 id；无效 id 归 0。 */
    fun topId(catById: Map<Long, Category>, id: Long): Long {
        val c = catById[id] ?: return 0L
        return if (c.parentId != 0L) c.parentId else c.id
    }

    /**
     * 明细桶：
     * - 直接记在一级分类上的账单 → 一级 id
     * - 记在占位子分类「无」上的账单 → 它的父 id
     * - 普通二级分类 → 自己
     *
     * 前两种语义相同（「这个一级分类没细分」），必须落进同一个桶，
     * 否则明细档会出现两行同名条目，一行是「餐饮美食」一行是「无」。
     */
    fun subId(catById: Map<Long, Category>, id: Long): Long {
        val c = catById[id] ?: return 0L
        if (c.parentId == 0L) return c.id
        if (c.name == Repository.PLACEHOLDER_CHILD) return c.parentId
        return c.id
    }

    /** 这个桶是不是「一级分类下没细分的部分」。 */
    fun isUnrefined(catById: Map<Long, Category>, id: Long): Boolean {
        val c = catById[id] ?: return false
        return c.parentId == 0L || c.name == Repository.PLACEHOLDER_CHILD
    }

    /** 是否一级分类（明细页判断「要不要显示二级小计」用）。 */
    fun isTopLevel(catById: Map<Long, Category>, id: Long): Boolean =
        id != 0L && catById[id]?.parentId == 0L
}
