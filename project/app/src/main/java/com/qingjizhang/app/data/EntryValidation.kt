package com.qingjizhang.app.data

/**
 * 记一笔面板的保存校验（v2.29.0）。
 *
 * 之前只有一句「请先填写金额并选择账户」，把三种完全不同的情况捏在一句话里：
 * 用户只差账户时会跑去反复检查金额，改半天才发现是账户没选；
 * 互转没选转入、借贷没选借贷账户时，提示也一样含糊。
 *
 * 这里拆成**具体到「该做哪一件事」**的一句话，而且抽成纯函数 —— 它在 UI 里的调用点是
 * `AddEntrySheet` 的局部函数，没法单测；抽出来之后每个分支都能断言。
 *
 * 顺序即优先级：先金额、再资金账户、最后各类型专属的第二个账户。
 */
object EntryValidation {

    /**
     * @return 需要提示给用户的第一条问题；全部通过返回 null。
     *
     * v2.86.1：补上「退款 + 优惠不能超过账单金额」。
     * 以前两项各自 `coerceIn(0, 金额)`，看起来安全，实际会**同时**生效：
     * 账单 100、退款 80、优惠 80 → 落库是 100 / 80 / 80，实计金额被夹成 0，
     * 余额变动是一笔 0 元的账，而退款列还写着 80（对账时怎么都对不上）。
     * 这明显是填错了，应该在保存前拦住，而不是静默把金额夹成 0。
     */
    fun error(
        type: TxnType,
        amountCents: Long,
        accountId: Long,
        toAccountId: Long,
        loanAccountId: Long,
        /** 退款 / 优惠（分）：只有收支账单才有意义 */
        refundCents: Long = 0L,
        discountCents: Long = 0L
    ): String? = when {
        amountCents <= 0L -> "请先填写金额"
        accountId == 0L -> "请选择账户"
        // 互转：转入必须选，且不能和转出是同一个（同账户互转等于没转，还会把余额算歪）
        type == TxnType.TRANSFER && toAccountId == 0L -> "请选择转入账户"
        type == TxnType.TRANSFER && toAccountId == accountId -> "转出和转入不能是同一个账户"
        // 借贷：资金账户与借贷账户必须都选，且不能相同
        type == TxnType.LEND_BORROW && loanAccountId == 0L -> "请选择借贷账户"
        type == TxnType.LEND_BORROW && loanAccountId == accountId -> "资金账户和借贷账户不能是同一个"
        refundCents.coerceAtLeast(0L) + discountCents.coerceAtLeast(0L) > amountCents ->
            "退款和优惠加起来不能超过账单金额"
        else -> null
    }

    /**
     * 兼容旧调用点的布尔版（只关心「能不能存」的地方用）。
     */
    fun ok(
        type: TxnType,
        amountCents: Long,
        accountId: Long,
        toAccountId: Long,
        loanAccountId: Long,
        refundCents: Long = 0L,
        discountCents: Long = 0L
    ): Boolean = error(
        type, amountCents, accountId, toAccountId, loanAccountId, refundCents, discountCents
    ) == null
}
