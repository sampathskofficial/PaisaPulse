package com.paisapulse.transaction

import com.paisapulse.budget.TimeRange
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.testutil.Fixtures.T0
import com.paisapulse.testutil.InMemoryTransactionRepository
import com.paisapulse.testutil.tx
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionActionsTest {

    private val repo = InMemoryTransactionRepository()
    private val actions = TransactionActions(repo, CategoryClassifier(), RefundMatcher(), now = { T0 })
    private val day = TimeRange(T0 - 86_400_000, T0 + 86_400_000)

    @Test fun `manual expense counts in budget`() = runTest {
        actions.addManual(12_500, "Auto fare", Category.TRANSPORT, T0, "to office")
        val t = repo.all.single()
        assertTrue(t.isManual)
        assertEquals(TxStatus.CONFIRMED, t.status)
        assertEquals(12_500L, repo.netSpending(day))
    }

    @Test fun `editing category teaches a merchant rule`() = runTest {
        val id = repo.insert(tx(amountRupees = 10, timestamp = T0, merchant = "Raju Stores"))
        actions.saveEdits(repo.getById(id)!!, "Raju Stores", Category.GROCERIES, null)
        assertEquals(Category.GROCERIES, repo.getById(id)!!.category)
        assertTrue(repo.getById(id)!!.userEdited)
        assertEquals(Category.GROCERIES, repo.categoryRuleFor("rajustores"))
    }

    @Test fun `auto detected amount cannot be edited but manual can`() = runTest {
        val autoId = repo.insert(tx(amountRupees = 10, timestamp = T0))
        actions.saveEdits(repo.getById(autoId)!!, "X", Category.OTHER, null, amountPaise = 99_900)
        assertEquals(1_000L, repo.getById(autoId)!!.amountPaise)
        val manualId = actions.addManual(1_000, "Y", null, T0, null)
        actions.saveEdits(repo.getById(manualId)!!, "Y", Category.OTHER, null, amountPaise = 2_000)
        assertEquals(2_000L, repo.getById(manualId)!!.amountPaise)
    }

    @Test fun `confirm and dismiss review items`() = runTest {
        val id = repo.insert(tx(amountRupees = 20, timestamp = T0, status = TxStatus.PENDING, matched = 99))
        actions.confirm(repo.getById(id)!!)
        assertEquals(TxStatus.CONFIRMED, repo.getById(id)!!.status)
        assertNull(repo.getById(id)!!.matchedTransactionId)
        actions.dismiss(repo.getById(id)!!)
        assertEquals(0L, repo.netSpending(day))
    }

    @Test fun `manual refund reconciliation`() = runTest {
        val payId = repo.insert(tx(amountRupees = 300, timestamp = T0 - 3_600_000, merchant = "Myntra"))
        val refundId = repo.insert(tx(amountRupees = 300, timestamp = T0, merchant = "Unknown", type = TxType.REFUND, status = TxStatus.PENDING))
        val refund = repo.getById(refundId)!!
        val candidates = actions.refundCandidates(refund)
        assertEquals(listOf(payId), candidates.map { it.id })
        actions.linkRefund(refund, candidates.first())
        assertEquals(0L, repo.netSpending(day))
        actions.unlinkRefund(repo.getById(refundId)!!)
        assertEquals(30_000L, repo.netSpending(day))
    }

    @Test fun `deleting an original unlinks its refund`() = runTest {
        val payId = repo.insert(tx(amountRupees = 300, timestamp = T0))
        repo.insert(tx(amountRupees = 300, timestamp = T0, type = TxType.REFUND, matched = payId))
        actions.delete(repo.getById(payId)!!)
        assertNull(repo.all.single().matchedTransactionId)
    }
}
