package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountLedgerSync
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v2.9.1v2 回归：账户关系表同步不得让「账户页」变空。
 *
 * 背景：用户反馈「修改账户类型后账户页丢失所有账户，重启恢复」。
 * 根因是 [AccountLedgerSync.sync] 的「DELETE + 多条 INSERT」不在一个事务里：
 * 账户页的 Flow 若在删完、插完之间重查，就会拿到空列表；后续失效通知一旦被合并，
 * 界面会一直空白到重启。修复是整体事务化（Repository 的账户写入也用 withTransaction 包住）。
 */
@RunWith(RobolectricTestRunner::class)
class AccountLedgerSyncTest {

    private suspend fun freshDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun sync_幂等且不丢账户() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "账本A", isDefault = true))
            val repo = Repository(db)
            repeat(5) { i ->
                repo.addAccount(Account(ledgerId = ledgerId, name = "账户$i", type = "网络账户", sortOrder = i))
            }
            // 反复同步必须幂等：账户不少、关系表行数稳定
            repeat(3) { AccountLedgerSync.sync(db.openHelper.writableDatabase) }
            assertEquals(5, db.accountDao().observeForLedger(ledgerId).first().size)
            assertEquals(5, db.accountDao().observeForLedger(ledgerId).first().distinctBy { it.id }.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun 改账户类型期间账户Flow不出现空列表() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "账本A", isDefault = true))
            val repo = Repository(db)
            repeat(5) { i ->
                repo.addAccount(Account(ledgerId = ledgerId, name = "账户$i", type = "网络账户", sortOrder = i))
            }

            val emissions = mutableListOf<Int>()
            val job = launch {
                db.accountDao().observeForLedger(ledgerId).collect { emissions += it.size }
            }
            var waited = 0
            while (emissions.isEmpty() && waited < 20) {
                delay(50)
                waited++
            }

            // 模拟账户编辑页保存：把类型从「网络账户」改成「银行卡」
            val target = db.accountDao().byId(db.accountDao().byLedger(ledgerId).first().id)!!
            repo.updateAccount(target.copy(type = "银行卡", ledgerIdsCsv = target.ledgerId.toString()))

            repeat(20) { delay(50) }
            job.cancel()

            assertTrue("账户 Flow 出现空列表（说明同步不是原子的）：$emissions", emissions.none { it == 0 })
            val after = db.accountDao().observeForLedger(ledgerId).first()
            assertEquals(5, after.size)
            assertEquals("银行卡", after.first { it.id == target.id }.type)
        } finally {
            db.close()
        }
    }

    @Test
    fun 跨账本共享账户_保存后两个账本都还在() = runBlocking {
        val db = freshDb()
        try {
            val a = db.ledgerDao().insert(Ledger(name = "账本A", isDefault = true))
            val b = db.ledgerDao().insert(Ledger(name = "账本B"))
            val repo = Repository(db)
            repo.addAccount(Account(ledgerId = a, name = "招行卡", type = "银行卡", ledgerIdsCsv = "$a,$b"))

            val shared = db.accountDao().observeForLedger(a).first().first()
            // 编辑页保存：chosenLedgers 原样带回来（CSV 不变），只改备注
            repo.updateAccount(shared.copy(note = "改了备注"))

            assertEquals(1, db.accountDao().observeForLedger(a).first().size)
            assertEquals(1, db.accountDao().observeForLedger(b).first().size)
        } finally {
            db.close()
        }
    }
}
