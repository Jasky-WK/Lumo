package com.qingjizhang.app.vm

/**
 * v2.67.0 · **首页模块带的顺序与显隐**。
 *
 * 首页那条横向卡片带（预算中心 / 攒钱计划 / 周期记账 / 应收应付 / 借贷 / 报销管理）
 * 允许用户自己排序、自己决定显示哪几个 —— 所以顺序不能写死在 UI 里，必须持久化。
 *
 * 存 **id 字符串**而不是下标：以后往中间插一个模块，老数据不会整体错位。
 * 读的时候做一次「补全」：已存的在前、新模块按默认顺序追加在后面 ——
 * 这样升级上来的用户不会突然丢掉全部顺序，也一定会看到新模块。
 */

/** 默认顺序。改这里等于改新用户的首页长相，老用户只会在末尾拿到新增的 */
internal val HOME_MODULE_DEFAULT: List<String> =
    listOf("budget", "saving", "recurring", "arap", "lend", "reimburse")

private const val KEY_HOME_MODULE_ORDER = "home_module_order"
private const val KEY_HOME_MODULE_HIDDEN = "home_module_hidden"

/**
 * 把「存下来的 id 串」整理成一条完整顺序。
 *
 * 三条规则，都有理由：
 * 1. 不认识的 id 丢掉 —— 模块被删掉之后，老数据不该在这里留个洞；
 * 2. 重复的只留第一次 —— 数据被外部改坏时不要画出两张一样的卡；
 * 3. 没出现在这串里的模块**追加到末尾** —— 版本升级新增模块时，老用户不会
 *    突然发现首页被插进一张新卡、把自己熟悉的东西顶走。
 *
 * 抽成纯函数是为了能直接测（[com.qingjizhang.app.HomeModuleOrderTest]）。
 */
internal fun normalizeModuleOrder(saved: List<String>): List<String> {
    val known = saved.map { it.trim() }
        .filter { it.isNotEmpty() && it in HOME_MODULE_DEFAULT }
        .distinct()
    return known + HOME_MODULE_DEFAULT.filterNot { it in known }
}

/** 冷启动把顺序从 prefs 灌回来。没存过 = 默认顺序 */
internal fun AppViewModel.readHomeModuleOrder(): List<String> {
    val raw = prefs.getString(KEY_HOME_MODULE_ORDER, null).orEmpty()
    val saved = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (saved.isEmpty()) return HOME_MODULE_DEFAULT
    return normalizeModuleOrder(saved)
}

internal fun AppViewModel.readHomeModuleHidden(): Set<String> {
    val raw = prefs.getString(KEY_HOME_MODULE_HIDDEN, null).orEmpty()
    return raw.split(',').map { it.trim() }
        .filter { it.isNotEmpty() && it in HOME_MODULE_DEFAULT }
        .toSet()
}

/**
 * 拖动排序：把 [from] 挪到 [to]。
 *
 * 只认「移动一个位置」的结果 —— 拖拽结束算出来的目标是最终下标，
 * UI 不需要自己在拖动过程中连续交换（那样每帧都写盘，还得处理越界）。
 */
fun AppViewModel.moveHomeModule(from: Int, to: Int) {
    val cur = _homeModuleOrder.value
    if (from !in cur.indices) return
    val target = to.coerceIn(0, cur.lastIndex)
    if (target == from) return
    _homeModuleOrder.value = cur.toMutableList().apply { add(target, removeAt(from)) }
    prefs.edit().putString(KEY_HOME_MODULE_ORDER, _homeModuleOrder.value.joinToString(",")).commit()
}

fun AppViewModel.setHomeModuleVisible(id: String, visible: Boolean) {
    val cur = _homeModuleHidden.value
    val next = if (visible) cur - id else cur + id
    if (next == cur) return
    _homeModuleHidden.value = next
    prefs.edit().putString(KEY_HOME_MODULE_HIDDEN, next.joinToString(",")).commit()
}

/** 全部恢复默认：顺序与显隐一起清掉 */
fun AppViewModel.resetHomeModules() {
    _homeModuleOrder.value = HOME_MODULE_DEFAULT
    _homeModuleHidden.value = emptySet()
    prefs.edit()
        .remove(KEY_HOME_MODULE_ORDER)
        .remove(KEY_HOME_MODULE_HIDDEN)
        .commit()
}
