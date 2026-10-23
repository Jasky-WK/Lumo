package com.qingjizhang.app.data

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 账户 ↔ 账本关系表的同步（P2-2）。
 *
 * 背景：account.ledgerIdsCsv 用逗号字符串存「这个账户适用于哪些账本」，
 * 查询只能 LIKE、改起来全是字符串操作。v17 起新增 [AccountLedger] 关系表承担查询，
 * CSV 列**保留不动**（备份文件兼容 + 回填的数据源），由本对象把 CSV 幂等同步进表：
 *
 * - 启动时（BookkeepingApp.onCreate）同步一次：老库升级、恢复旧备份后都能补齐；
 * - 账户写入后（Repository.addAccount / updateAccount）同步一次：改完立刻生效；
 * - 同步是「全表重建」（DELETE + INSERT），账户表很小，代价可忽略；
 * - 收尾会清掉指向不存在账本的悬空行。
 *
 * ⚠️ v2.9.1v2 修复：整个「删 + 重建」必须在一个事务里。之前四条语句各自自动提交，
 * 账户页的 Flow 可能恰好在 DELETE 之后、INSERT 之前重查，拿到**空账户列表**；
 * 而后续 INSERT 的失效通知又可能被合并掉，界面就一直空白，直到重启。
 * 现在整体事务化：观察者要么看到旧数据、要么看到新数据，永远不会看到中间的空表。
 */
object AccountLedgerSync {

    /**
     * 全表重建：CSV → account_ledgers。幂等，可反复调用。
     *
     * @return 兜底补回来的关联条数（0 表示一切正常）。调用方可据此写诊断日志——
     *         兜底是静默的，不记一笔的话，真出问题时我们永远不知道发生过。
     */
    fun sync(db: SupportSQLiteDatabase): Int {
        // 已经在事务里（例如 Repository 的 withTransaction / 恢复流程）就直接参与，避免嵌套
        val ownTransaction = !db.inTransaction()
        val noLinkBefore = countNoLink(db)
        if (ownTransaction) db.beginTransaction()
        try {
            db.execSQL("DELETE FROM account_ledgers")
            // 没写 CSV 的账户：只适用于自己的 ledgerId
            db.execSQL(
                "INSERT OR IGNORE INTO account_ledgers (accountId, ledgerId) " +
                    "SELECT id, ledgerId FROM account WHERE ledgerIdsCsv IS NULL OR TRIM(ledgerIdsCsv) = ''"
            )
            // 写了 CSV 的账户：递归拆串（SQLite 没有 split，用递归 CTE）
            db.execSQL(
                "INSERT OR IGNORE INTO account_ledgers (accountId, ledgerId) " +
                    "WITH RECURSIVE split(id, name, rest) AS (" +
                    "SELECT id, '', ledgerIdsCsv || ',' FROM account WHERE TRIM(ledgerIdsCsv) != '' " +
                    "UNION ALL " +
                    "SELECT id, substr(rest, 1, instr(rest, ',') - 1), substr(rest, instr(rest, ',') + 1) " +
                    "FROM split WHERE rest != ''" +
                    ") " +
                    "SELECT id, CAST(name AS INTEGER) FROM split " +
                    "WHERE name != '' AND CAST(name AS INTEGER) > 0"
            )
            // 清掉指向不存在账本的悬空行（账本被彻底删除等）
            db.execSQL(
                "DELETE FROM account_ledgers WHERE ledgerId NOT IN (SELECT id FROM ledger)"
            )
            // v2.13.1step 兜底①：未删除的账户如果一条关联都没有，先挂回它自己的 ledgerId
            // （CSV 写成 "0"、或者 CSV 指向已删账本时，上面的重建和清理会把它清空，
            //  账户就从「按账本查」的列表里彻底消失——用户看到的是「账户没了」）
            db.execSQL(
                "INSERT OR IGNORE INTO account_ledgers (accountId, ledgerId) " +
                    "SELECT a.id, a.ledgerId FROM account a " +
                    "WHERE a.deletedAt = 0 AND a.ledgerId > 0 " +
                    "AND a.ledgerId IN (SELECT id FROM ledger) " +
                    "AND NOT EXISTS (SELECT 1 FROM account_ledgers al WHERE al.accountId = a.id)"
            )
            // 兜底②：ledgerId 也无效（0 或指向已删账本）的，挂到最早创建的那个账本。
            // 宁可让它出现在一个账本里，也不能让它凭空消失。
            db.execSQL(
                "INSERT OR IGNORE INTO account_ledgers (accountId, ledgerId) " +
                    "SELECT a.id, (SELECT id FROM ledger ORDER BY id ASC LIMIT 1) FROM account a " +
                    "WHERE a.deletedAt = 0 " +
                    "AND NOT EXISTS (SELECT 1 FROM account_ledgers al WHERE al.accountId = a.id) " +
                    "AND EXISTS (SELECT 1 FROM ledger)"
            )
            if (ownTransaction) db.setTransactionSuccessful()
        } finally {
            if (ownTransaction) db.endTransaction()
        }
        return (noLinkBefore - countNoLink(db)).coerceAtLeast(0)
    }

    /** 没有任何账本关联的未删除账户数 */
    private fun countNoLink(db: SupportSQLiteDatabase): Int =
        db.query(
            "SELECT COUNT(*) FROM account a WHERE a.deletedAt = 0 " +
                "AND NOT EXISTS (SELECT 1 FROM account_ledgers al WHERE al.accountId = a.id)"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
}
