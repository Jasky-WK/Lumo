package com.qingjizhang.app

import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.vm.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SearchPageTest {
    private val bill = Txn(ledgerId = 1, accountId = 1, type = TxnType.EXPENSE, amountCents = 3500, dateMillis = 42)
    private val rows = (1L..401L).map { bill.copy(id = it, accountId = if (it == 401L) 2 else 1) }

    @Test fun filterBeforeLimit() {
        val page = searchPage(rows, SearchMatcher("支出", emptyList(), emptyList()),
            SearchFilter(accountIds = setOf(2L)), emptyList(), LocalDate.now(), emptyMap(), 1)
        assertEquals(401L, page.hits.single().txn.id)
        assertFalse(page.hasMore)
    }

    @Test fun onlyShowTruncationWhenThereIsAnotherResult() {
        fun page(size: Int) = searchPage(rows.take(size), null, SearchFilter(minCents = 1),
            emptyList(), LocalDate.now(), emptyMap(), 1)
        assertFalse(page(400).hasMore)
        assertTrue(page(401).hasMore)
        assertEquals(400, page(401).hits.size)
    }

    @Test fun netExcludesTransfersAndLoans() {
        val hits = listOf(bill.copy(refundCents = 500), bill.copy(type = TxnType.INCOME),
            bill.copy(type = TxnType.TRANSFER), bill.copy(type = TxnType.LEND_BORROW))
            .map { SearchHit(it, emptyList()) }
        assertEquals(500L, searchNet(hits))
    }
}
