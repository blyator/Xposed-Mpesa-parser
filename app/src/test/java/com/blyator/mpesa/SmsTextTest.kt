package com.blyator.mpesa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTextTest {

    private val till = "TKA5ABCDEF Confirmed. Ksh2,000.00 paid to TRIOFUELS_3. on 7/11/26 at 10:28 AM.New M-PESA balance is Ksh2,376.35. Transaction cost, Ksh11.00."
    private val paybill = "TKA2ABCDEF Confirmed. Ksh50.00 sent to SAFARICOM DATA BUNDLES for account SAFARICOM DATA BUNDLES on 23/6/26 at 6:24 AM. New M-PESA balance is Ksh1,376.99."
    private val person = "TKA3ABCDEF Confirmed. Ksh2,000.00 sent to sammy  gairigi 0705384580 on 25/11/26 at 4:42 PM. New M-PESA balance is Ksh1,000.00."
    private val received = "TKA4ABCDEF Confirmed.You have received Ksh10,000.00 from IM BANK LIMITED- APP on 12/11/26 at 6:52 PM. New M-PESA balance is Ksh10,385.59."

    @Test fun senderFilter() {
        assertTrue(SmsText.isWatchedSender("MPESA"))
        assertTrue(SmsText.isWatchedSender("m-pesa"))
        assertTrue(SmsText.isWatchedSender(" AirtelMoney "))
        assertFalse(SmsText.isWatchedSender("Safaricom"))
        assertFalse(SmsText.isWatchedSender("AIRTEL"))
        assertFalse(SmsText.isWatchedSender(null))
    }

    @Test fun amountIsFirstKshAfterCode() {
        assertEquals(2000.0, SmsText.amount(till)!!, 0.001)
        assertEquals(50.0, SmsText.amount(paybill)!!, 0.001)
        assertEquals(500.0, SmsText.amount("ABCD123456. Ksh 500.00 sent to JOHN 0712345678 on 1/1/26 at 1:00 PM. Bal: Ksh 100.00")!!, 0.001)
        assertNull(SmsText.amount("hello"))
    }

    @Test fun formatKsh() {
        assertEquals("Ksh2,000", SmsText.formatKsh(2000.0))
        assertEquals("Ksh83.51", SmsText.formatKsh(83.51))
    }

    @Test fun codeAndKey() {
        assertEquals("TKA5ABCDEF", SmsText.code(till))
        assertEquals("ABC12345XY", SmsText.code("TID: ABC12345XY. Received Ksh 500.00 from JOHN on 1/1/26 at 1:00 PM. Bal: Ksh 900"))
        assertEquals("TKA5ABCDEF", SmsText.key("MPESA", till))
        val k = SmsText.key("MPESA", "Your account balance was: M-PESA Account : Ksh100.00")
        assertTrue(k.startsWith("h"))
        assertEquals(k, SmsText.key("mpesa", "Your account  balance was: M-PESA Account : Ksh100.00"))
    }

    @Test fun direction() {
        assertEquals("out", SmsText.direction(till))
        assertEquals("out", SmsText.direction(paybill))
        assertEquals("in", SmsText.direction(received))
        assertEquals("none", SmsText.direction("Failed. You do not have sufficient funds in your M-PESA account to pay Ksh3,960.34 to FACEBK"))
        assertEquals("none", SmsText.direction("TKA9ABCDEF Confirmed. Your account balance was: M-PESA Account : Ksh100.00 on 1/1/26"))
        assertEquals("none", SmsText.direction("You have cancelled the transaction to send Ksh500.00 to JOHN"))
    }

    @Test fun kind() {
        assertEquals("till", SmsText.kind(till))
        assertEquals("paybill", SmsText.kind(paybill))
        assertEquals("person", SmsText.kind(person))
        assertEquals("person", SmsText.kind("ABCD123456. Ksh 500.00 sent to JOHN 712345678 on 1/1/26 at 1:00 PM. Bal: Ksh 100.00"))
        assertEquals("till", SmsText.kind("TKA1ABCDEF Confirmed. Ksh100.00 sent to JOHN  NJIHIA on 16/9/26 at 7:42 PM. New M-PESA balance is Ksh83.51."))
        assertEquals("airtime", SmsText.kind("TKA1ABCDEF Confirmed. You bought Ksh20.00 of airtime on 1/1/26"))
        assertNull(SmsText.kind(received))
    }
}
