package com.paisapulse.transaction

import com.paisapulse.domain.model.TxStatus
import com.paisapulse.notification.TrackingState
import com.paisapulse.notification.TrackingStatusResolver
import com.paisapulse.parser.SmsSource
import com.paisapulse.parser.SupportedApps
import com.paisapulse.parser.TransactionParserRegistry
import com.paisapulse.settings.UserSettings
import com.paisapulse.sms.bankSmsToRaw
import com.paisapulse.testutil.FakeSettingsRepository
import com.paisapulse.testutil.Fixtures
import com.paisapulse.testutil.Fixtures.T0
import com.paisapulse.testutil.InMemoryTransactionRepository
import com.paisapulse.testutil.RecordingNotifier
import com.paisapulse.testutil.tx
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class CrossChannelTest {

    private val engine = DeduplicationEngine()
    private val window = 120_000L

    // ---------- dedup engine ----------

    @Test fun `app payment and bank SMS for the same amount are one payment`() {
        val app = tx(id = 1, amountRupees = 250, timestamp = T0, merchant = "Swiggy")
        val sms = tx(amountRupees = 250, timestamp = T0 + 40_000, merchant = "SWIGGY", source = SmsSource.PACKAGE)
        assertEquals(DedupDecision.Duplicate(app, DuplicateReason.CROSS_CHANNEL), engine.evaluate(sms, listOf(app), window))
    }

    @Test fun `different references across channels stay separate`() {
        val app = tx(id = 1, amountRupees = 250, timestamp = T0, ref = "111111111111")
        val sms = tx(amountRupees = 250, timestamp = T0 + 40_000, ref = "222222222222", source = SmsSource.PACKAGE)
        assertTrue(engine.evaluate(sms, listOf(app), window) !is DedupDecision.Duplicate)
    }

    @Test fun `an already paired payment does not absorb a second SMS`() {
        val app = tx(id = 1, amountRupees = 20, timestamp = T0).copy(pairedSource = "HDFC Bank SMS")
        val sms = tx(amountRupees = 20, timestamp = T0 + 30_000, merchant = "Other", source = SmsSource.PACKAGE)
        assertTrue(engine.evaluate(sms, listOf(app), window) !is DedupDecision.Duplicate)
    }

    @Test fun `far apart in time is not cross-channel`() {
        val app = tx(id = 1, amountRupees = 250, timestamp = T0)
        val sms = tx(amountRupees = 250, timestamp = T0 + 30 * 60_000, source = SmsSource.PACKAGE)
        assertTrue(engine.evaluate(sms, listOf(app), window) is DedupDecision.Unique)
    }

    @Test fun `manual entries are never auto-merged with SMS`() {
        val manual = tx(id = 1, amountRupees = 250, timestamp = T0, source = "manual", manual = true)
        val sms = tx(amountRupees = 250, timestamp = T0 + 10_000, source = SmsSource.PACKAGE)
        val d = engine.evaluate(sms, listOf(manual), window)
        assertTrue(d !is DedupDecision.Duplicate || (d as DedupDecision.Duplicate).reason != DuplicateReason.CROSS_CHANNEL)
    }

    // ---------- tracking status ----------

    @Test fun `bank SMS keeps tracking live without notification access`() {
        assertEquals(TrackingState.SMS_ONLY, TrackingStatusResolver.resolve(false, true, false, 4, smsActive = true))
        assertEquals(TrackingState.ACTIVE, TrackingStatusResolver.resolve(true, true, true, 4, smsActive = true))
        assertEquals(TrackingState.PAUSED, TrackingStatusResolver.resolve(false, false, false, 4, smsActive = true))
    }

    // ---------- processor ----------

    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.parse("2026-11-21T18:00:00").atZone(zone).toInstant().toEpochMilli()
    private val repo = InMemoryTransactionRepository()
    private val notifier = RecordingNotifier()

    private fun processor(sms: Boolean) = TransactionProcessor(
        filter = NotificationFilter(TransactionParserRegistry.default().packages),
        registry = TransactionParserRegistry.default(),
        validator = TransactionValidator(),
        dedup = DeduplicationEngine(),
        classifier = CategoryClassifier(),
        refundMatcher = RefundMatcher(),
        repository = repo,
        settingsRepository = FakeSettingsRepository(UserSettings(dailyBudgetPaise = 50_000, smsTrackingEnabled = sms)),
        notifier = notifier,
        clock = Clock.fixed(Instant.ofEpochMilli(now), zone),
        zoneProvider = { zone },
    )

    private val hdfcSms = "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 21/11/26\nRef 431298765012\nNot You?"

    @Test fun `bank SMS is recorded when SMS tracking is on`() = runTest {
        val out = processor(sms = true).process(bankSmsToRaw("AX-HDFCBK", hdfcSms, now - 60_000))
        assertTrue(out.toString(), out is ProcessingOutcome.Recorded)
        val t = (out as ProcessingOutcome.Recorded).transaction
        assertEquals(25_000L, t.amountPaise)
        assertEquals(TxStatus.CONFIRMED, t.status)
        assertEquals(SmsSource.PACKAGE, t.sourcePackage)
    }

    @Test fun `bank SMS is ignored when SMS tracking is off`() = runTest {
        val out = processor(sms = false).process(bankSmsToRaw("AX-HDFCBK", hdfcSms, now - 60_000))
        assertTrue(out is ProcessingOutcome.Filtered)
        assertTrue(repo.all.isEmpty())
    }

    @Test fun `app notification then SMS counts once and notifies once`() = runTest {
        val p = processor(sms = true)
        p.process(Fixtures.n(SupportedApps.PHONEPE, "Paid ₹250 to Swiggy", "Payment successful", key = "pp", at = now - 90_000))
        val out = p.process(bankSmsToRaw("AX-HDFCBK", hdfcSms, now - 60_000))
        assertTrue(out.toString(), out is ProcessingOutcome.Duplicate)
        assertEquals(1, repo.all.count { it.isCountedExpense })
        assertEquals("HDFC Bank SMS", repo.all.single().pairedSource)
        assertEquals("431298765012", repo.all.single().transactionRef)
        assertEquals(1, notifier.posted.size)
    }

    @Test fun `silent inbox scan records without notifying`() = runTest {
        val out = processor(sms = true).process(bankSmsToRaw("AX-HDFCBK", hdfcSms, now - 60_000), silent = true)
        assertTrue(out is ProcessingOutcome.Recorded)
        assertEquals(0, notifier.posted.size)
    }

    @Test fun `OTP SMS is never stored`() = runTest {
        processor(sms = true).process(bankSmsToRaw("AX-HDFCBK", "OTP for txn of Rs.2,000.00 at AMAZON is 482913.", now - 60_000))
        assertTrue(repo.all.isEmpty())
    }
}
