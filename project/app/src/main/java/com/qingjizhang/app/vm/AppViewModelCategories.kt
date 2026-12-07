package com.qingjizhang.app.vm

import android.net.Uri
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.autoIconKeyFor
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.ThemeMode
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReceiptStore
import com.qingjizhang.app.util.UserError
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
 * 分类管理命令（P2-1 拆出）
 */

    /**
     * 新建分类。
     * @param iconKey 一级分类图标；留空表示自动按现有数量分配一个预设图标，"none" 表示不显示图标。
     */
fun AppViewModel.addCategory(name: String, type: CategoryType, parentId: Long, iconKey: String = "") {
        scope.launch { addCategoryAwait(name, type, parentId, iconKey) }
    }

    /**
     * 新建分类并**返回新 id**（v2.57.0）。
     *
     * 为什么要一个 suspend 版本：记一笔面板里新加的「＋」胶囊建完要**立刻选中**它，
     * 否则用户点了新建、回到面板发现选择没变，还得再点一次。
     * 旧的 fire-and-forget 版本拿不到 id，只能靠 Flow 回来之后猜「哪个是新的」——
     * 同名分类存在时会猜错。
     *
     * 失败返回 null（错误提示已经由 [_snack] 发出，调用方只需判断非空）。
     */
    suspend fun AppViewModel.addCategoryAwait(
        name: String,
        type: CategoryType,
        parentId: Long,
        iconKey: String = ""
    ): Long? = runCatching {
        val lid = _currentLedgerId.value
        val existing = repo().categories(lid).first()
        val count = existing.count { it.type == type && it.parentId == parentId }
        val key = when {
            parentId != 0L -> ""
            iconKey.isNotEmpty() -> iconKey
            else -> autoIconKeyFor(count)
        }
        val newId = repo().addCategory(
            Category(
                ledgerId = lid,
                name = name,
                type = type,
                isPreset = false,
                // +1 预留给「无」占位（它固定 -1），新建的排在同级最后
                sortOrder = count,
                parentId = parentId,
                iconKey = key
            )
        )
        // v2.15.25：新建的一级分类自动带一个「无」二级，保证它随时能被记账选中
        if (parentId == 0L) repo().ensurePlaceholderChildren(lid)
        _snack.emit("已添加分类：$name")
        newId
    }.getOrNull()

    /** 事后更换一级分类图标 */
fun AppViewModel.setCategoryIcon(category: Category, iconKey: String) {
        scope.launch {
            runCatching {
                repo().updateCategory(category.copy(iconKey = iconKey))
                _snack.emit("已更新图标")
            }.onFailure { _snack.emit(UserError.text("更新失败", it)) }
        }
    }

fun AppViewModel.deleteCategory(category: Category) {
        scope.launch {
            runCatching {
                repo().deleteCategory(category)
                _snack.emit("已删除分类：${category.name}")
            }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
        }
    }

fun AppViewModel.renameCategory(category: Category, name: String) {
        scope.launch {
            runCatching {
                repo().updateCategory(category.copy(name = name))
                _snack.emit("已重命名")
            }.onFailure { _snack.emit(UserError.text("重命名失败", it)) }
        }
    }

    // ---------------- 分类管理增强（N27：排序 / 隐藏 / 合并） ----------------

    /**
     * 分类排序：在同级里上移 / 下移一位，只重排「同 type + 同 parentId」的兄弟，
     * 所以一级与二级各自独立排序。顺序按新位置整段写回，重启后保持。
     */
fun AppViewModel.moveCategory(category: Category, up: Boolean) {
        scope.launch {
            runCatching {
                val siblings = categories.value
                    .filter { it.type == category.type && it.parentId == category.parentId }
                    .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                val from = siblings.indexOfFirst { it.id == category.id }
                val to = if (up) from - 1 else from + 1
                if (from < 0 || to !in siblings.indices) return@runCatching
                val reordered = siblings.toMutableList().apply { add(to, removeAt(from)) }
                reordered.forEachIndexed { i, c ->
                    if (c.sortOrder != i) repo().setCategorySortOrder(c.id, i)
                }
            }.onFailure { _snack.emit(UserError.text("排序失败", it)) }
        }
    }

    // ---------------- 一级 / 二级互转（v2.86.0） ----------------

    /**
     * 二级分类 → 一级分类。
     *
     * 只改父子关系与排序，账单一条都不动。同名冲突**不自动合并**（那是另一个动作，
     * 会删分类），只提示改名 —— 「转换」和「合并」混在一起最容易删错东西。
     */
    fun AppViewModel.promoteCategory(category: Category) {
        scope.launch {
            runCatching {
                if (category.parentId == 0L) return@runCatching
                val clash = categories.value.any {
                    it.id != category.id && it.type == category.type &&
                        it.parentId == 0L && it.name == category.name
                }
                if (clash) {
                    _snack.emit("一级分类里已经有「${category.name}」，先改个名字再转")
                    return@runCatching
                }
                repo().promoteCategory(category)
                _snack.emit("「${category.name}」已转为一级分类")
            }.onFailure { _snack.emit(UserError.text("转换失败", it)) }
        }
    }

    /**
     * 一级分类 → 二级分类（挂到 [parent] 下）。
     *
     * ⚠️ 它原来的二级分类会被**并入它自己**（账单不丢，只是失去细分），
     * 因为分类只允许两层。调用方（分类页）必须先二次确认并显示个数。
     */
    fun AppViewModel.demoteCategory(category: Category, parent: Category) {
        scope.launch {
            runCatching {
                if (category.parentId != 0L || parent.parentId != 0L) return@runCatching
                val clash = categories.value.any {
                    it.id != category.id && it.type == category.type &&
                        it.parentId == parent.id && it.name == category.name
                }
                if (clash) {
                    _snack.emit("「${parent.name}」下已经有「${category.name}」，先改个名字")
                    return@runCatching
                }
                val merged = repo().demoteCategory(category, parent)
                _snack.emit(
                    "「${category.name}」已移到「${parent.name}」下" +
                        if (merged > 0) "，$merged 个二级分类已并入它自己" else ""
                )
            }.onFailure { _snack.emit(UserError.text("移动失败", it)) }
        }
    }

    /** 隐藏 / 取消隐藏分类：隐藏后不出现在记一笔等选择入口，分类管理页仍能看到全部 */
fun AppViewModel.toggleCategoryHidden(category: Category) {
        scope.launch {
            runCatching {
                val hide = !category.hidden
                repo().setCategoryHidden(category.id, hide)
                _snack.emit(if (hide) "已隐藏：${category.name}" else "已取消隐藏：${category.name}")
            }.onFailure { _snack.emit(UserError.text("操作失败", it)) }
        }
    }

    /** 供搜索页渲染用的分类 / 账户名 */
fun AppViewModel.categoryName(id: Long): String = categories.value.firstOrNull { it.id == id }?.name ?: ""
