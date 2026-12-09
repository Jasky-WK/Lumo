package com.qingjizhang.app

import com.qingjizhang.app.vm.AppToast
import com.qingjizhang.app.vm.ToastAction
import com.qingjizhang.app.vm.ToastTone
import com.qingjizhang.app.vm.toastOf
import com.qingjizhang.app.vm.toastToneOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.98.0 · 统一通知模型。
 *
 * 重点验三件事：
 * 1. 语气推断别把「成功」判成「错误」（两百多处调用点靠它自动上色，判错就是全站红叉）
 * 2. 动作只有两种，且默认无动作 —— 带动作的通知才允许出现「撤销」按钮
 * 3. id 必须每次都不同 —— UI 拿它当 key，重复了连着来两条不会重建，计时也不会重来
 */
class AppToastTest {

    // ---------------- 语气推断 ----------------

    @Test
    fun `失败类文案判成错误`() {
        assertEquals(ToastTone.Error, toastToneOf("删除失败"))
        assertEquals(ToastTone.Error, toastToneOf("备份文件读取失败：磁盘已满"))
        assertEquals(ToastTone.Error, toastToneOf("保存失败"))
    }

    @Test
    fun `格式不对属于拦路不是崩溃`() {
        // 「不对」是输入被拒（用户还能改），不是操作失败 —— 给橙色提醒，不给红叉
        assertEquals(ToastTone.Warn, toastToneOf("颜色格式不对，用 6 位十六进制，比如 FF5722"))
    }

    @Test
    fun `劝阻类文案判成提醒`() {
        assertEquals(ToastTone.Warn, toastToneOf("请先填写金额"))
        assertEquals(ToastTone.Warn, toastToneOf("没有通知权限，发不出提醒"))
        assertEquals(ToastTone.Warn, toastToneOf("这台设备的文件管理器不支持直接打开目录"))
        assertEquals(ToastTone.Warn, toastToneOf("无法读取自动备份：a.json"))
    }

    @Test
    fun `结果类文案判成成功`() {
        assertEquals(ToastTone.Success, toastToneOf("已记一笔 · 支出 ¥99.00"))
        assertEquals(ToastTone.Success, toastToneOf("已保存修改"))
        assertEquals(ToastTone.Success, toastToneOf("已删除 1 笔"))
        assertEquals(ToastTone.Success, toastToneOf("已把「工资卡」并入「储蓄卡」"))
        assertEquals(ToastTone.Success, toastToneOf("完整备份已导出：Lumo-backup.json"))
    }

    @Test
    fun `已删除不能因为含删除判成别的`() {
        // 「删除失败」是错误，「已删除」是成功 —— 只看有没有「失败」
        assertEquals(ToastTone.Success, toastToneOf("账户已删除，账单已保留"))
        assertEquals(ToastTone.Error, toastToneOf("删除失败"))
    }

    @Test
    fun `指路类文案判成提示`() {
        assertEquals(ToastTone.Info, toastToneOf("Bug 反馈请到酷安找「悲伤的乔治」；数据都在本机，反馈前建议先备份"))
    }

    // ---------------- 动作 ----------------

    @Test
    fun `默认没有动作`() {
        val t = toastOf("已记一笔 · 支出 ¥99.00")
        assertNull(t.action)
        assertFalse(t.hasAction)
        assertEquals(ToastTone.Success, t.tone)
    }

    @Test
    fun `撤销删除带着 ids`() {
        val t = toastOf("已删除 1 笔", action = ToastAction.UndoDelete(listOf(7L, 8L)))
        assertTrue(t.hasAction)
        assertEquals("撤销", t.actionLabel)
        val a = t.action as ToastAction.UndoDelete
        assertEquals(listOf(7L, 8L), a.ids)
    }

    @Test
    fun `撤销随手记带着 txnId`() {
        val t = toastOf("已记 午饭 ¥11.00 · 发改委餐卡", action = ToastAction.UndoQuickAdd(42L))
        val a = t.action as ToastAction.UndoQuickAdd
        assertEquals(42L, a.txnId)
    }

    @Test
    fun `动作文字可以改`() {
        val t = toastOf("已删除", action = ToastAction.UndoDelete(listOf(1L)), actionLabel = "还原")
        assertEquals("还原", t.actionLabel)
    }

    // ---------------- id ----------------

    @Test
    fun `每条通知的 id 都不同`() {
        val a = toastOf("第一条")
        val b = toastOf("第二条")
        assertNotEquals(a.id, b.id)
        // 同一句话连发两次也要不同 —— 否则 UI 的 key 撞车，胶囊不会重建
        assertNotEquals(toastOf("同一条").id, toastOf("同一条").id)
    }

    @Test
    fun `文案原样保留`() {
        assertEquals("已批量删除 3 笔", toastOf("已批量删除 3 笔").text)
    }

    @Test
    fun `显式指定的语气不被文案覆盖`() {
        val t: AppToast = toastOf("没有权限", tone = ToastTone.Info)
        assertEquals(ToastTone.Info, t.tone)
    }
}
