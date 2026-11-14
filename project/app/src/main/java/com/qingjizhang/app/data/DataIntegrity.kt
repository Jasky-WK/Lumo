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
        val danglingLinks: Int,
        /**
         * v2.24：下面几项是后来新增表 / 列的悬空引用。
         * 它们都按「正常应为 0」处理——App 自己删数据时会顺手清理关联，
         * 所以非 0 说明是历史遗留或恢复备份带进来的孤立数据。
         */
        /** 账单标签关联里，指向不存在账单或不存在标签的行数 */
        val txnTagsOrphan: Int = 0,
        /** 分类 id 指向不存在分类的账单数（删一级分类时的历史遗留，**属于正常现象**） */
        val txnsBadCategory: Int = 0,
        /** 预算里账本 / 分类 / 账户任一项指向不存在的行数 */
        val budgetsOrphan: Int = 0,
        /** 应收应付里账本 / 分类 / 账户 / 结算账单任一项指向不存在的行数 */
        val receivablesOrphan: Int = 0,
        /** 标签挂在不存在账本上的个数 */
        val tagsBadLedger: Int = 0
    ) {
        /**
         * 一切正常。
         *
         * 注意 [txnsBadCategory] **不算**在内：删一级分类时 App 故意不追改历史账单的分类 id
         * （见 BackupManager.REF_RULES 的注释），那种悬空是设计内的历史遗留，
         * 拿它判红会让所有老用户一开诊断就看到「异常」。它只在描述里单独提一句。
         */
        val healthy: Boolean
            get() = accountsNoLedgerLink == 0 && accountsBadLedgerId == 0 &&
                accountsBadCsv == 0 && danglingLinks == 0 &&
                txnTagsOrphan == 0 && budgetsOrphan == 0 &&
                receivablesOrphan == 0 && tagsBadLedger == 0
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
        ),
        txnTagsOrphan = count(
            db,
            "SELECT COUNT(*) FROM txn_tags " +
                "WHERE txnId NOT IN (SELECT id FROM txn) OR tagId NOT IN (SELECT id FROM tags)"
        ),
        txnsBadCategory = count(
            db,
            "SELECT COUNT(*) FROM txn WHERE categoryId != 0 " +
                "AND categoryId NOT IN (SELECT id FROM category)"
        ),
        budgetsOrphan = count(
            db,
            "SELECT COUNT(*) FROM budgets WHERE " +
                "ledgerId NOT IN (SELECT id FROM ledger) " +
                "OR (categoryId != 0 AND categoryId NOT IN (SELECT id FROM category)) " +
                "OR (accountId != 0 AND accountId NOT IN (SELECT id FROM account))"
        ),
        receivablesOrphan = count(
            db,
            "SELECT COUNT(*) FROM receivables WHERE " +
                "ledgerId NOT IN (SELECT id FROM ledger) " +
                "OR (categoryId != 0 AND categoryId NOT IN (SELECT id FROM category)) " +
                "OR (accountId != 0 AND accountId NOT IN (SELECT id FROM account)) " +
                "OR (settledTxnId != 0 AND settledTxnId NOT IN (SELECT id FROM txn))"
        ),
        tagsBadLedger = count(
            db,
            "SELECT COUNT(*) FROM tags WHERE ledgerId NOT IN (SELECT id FROM ledger)"
        )
    )

    /** 一行摘要，直接进诊断日志 */
    fun describe(r: Report): String = buildString {
        appendLine("账户 ${r.accountsLive} 个")
        if (r.healthy) {
            append("（全部正常：账本关联完整，标签 / 预算 / 应收应付都没有悬空引用）")
        } else {
            appendLine("（发现异常，供排查用——不影响使用）")
            if (r.accountsNoLedgerLink > 0) appendLine("  · 无账本关联的账户：${r.accountsNoLedgerLink} 个")
            if (r.accountsBadLedgerId > 0) appendLine("  · ledgerId 无效的账户：${r.accountsBadLedgerId} 个")
            if (r.accountsBadCsv > 0) appendLine("  · 配置里含 0（无效账本）：${r.accountsBadCsv} 个")
            if (r.danglingLinks > 0) appendLine("  · 指向已删账本的关联行：${r.danglingLinks} 条")
            if (r.txnTagsOrphan > 0) appendLine("  · 悬空的账单标签关联：${r.txnTagsOrphan} 条")
            if (r.budgetsOrphan > 0) appendLine("  · 引用失效的自定义预算：${r.budgetsOrphan} 条")
            if (r.receivablesOrphan > 0) appendLine("  · 引用失效的应收应付：${r.receivablesOrphan} 条")
            if (r.tagsBadLedger > 0) appendLine("  · 挂在已删账本上的标签：${r.tagsBadLedger} 个")
        }
        // 历史遗留单独一行：不属于异常，但排查「分类怎么变空了」时是有效线索
        if (r.txnsBadCategory > 0) {
            appendLine("  · 分类已删除的历史账单：${r.txnsBadCategory} 笔（删一级分类时的正常遗留，仅供参考）")
        }
    }

    private fun count(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
}
