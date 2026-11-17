package com.qingjizhang.app.util

import com.qingjizhang.app.data.Category

/**
 * 把扁平分类列表排成「一级后面紧跟它的二级」（v2.57.0）。
 *
 * ## 为什么需要
 *
 * `CategoryDao.observeByLedger` 的排序是 `type ASC, sortOrder ASC, id ASC` ——
 * **只按序号排、不按父子归组**。而 `sortOrder` 是一条自增流水号（新建分类就取全局最大值 +1），
 * 所以真实数据里父子是**交错**的：
 *
 * ```
 * 序 0  餐饮美食      （一级）
 * 序 5  房租物业      （二级，Food 的）
 * 序 7  交通出行      （一级）
 * 序 9  午餐          （二级，Food 的）
 * 序 11 打车          （二级，Transit 的）
 * ```
 *
 * 直接按这个顺序平铺加「└」前缀，界面上就成了
 * 「├ 房租物业 / 交通出行 / └ 午餐 / └ 打车」—— **午餐看着像挂在交通出行下面**。
 * 用户报的「显示的二级分类和实际的二级分类不是同一个」就是这个。
 *
 * ## 做法
 *
 * 完全**信任输入顺序**：只把列表重排成「根 → 它的孩子们 → 下一个根」。
 * 不重新排序、不重算 sortOrder —— 既有的 `type ASC, sortOrder ASC` 已经表达了
 * 「同级之间的先后」，我们唯一缺的是「父子的相邻」。
 *
 * 兜底两条：
 * - `parentId` 指向一个不在列表里的分类（被删了 / 跨账本）时，把它当一级，不能让它在界面上消失；
 * - 万一有环（A 的父是 B、B 的父是 A），归组会漏掉它们，最后整段补回原顺序。
 */
fun orderedCategories(list: List<Category>): List<Category> {
    if (list.size < 2) return list
    val ids = list.mapTo(HashSet()) { it.id }
    val children = list
        .filter { it.parentId != 0L && it.parentId in ids }
        .groupBy { it.parentId }

    val out = ArrayList<Category>(list.size)
    list.filter { it.parentId == 0L || it.parentId !in ids }.forEach { root ->
        out += root
        children[root.id]?.let { kids -> out += kids }
    }
    // 环 / 异常数据兜底：漏掉的按原顺序补在末尾，宁可顺序丑也不能丢
    if (out.size < list.size) {
        val shown = out.mapTo(HashSet()) { it.id }
        list.forEach { if (it.id !in shown) out += it }
    }
    return out
}

/**
 * 分类在**扁平列表**里的显示名（v2.57.0）。
 *
 * 二级分类一律写成 `　└ 餐饮美食 / 午餐`，而不是只写 `　└ 午餐`。
 *
 * 起因是用户截图：他的账本里既有名叫「午餐」的**一级**分类，也有「餐饮美食」下的
 * 二级「午餐」。只给一个「└」的话，两个「午餐」在同一个列表里长得几乎一样 ——
 * 点错完全无法避免。带上父级路径之后，「午餐」和「└ 餐饮美食 / 午餐」一眼可分。
 *
 * 一级分类不加前缀：它是分组标题，加了反而糊。
 */
fun categoryPathLabel(categories: List<Category>, c: Category): String {
    if (c.parentId == 0L) return c.name
    val parent = categories.firstOrNull { it.id == c.parentId } ?: return c.name
    return "　└ " + parent.name + " / " + c.name
}
