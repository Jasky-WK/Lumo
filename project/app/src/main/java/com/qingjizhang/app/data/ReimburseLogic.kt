package com.qingjizhang.app.data

/**
 * 报销的纯计算（v2.69.0）。
 *
 * 只做「一笔总额怎么摊到几条账单上」这类算术，不碰数据库、不碰 UI，
 * 方便单测把尾差与额度上限钉住 —— 这几处错一分钱，用户对账时就会怀疑整个账本。
 */
object ReimburseLogic {

    /**
     * 按各条可报额度比例，把 [totalCents] 分摊到 [rooms] 上。
     *
     * 规则：
     * - 总额超过可报额度之和时，最多摊到额度之和（**绝不超额**，超额是账务错误）；
     * - 先按比例向下取整，再把剩下的分按「余量最大」优先逐分补齐；
     * - 余量相同时按原顺序取，结果完全确定（同样的输入永远同样的输出）。
     *
     * @return 与 [rooms] 等长的金额列表，和恒等于 `min(total, rooms.sum())`
     */
    fun allocate(totalCents: Long, rooms: List<Long>): List<Long> {
        if (rooms.isEmpty()) return emptyList()
        val cap = rooms.map { it.coerceAtLeast(0L) }
        val capSum = cap.sum()
        if (capSum <= 0L || totalCents <= 0L) return cap.map { 0L }

        val target = totalCents.coerceAtMost(capSum)
        val out = LongArray(cap.size)
        var used = 0L
        for (i in cap.indices) {
            val v = target * cap[i] / capSum
            out[i] = v
            used += v
        }
        // 比例取整的余数一定小于条数，所以这个循环最多跑 n-1 分
        var rest = target - used
        while (rest > 0L) {
            var best = -1
            var bestRoom = 0L
            for (i in cap.indices) {
                val room = cap[i] - out[i]
                if (room > bestRoom) {
                    bestRoom = room
                    best = i
                }
            }
            if (best < 0) break
            out[best] += 1L
            rest -= 1L
        }
        return out.toList()
    }

    /**
     * 逐条金额的合法化：不小于 0、不超过该条可报额度。
     * 界面上的输入框在用户乱输（删成空、输入 9999）时都过一遍这里。
     */
    fun clamp(amount: Long, room: Long): Long = amount.coerceIn(0L, room.coerceAtLeast(0L))

    /** 本次报销合计（分）：逐条金额之和 */
    fun total(amounts: Collection<Long>): Long = amounts.sumOf { it.coerceAtLeast(0L) }
}
