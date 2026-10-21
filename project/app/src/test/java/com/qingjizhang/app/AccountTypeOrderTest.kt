package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v2.9.1v1：账户类型排序的回归测试。
 *
 * 账户页与账户排序页的分组顺序都读 `account_types.sortOrder`，所以排序必须：
 * 1. 严格按传入顺序重写 sortOrder（0..n-1，不留空洞、不重复）；
 * 2. 读回来（DAO 按 sortOrder ASC 排）与传入顺序一致；
 * 3. 只动这一次传进来的类型，不影响别的账本。
 */
@RunWith(RobolectricTestRunner::class)
class AccountTypeOrderTest {

    private suspend fun freshDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun reorder_按传入顺序重写sortOrder() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
            val repo = Repository(db)
            repo.addAccountType(ledgerId, "网络账户")
            repo.addAccountType(ledgerId, "银行卡")
            repo.addAccountType(ledgerId, "现金与储值")

            val before = db.accountTypeDao().byLedger(ledgerId)
            assertEquals(listOf("网络账户", "银行卡", "现金与储值"), before.map { it.name })

            // 把「现金与储值」移到最前（等价于连点两次上移）
            val next = listOf(before[2], before[0], before[1])
            repo.reorderAccountTypes(next)

            val after = db.accountTypeDao().byLedger(ledgerId)
            assertEquals(listOf("现金与储值", "网络账户", "银行卡"), after.map { it.name })
            // sortOrder 必须是 0..n-1，不能有空洞或重复
            assertEquals(listOf(0, 1, 2), after.map { it.sortOrder })
        } finally {
            db.close()
        }
    }

    @Test
    fun reorder_不影响其他账本() = runBlocking {
        val db = freshDb()
        try {
            val ledgerA = db.ledgerDao().insert(Ledger(name = "账本A"))
            val ledgerB = db.ledgerDao().insert(Ledger(name = "账本B"))
            val repo = Repository(db)
            repo.addAccountType(ledgerA, "A1")
            repo.addAccountType(ledgerA, "A2")
            repo.addAccountType(ledgerB, "B1")
            repo.addAccountType(ledgerB, "B2")

            val a = db.accountTypeDao().byLedger(ledgerA)
            repo.reorderAccountTypes(listOf(a[1], a[0]))

            assertEquals(listOf("A2", "A1"), db.accountTypeDao().byLedger(ledgerA).map { it.name })
            assertEquals(listOf("B1", "B2"), db.accountTypeDao().byLedger(ledgerB).map { it.name })
        } finally {
            db.close()
        }
    }
}
