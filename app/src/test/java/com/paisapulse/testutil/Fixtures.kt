package com.paisapulse.testutil

import com.paisapulse.parser.RawNotification
import com.paisapulse.parser.SupportedApps

/**
 * Anonymized, SYNTHETIC notification fixtures. Names, VPAs and reference numbers are invented.
 * The wording approximates commonly reported formats but is NOT an official specification -
 * real payment-app notifications vary by app version, language and A/B experiments.
 * Add real (anonymized) samples here as they are collected during device testing.
 */
object Fixtures {
    const val T0 = 1_732_170_000_000L // fixed instant used across tests

    fun n(pkg: String, title: String?, text: String?, key: String = "0|$pkg|1|null|10001", at: Long = T0, big: String? = null) =
        RawNotification(packageName = pkg, title = title, text = text, bigText = big, subText = null, postedAt = at, key = key)

    // ---------- Google Pay ----------
    val gpaySuccess = n(SupportedApps.GOOGLE_PAY, "You paid ₹250.00 to Ravi Kumar", "Payment successful · UPI transaction ID 431298765012")
    val gpaySuccessTitlePayee = n(SupportedApps.GOOGLE_PAY, "Sharma Tea Stall", "₹40 paid")
    val gpayIncoming = n(SupportedApps.GOOGLE_PAY, "Anita paid you ₹500", "Money added to your bank account")
    val gpayRequest = n(SupportedApps.GOOGLE_PAY, "Rahul requested ₹1,200", "Tap to pay or decline")
    val gpayCashback = n(SupportedApps.GOOGLE_PAY, "You won ₹15 cashback!", "Scratch your reward card now")
    val gpayPromo = n(SupportedApps.GOOGLE_PAY, "Get up to ₹100 off on recharges", "Limited time offer")

    // ---------- PhonePe ----------
    val phonepeSuccess = n(SupportedApps.PHONEPE, "Paid ₹149 to Zomato", "Payment successful. Txn ID T2411211830456789012")
    val phonepeSent = n(SupportedApps.PHONEPE, "Sent ₹1,000 to Priya S", "UPI Ref No 432109876543")
    val phonepeFailed = n(SupportedApps.PHONEPE, "Payment of ₹300 to Kiran Stores failed", "Any amount debited will be refunded in 3-5 days")
    val phonepeIncoming = n(SupportedApps.PHONEPE, "Received ₹750 from Amit", "Credited to your account")
    val phonepePending = n(SupportedApps.PHONEPE, "Payment of ₹220 to Metro Card is pending", "We'll update you shortly")
    val phonepeRefund = n(SupportedApps.PHONEPE, "Refund of ₹149 credited", "Your refund from Zomato has been credited to your bank account")
    val phonepeBalance = n(SupportedApps.PHONEPE, "Check your bank balance", "Tap to view balance")

    // ---------- Paytm ----------
    val paytmSuccess = n(SupportedApps.PAYTM, "Paid Rs.75 to Chai Point", "UPI Ref: 433322211100")
    val paytmSuccessAlt = n(SupportedApps.PAYTM, "Rs 1,23,456.50 paid successfully to Royal Furniture", "Bank Ref No 998877665544")
    val paytmReminder = n(SupportedApps.PAYTM, "Electricity bill due", "Pay now to avoid late fee. Reminder")
    val paytmOtp = n(SupportedApps.PAYTM, "Your OTP is 482913", "Do not share your OTP for payment of Rs 500")

    // ---------- BHIM ----------
    val bhimSuccess = n(SupportedApps.BHIM, "Transaction successful", "Your payment of Rs.500.00 to ravi@okaxis is successful. UPI Ref No 412398765432")
    val bhimDeclined = n(SupportedApps.BHIM, "Transaction declined", "Your payment of Rs.500.00 to ravi@okaxis was declined by the bank")

    // ---------- Edge cases ----------
    val missingAmount = n(SupportedApps.PHONEPE, "Payment successful", "Your payment to Big Bazaar is complete")
    val unknownMerchant = n(SupportedApps.GOOGLE_PAY, "Payment successful", "₹99 paid")
    val rupeeSymbolVariant = n(SupportedApps.PHONEPE, "Paid ₨ 60 to Auto Fare", "Payment successful")
    val inrFormat = n(SupportedApps.PHONEPE, "Paid INR 2,499.99 to Croma Store", "Payment successful")
    val garbage = n(SupportedApps.PHONEPE, null, "\u0000\u0007 ### ₹₹₹ ...")
    val unrelatedPackage = n("com.whatsapp", "Mom", "Paid ₹500 to the milkman?")
}
