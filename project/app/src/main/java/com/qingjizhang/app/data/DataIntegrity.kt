package com.qingjizhang.app.data

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据自检（v2.14.0）。
 *
 * 为什么需要：v2.13.1step 给「账户↔账本关联表」加了兜底——关联丢了会自动补回来。
 * 但**兜底是静默的**：补了几个、补了谁的，没人知道。用户报「账户怪怪的」时，
 * 我们只能靠猜。这个对象把「有没有异常数据」变成可读出的一组数字，
 * 由诊断日志带出来。
 *
 * 只读查询，不改任何数据；全部是 COUNT，代价可忽略。
 */
object DataIntegrity {

    data class Report(
        /** 未删除的账户数 */
        val accountsLive: Int,
        /** 一条账本关联都没有的账户数（正常应为 0——兜底会补） */
        val accountsNoLedgerLink: Int,
        /** ledgerId 无效（<=0 或指向不存在的账本）的账户数 */
        val accountsBadLedgerId: Int,
        /**
         * ledgerIdsCsv 里含 0 的账户数。
         *
         * 注意：**空字符串是合法的**（表示「只属于 ledgerId 这一个账本」），
         * 不算异常；只有明确写了 0 才是坏数据（同步时会被 CAST > 0 过滤掉）。
         */
        val accountsBadCsv: Int,
        /** 指向不存在账本的关联行（正常应为 0） */
        val danglingLinks: Int
    ) {
        /** 一切正常 */
        val healthy: Boolean
            get() = accountsNoLedgerLink == 0 && accountsBadLedgerId == 0 &&
                accountsBadCsv == 0 && danglingLinks == 0
    }

    fun check(db: RoomDatabase): Report = check(db.openHelper.readableDatabase)

    fun check(db: SupportSQLiteDatabase): Report = Report(
        accountsLive = count(db, "SELECT COUNT(*) FROM account WHERE deletedAt = 0"),
        accountsNoLedgerLink = count(
            db,
            "SELECT COUNT(*) FROM account a WHERE a.deletedAt = 0 " +
                "AND NOT EXISTS (SELECT 1 FROM account_ledgers al WHERE al.accountId = a.id)"
        ),
        accountsBadLedgerId = count(
            db,
            "SELECT COUNT(*) FROM account WHERE deletedAt = 0 " +
                "AND (ledgerId <= 0 OR ledgerId NOT IN (SELECT id FROM ledger))"
        ),
        accountsBadCsv = count(
            db,
            "SELECT COUNT(*) FROM account WHERE deletedAt = 0 " +
                "AND ledgerIdsCsv IS NOT NULL AND TRIM(ledgerIdsCsv) != '' " +
                "AND ',' || ledgerIdsCsv || ',' LIKE '%,0,%'"
        ),
        danglingLinks = count(
            db,
            "SELECT COUNT(*) FROM account_ledgers WHERE ledgerId NOT IN (SELECT id FROM ledger)"
        )
    )

    /** 一行摘要，直接进诊断日志 */
    fun describe(r: Report): String = buildString {
        appendLine("账户 ${r.accountsLive} 个")
        if (r.healthy) {
            append("（全部正常：每个账户都有账本关联，没有悬空数据）")
        } else {
            appendLine("（发现异常，供排查用——不影响使用）")
            if (r.accountsNoLedgerLink > 0) appendLine("  · 无账本关联：${r.accountsNoLedgerLink} 个")
            if (r.accountsBadLedgerId > 0) appendLine("  · ledgerId 无效：${r.accountsBadLedgerId} 个")
            if (r.accountsBadCsv > 0) appendLine("  · 配置里含 0（无效账本）：${r.accountsBadCsv} 个")
            if (r.danglingLinks > 0) appendLine("  · 指向已删账本的关联行：${r.danglingLinks} 条")
        }
    }

    private fun count(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
}
