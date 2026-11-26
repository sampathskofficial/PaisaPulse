package com.paisapulse.transaction

import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.notification.MessageChannel
import com.paisapulse.parser.RawNotification
import com.paisapulse.parser.SupportedApps
import com.paisapulse.parser.TransactionParserRegistry
import com.paisapulse.settings.UserSettings
import com.paisapulse.testutil.FakeSettingsRepository
import com.paisapulse.testutil.Fixtures
import com.paisapulse.testutil.InMemoryTransactionRepository
import com.paisapulse.testutil.RecordingNotifier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class TransactionProcessorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    private val now = at("2026-11-21T18:00:00")
    private val repo = InMemoryTransactionRepository()
    private val settings = FakeSettingsRepository(UserSettings(dailyBudgetPaise = 50_000))
    private val notifier = RecordingNotifier()

    private fun processor(clockMillis: Long = now, zoneId: ZoneId = zone) = TransactionProcessor(
        filter = NotificationFilter(SupportedApps.allPackages),
        registry = TransactionParserRegistry.default(),
        validator = TransactionValidator(),
        dedup = DeduplicationEngine(),
        classifier = CategoryClassifier(),
        refundMatcher = RefundMatcher(),
        repository = repo,
        settingsRepository = settings,
        notifier = notifier,
        clock = Clock.fixed(Instant.ofEpochMilli(clockMillis), zoneId),
        zoneProvider = { zoneId },
    )

    private fun RawNotification.at(t: Long, key: String = this.key) = copy(postedAt = t, key = key)

    @Test fun `successful payment is recorded, categorised and notified`() = runTest {
        val out = processor().process(Fixtures.phonepeSuccess.at(now - 60_000))
        assertTrue(out is ProcessingOutcome.Recorded)
        val tx = (out as ProcessingOutcome.Recorded).transaction
        assertEquals(14_900L, tx.amountPaise)
        assertEquals(TxStatus.CONFIRMED, tx.status)
        assertEquals(Category.FOOD, tx.category)
        assertTrue(out.notified)
        assertEquals("Spent today: ₹149 / ₹500\n₹351 remaining today.", notifier.posted.single().body)
    }

    @Test fun `identical re-posted notification is processed once`() = runTest {
        val p = processor()
        val n = Fixtures.phonepeSuccess.at(now - 60_000)
        p.process(n)
        assertEquals(ProcessingOutcome.AlreadyProcessed, p.process(n))
        assertEquals(1, repo.all.size)
        assertEquals(1, notifier.posted.size)
    }

    @Test fun `same payment reported again with same reference is a duplicate and not re-notified`() = runTest {
        val p = processor()
        p.process(Fixtures.phonepeSent.at(now - 60_000, key = "k1"))
        val again = Fixtures.phonepeSent.copy(title = "₹1,000 sent to Priya S", key = "k2", postedAt = now - 30_000)
        val out = p.process(again)
        assertTrue(out is ProcessingOutcome.Duplicate)
        assertEquals(1, repo.all.size)
        assertEquals(1, notifier.posted.size)
    }

    @Test fun `two genuine payments with the same amount are both kept`() = runTest {
        val p = processor()
        p.process(Fixtures.n(SupportedApps.PHONEPE, "Paid ₹20 to Chai Point", "UPI Ref No 111111111111", key = "a", at = now - 50_000))
        p.process(Fixtures.n(SupportedApps.PHONEPE, "Paid ₹20 to Chai Point", "UPI Ref No 222222222222", key = "b", at = now - 40_000))
        assertEquals(2, repo.all.count { it.isCountedExpense })
    }

    @Test fun `look-alike payment without references waits for review`() = runTest {
        val p = processor()
        p.process(Fixtures.n(SupportedApps.PHONEPE, "Paid ₹20 to Chai Point", "Payment successful", key = "a", at = now - 50_000))
        val out = p.process(Fixtures.n(SupportedApps.GOOGLE_PAY, "You paid ₹20.00 to Chai Point", "Payment successful", key = "b", at = now - 40_000))
        assertTrue(out is ProcessingOutcome.PossibleDuplicate)
        val second = repo.all.last()
        assertEquals(TxStatus.PENDING, second.status)
        assertTrue(second.isPossibleDuplicate)
        assertEquals(1, notifier.posted.size)
    }

    @Test fun `ignored notifications never create transactions`() = runTest {
        val p = processor()
        listOf(
            Fixtures.phonepeFailed, Fixtures.gpayIncoming, Fixtures.gpayRequest, Fixtures.gpayCashback,
            Fixtures.gpayPromo, Fixtures.paytmReminder, Fixtures.phonepeBalance, Fixtures.paytmOtp,
            Fixtures.missingAmount, Fixtures.garbage,
        ).forEachIndexed { i, n -> p.process(n.at(now - 1_000L * i, key = "k$i")) }
        assertTrue(repo.all.isEmpty())
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun `unsupported app and disabled detection are filtered`() = runTest {
        assertEquals(
            ProcessingOutcome.Filtered(FilterRejection.UNSUPPORTED_PACKAGE),
            processor().process(Fixtures.unrelatedPackage),
        )
        settings.update { it.copy(detectionEnabled = false) }
        assertEquals(
            ProcessingOutcome.Filtered(FilterRejection.DETECTION_DISABLED),
            processor().process(Fixtures.phonepeSuccess),
        )
        settings.update { it.copy(detectionEnabled = true, enabledPackages = setOf(SupportedApps.PAYTM)) }
        assertEquals(
            ProcessingOutcome.Filtered(FilterRejection.APP_DISABLED),
            processor().process(Fixtures.phonepeSuccess),
        )
    }

    @Test fun `pending then success upgrades the same transaction`() = runTest {
        val p = processor()
        p.process(Fixtures.phonepePending.at(now - 60_000, key = "slot"))
        assertEquals(TxStatus.PENDING, repo.all.single().status)
        assertTrue(notifier.posted.isEmpty())

        val success = Fixtures.n(SupportedApps.PHONEPE, "Paid ₹220 to Metro Card", "Payment successful", key = "slot", at = now - 30_000)
        val out = p.process(success)
        assertTrue(out is ProcessingOutcome.Upgraded)
        assertEquals(TxStatus.CONFIRMED, repo.all.single().status)
        assertEquals(1, notifier.posted.size)
    }

    @Test fun `pending then failure marks it failed`() = runTest {
        val p = processor()
        p.process(Fixtures.phonepePending.at(now - 60_000, key = "slot"))
        val failed = Fixtures.n(SupportedApps.PHONEPE, "Payment of ₹220 to Metro Card failed", "Please try again", key = "slot", at = now - 30_000)
        assertTrue(p.process(failed) is ProcessingOutcome.MarkedFailed)
        assertEquals(TxStatus.FAILED, repo.all.single().status)
    }

    @Test fun `refund matching original reduces today's spending and is not an expense`() = runTest {
        val p = processor()
        p.process(Fixtures.phonepeSuccess.at(now - 3_600_000, key = "pay"))
        val out = p.process(Fixtures.phonepeRefund.at(now - 60_000, key = "refund"))
        assertTrue(out is ProcessingOutcome.RefundRecorded)
        assertEquals(1L, (out as ProcessingOutcome.RefundRecorded).matchedOriginalId)
        val refund = repo.all.last()
        assertEquals(TxType.REFUND, refund.type)
        assertEquals(TxStatus.CONFIRMED, refund.status)
        assertFalse(refund.isCountedExpense)
        val window = com.paisapulse.budget.DayWindow(zone)
        assertEquals(0L, repo.netSpending(window.dayRange(window.dateOf(now))))
    }

    @Test fun `unmatched refund is kept for manual reconciliation`() = runTest {
        val out = processor().process(Fixtures.phonepeRefund.at(now))
        assertEquals(null, (out as ProcessingOutcome.RefundRecorded).matchedOriginalId)
        assertEquals(TxStatus.PENDING, repo.all.single().status)
    }

    @Test fun `budget exceeded sends overspend alert`() = runTest {
        val p = processor()
        p.process(Fixtures.n(SupportedApps.PAYTM, "Paid Rs.400 to Book Depot", "UPI Ref: 433322211101", key = "a", at = now - 60_000))
        p.process(Fixtures.n(SupportedApps.PAYTM, "Paid Rs.250 to Book Depot", "UPI Ref: 433322211102", key = "b", at = now - 30_000))
        val last = notifier.posted.last()
        assertEquals(MessageChannel.ALERTS, last.channel)
        assertEquals("You spent ₹650 against a ₹500 budget.", last.body)
    }

    @Test fun `notification permission denied does not crash or lose the transaction`() = runTest {
        notifier.permissionGranted = false
        val out = processor().process(Fixtures.phonepeSuccess.at(now - 60_000))
        assertTrue(out is ProcessingOutcome.Recorded)
        assertFalse((out as ProcessingOutcome.Recorded).notified)
        assertEquals(1, notifier.suppressed)
        assertEquals(1, repo.all.size)
    }

    @Test fun `payment just before midnight counts for that day and is notified`() = runTest {
        val beforeMidnight = at("2026-11-21T23:59:30")
        val p = processor(clockMillis = at("2026-11-21T23:59:45"))
        val out = p.process(Fixtures.phonepeSuccess.at(beforeMidnight))
        assertTrue((out as ProcessingOutcome.Recorded).notified)
        // After midnight the new day starts at zero spending.
        val window = com.paisapulse.budget.DayWindow(zone)
        assertEquals(0L, repo.netSpending(window.dayRange(window.dateOf(at("2026-11-22T00:00:10")))))
    }

    @Test fun `old notification replayed after reconnect is stored but not notified as today`() = runTest {
        val yesterday = at("2026-11-20T21:00:00")
        val out = processor().process(Fixtures.phonepeSuccess.at(yesterday))
        assertTrue(out is ProcessingOutcome.Recorded)
        assertFalse((out as ProcessingOutcome.Recorded).notified)
    }

    @Test fun `payment after timezone change is bucketed by new local day`() = runTest {
        // Device now in Dubai; 23:30 IST on 21 Nov is 22:00 in Dubai, still 21 Nov there.
        val dubai = ZoneId.of("Asia/Dubai")
        val t = at("2026-11-21T23:30:00")
        val out = processor(clockMillis = t + 60_000, zoneId = dubai).process(Fixtures.phonepeSuccess.at(t))
        assertTrue((out as ProcessingOutcome.Recorded).notified)
    }

    @Test fun `user taught category is applied to future payments`() = runTest {
        repo.setCategoryRule("zomato", Category.ENTERTAINMENT)
        val out = processor().process(Fixtures.phonepeSuccess.at(now - 60_000))
        assertEquals(Category.ENTERTAINMENT, (out as ProcessingOutcome.Recorded).transaction.category)
    }
}
