package com.qingjizhang.app

import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.vm.savedEntryText
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedEntryTest {
    private val entry = Txn(ledgerId = 1, accountId = 1, type = TxnType.EXPENSE, amountCents = 1, dateMillis = 0)

    @Test fun preservesCents() {
        assertEquals("已记一笔 · 支出 ¥0.01", savedEntryText(entry))
        assertEquals("已记一笔 · 收入 ¥167,772.17", savedEntryText(entry.copy(type = TxnType.INCOME, amountCents = 16777217)))
    }

    @Test fun confirmsTransferAndLoans() {
        assertEquals("已记一笔 · 互转 ¥0.01", savedEntryText(entry.copy(type = TxnType.TRANSFER)))
        val loan = entry.copy(type = TxnType.LEND_BORROW)
        assertEquals("已记一笔 · 借出 ¥0.01", savedEntryText(loan.copy(direction = Direction.LEND)))
        assertEquals("已记一笔 · 借入 ¥0.01", savedEntryText(loan.copy(direction = Direction.BORROW)))
    }
}
