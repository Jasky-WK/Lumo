package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountLedgerSync
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.DataIntegrity
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v2.14.0：数据自检的测试。
 *
 * 自检的意义不只是「给用户看」——它要能把真实存在的异常**数字准确报出来**，
 * 否则诊断日志里那句「全部正常」就是假的。这里故意造四种坏数据，逐个验证能被发现。
 */
@RunWith(RobolectricTestRunner::class)
class DataIntegrityTest {

    private suspend fun freshDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private suspend fun seedAccount(db: AppDatabase): Long {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "账本A", isDefault = true))
        Repository(db).addAccount(Account(ledgerId = ledgerId, name = "现金", type = "现金"))
        return ledgerId
    }

    @Test
    fun `正常数据自检全绿`() = runBlocking {
        val db = freshDb()
        try {
            seedAccount(db)
            val r = DataIntegrity.check(db)
            assertTrue("应该判定为健康：$r", r.healthy)
            assertEquals(1, r.accountsLive)
            assertEquals(0, r.accountsNoLedgerLink)
            assertEquals(0, r.danglingLinks)
        } finally {
            db.close()
        }
    }

    @Test
    fun `账户失去账本关联能被自检发现`() = runBlocking {
        val db = freshDb()
        try {
            seedAccount(db)
            // 模拟异常：关联表被清掉（真实场景里就是「账户消失」那一刻）
            db.openHelper.writableDatabase.execSQL("DELETE FROM account_ledgers")

            val r = DataIntegrity.check(db)
            assertEquals(1, r.accountsNoLedgerLink)
            assertFalse("有关联缺失就不该报健康", r.healthy)
        } finally {
            db.close()
        }
    }

    @Test
    fun `指向已删账本的悬空关联能被发现`() = runBlocking {
        val db = freshDb()
        try {
            seedAccount(db)
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO account_ledgers (accountId, ledgerId) VALUES (1, 999999)"
            )
            val r = DataIntegrity.check(db)
            assertEquals(1, r.danglingLinks)
            assertFalse(r.healthy)
        } finally {
            db.close()
        }
    }

    @Test
    fun `配置里含0能被发现`() = runBlocking {
        val db = freshDb()
        try {
            seedAccount(db)
            val acc = db.accountDao().all().first()
            db.accountDao().update(acc.copy(ledgerIdsCsv = "0"))
            val r = DataIntegrity.check(db)
            assertEquals(1, r.accountsBadCsv)
            assertFalse(r.healthy)
        } finally {
            db.close()
        }
    }

    @Test
    fun `兜底修复会返回修复条数并把数据修好`() = runBlocking {
        val db = freshDb()
        try {
            seedAccount(db)
            db.openHelper.writableDatabase.execSQL("DELETE FROM account_ledgers")
            assertFalse(DataIntegrity.check(db).healthy)

            val fixed = AccountLedgerSync.sync(db.openHelper.writableDatabase)

            assertEquals("应该报告修好了 1 条", 1, fixed)
            assertTrue("修完之后应恢复健康", DataIntegrity.check(db).healthy)
        } finally {
            db.close()
        }
    }
}
