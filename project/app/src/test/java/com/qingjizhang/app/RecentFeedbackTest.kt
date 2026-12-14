package com.qingjizhang.app

import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.changedRecentId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentFeedbackTest {
    private val rows = (5L downTo 1L).map { id ->
        Txn(id, 1, 1, type = TxnType.EXPENSE, amountCents = 100, dateMillis = id)
    }

    @Test fun newRowAndEdit() {
        val added = rows.first().copy(id = 6)
        assertEquals(6L, changedRecentId(rows, listOf(added) + rows.take(4)))
        assertEquals(6L, changedRecentId(emptyList(), listOf(added)))
        assertEquals(4L, changedRecentId(rows, rows.map { if (it.id == 4L) it.copy(note = "晚餐") else it }))
    }

    @Test fun leaveOtherRowsStill() {
        assertNull(changedRecentId(emptyList(), rows))
        assertNull(changedRecentId(rows, rows))
        assertNull(changedRecentId(rows, rows.drop(1) + rows.last().copy(id = 7)))
        assertNull(changedRecentId(rows, rows.map { it.copy(note = "批量改动") }))
        assertNull(changedRecentId(rows.take(1), listOf(rows.first().copy(ledgerId = 2))))
    }
}
