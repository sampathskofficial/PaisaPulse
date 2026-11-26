package com.paisapulse.notification

import com.paisapulse.budget.BudgetThresholds
import com.paisapulse.settings.NotificationVerbosity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMessageBuilderTest {

    private fun event(amount: Long, before: Long, after: Long, limit: Long = 50_000) =
        BudgetEvent(amount, "Chai Point", before, after, limit, BudgetThresholds(50, 80))

    @Test fun `detailed update matches spec wording`() {
        val m = NotificationMessageBuilder.build(event(5_000, 13_000, 18_000), NotificationVerbosity.DETAILED)!!
        assertEquals(MessageChannel.UPDATES, m.channel)
        assertEquals("Payment detected: ₹50 · Chai Point", m.title)
        assertEquals("Spent today: ₹180 / ₹500\n₹320 remaining today.", m.body)
    }

    @Test fun `crossing warning threshold produces alert`() {
        val m = NotificationMessageBuilder.build(event(10_000, 30_000, 40_000), NotificationVerbosity.DETAILED)!!
        assertEquals(MessageChannel.ALERTS, m.channel)
        assertEquals("You have used 80% of today's budget.", m.title)
        assertEquals("₹100 remaining.", m.body)
    }

    @Test fun `crossing the limit produces overspend alert`() {
        val m = NotificationMessageBuilder.build(event(25_000, 40_000, 65_000), NotificationVerbosity.DETAILED)!!
        assertEquals(MessageChannel.ALERTS, m.channel)
        assertEquals("Daily budget exceeded", m.title)
        assertEquals("You spent ₹650 against a ₹500 budget.", m.body)
    }

    @Test fun `already exceeded shows over budget in update`() {
        val m = NotificationMessageBuilder.build(event(5_000, 65_000, 70_000), NotificationVerbosity.DETAILED)!!
        assertEquals(MessageChannel.UPDATES, m.channel)
        assertTrue(m.body.contains("Over budget by ₹200."))
    }

    @Test fun `alerts only suppresses routine updates but not alerts`() {
        assertNull(NotificationMessageBuilder.build(event(5_000, 0, 5_000), NotificationVerbosity.ALERTS_ONLY))
        assertEquals(MessageChannel.ALERTS, NotificationMessageBuilder.build(event(60_000, 0, 60_000), NotificationVerbosity.ALERTS_ONLY)!!.channel)
    }

    @Test fun `compact shows remaining`() {
        val m = NotificationMessageBuilder.build(event(5_000, 0, 5_000), NotificationVerbosity.COMPACT)!!
        assertEquals("₹450 left today", m.title)
    }

    @Test fun `lock screen version never contains amounts`() {
        listOf(
            event(5_000, 0, 5_000), event(10_000, 30_000, 40_000), event(25_000, 40_000, 65_000),
        ).forEach { e ->
            val m = NotificationMessageBuilder.build(e, NotificationVerbosity.DETAILED)!!
            assertFalse(m.publicTitle.contains('₹'))
            assertFalse(m.publicBody.contains('₹'))
        }
    }
}

class TrackingStatusResolverTest {
    @Test fun `access denied or revoked needs access`() {
        assertEquals(TrackingState.NEEDS_ACCESS, TrackingStatusResolver.resolve(false, true, true, 4))
        assertEquals(TrackingState.NEEDS_ACCESS, TrackingStatusResolver.resolve(false, true, false, 4))
    }

    @Test fun `other states`() {
        assertEquals(TrackingState.PAUSED, TrackingStatusResolver.resolve(true, false, true, 4))
        assertEquals(TrackingState.NO_APPS, TrackingStatusResolver.resolve(true, true, true, 0))
        assertEquals(TrackingState.DISCONNECTED, TrackingStatusResolver.resolve(true, true, false, 4))
        assertEquals(TrackingState.ACTIVE, TrackingStatusResolver.resolve(true, true, true, 4))
    }
}
