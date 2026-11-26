package com.paisapulse.transaction

import com.paisapulse.testutil.Fixtures.T0
import com.paisapulse.testutil.tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeduplicationEngineTest {

    private val engine = DeduplicationEngine()
    private val window = 120_000L

    @Test fun `same upi reference is a duplicate even hours apart and across apps`() {
        val existing = tx(id = 1, amountRupees = 100, timestamp = T0, ref = "412398765432", source = "a")
        val candidate = tx(amountRupees = 100, timestamp = T0 + 3 * 3_600_000, ref = "412398765432", source = "b")
        val d = engine.evaluate(candidate, listOf(existing), window)
        assertEquals(DedupDecision.Duplicate(existing, DuplicateReason.TRANSACTION_REF), d)
    }

    @Test fun `bank reference duplicate`() {
        val existing = tx(id = 1, amountRupees = 100, timestamp = T0).copy(bankRef = "BR998877")
        val candidate = tx(amountRupees = 100, timestamp = T0).copy(bankRef = "BR998877")
        assertTrue(engine.evaluate(candidate, listOf(existing), window) is DedupDecision.Duplicate)
    }

    @Test fun `same notification slot with same amount and payee is duplicate`() {
        val existing = tx(id = 1, amountRupees = 50, timestamp = T0, merchant = "Chai", notificationKey = "k1")
        val candidate = tx(amountRupees = 50, timestamp = T0 + 5_000, merchant = "Chai", notificationKey = "k1")
        assertEquals(DedupDecision.Duplicate(existing, DuplicateReason.NOTIFICATION_KEY), engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `identical amounts with different references are NOT merged`() {
        val existing = tx(id = 1, amountRupees = 20, timestamp = T0, merchant = "Chai", ref = "111111111111")
        val candidate = tx(amountRupees = 20, timestamp = T0 + 10_000, merchant = "Chai", ref = "222222222222")
        assertEquals(DedupDecision.Unique, engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `similar payment without references is only a possible duplicate`() {
        val existing = tx(id = 1, amountRupees = 20, timestamp = T0, merchant = "Chai Point", notificationKey = "k1")
        val candidate = tx(amountRupees = 20, timestamp = T0 + 30_000, merchant = "Chai Point", notificationKey = "k2")
        assertEquals(DedupDecision.PossibleDuplicate(existing), engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `same amount outside window is unique`() {
        val existing = tx(id = 1, amountRupees = 20, timestamp = T0, merchant = "Chai")
        val candidate = tx(amountRupees = 20, timestamp = T0 + window + 1, merchant = "Chai")
        assertEquals(DedupDecision.Unique, engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `same amount different payee is unique`() {
        val existing = tx(id = 1, amountRupees = 20, timestamp = T0, merchant = "Chai Point")
        val candidate = tx(amountRupees = 20, timestamp = T0 + 1_000, merchant = "Metro")
        assertEquals(DedupDecision.Unique, engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `similarity fingerprints never auto merge`() {
        val fp = Fingerprints.transaction("p", null, null, 2_000, "Chai", T0)
        assertTrue(fp.startsWith(Fingerprints.SIMILARITY_PREFIX))
        val existing = tx(id = 1, amountRupees = 20, timestamp = T0, merchant = "Chai", ref = "111111111111").copy(fingerprint = fp)
        val candidate = tx(amountRupees = 20, timestamp = T0, merchant = "Chai", ref = "222222222222").copy(fingerprint = fp)
        assertEquals(DedupDecision.Unique, engine.evaluate(candidate, listOf(existing), window))
    }

    @Test fun `reference fingerprints are stable and prefixed`() {
        val a = Fingerprints.transaction("p", "abc123456789", null, 1, null, 0)
        val b = Fingerprints.transaction("q", "ABC123456789", null, 999, "x", 99_999_999)
        assertEquals(a, b)
        assertTrue(a.startsWith(Fingerprints.REF_PREFIX))
    }
}
