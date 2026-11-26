package com.blyator.mpesa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MPesaParserTest {

    private fun p(s: String) = MPesaParser.parse(s, "MPESA", 0L)

    @Test fun pochiSend() {
        val t = p("TKA1 Confirmed. Ksh100.00 sent to JOHN  NJIHIA on 16/9/26 at 7:42 PM. New M-PESA balance is Ksh83.51. Transaction cost, Ksh0.00.")
        assertEquals("send", t.type)
        assertEquals("JOHN NJIHIA", t.name)
        assertNull(t.phone)
    }

    @Test fun paybill() {
        val t = p("TKA2 Confirmed. Ksh50.00 sent to SAFARICOM DATA BUNDLES for account SAFARICOM DATA BUNDLES on 23/6/26 at 6:24 AM. New M-PESA balance is Ksh1,376.99. Transaction cost, Ksh0.00.")
        assertEquals("paybill", t.type)
        assertEquals("SAFARICOM DATA BUNDLES", t.name)
    }

    @Test fun sendWithPhone() {
        val t = p("TKA3 Confirmed. Ksh2,000.00 sent to sammy  gairigi 0705384580 on 25/11/26 at 4:42 PM. New M-PESA balance is Ksh1,000.00. Transaction cost, Ksh33.00.")
        assertEquals("send", t.type)
        assertEquals("sammy gairigi", t.name)
        assertEquals("+254705384580", t.phone)
        assertEquals(2000.0, t.amount!!, 0.001)
        assertEquals(1000.0, t.balance!!, 0.001)
    }

    @Test fun receiveFromBank() {
        val t = p("TKA4 Confirmed.You have received Ksh10,000.00 from IM BANK LIMITED- APP on 12/11/26 at 6:52 PM. New M-PESA balance is Ksh10,385.59.")
        assertEquals("receive", t.type)
        assertEquals("in", t.direction)
        assertEquals("IM BANK LIMITED- APP", t.name)
    }

    @Test fun till() {
        val t = p("TKA5 Confirmed. Ksh2,000.00 paid to TRIOFUELS_3. on 7/11/26 at 10:28 AM.New M-PESA balance is Ksh2,376.35. Transaction cost, Ksh11.00.")
        assertEquals("buygoods", t.type)
        assertEquals("TRIOFUELS_3", t.name)
    }

    @Test fun agentDeposit() {
        val t = p("TKA6 Confirmed. On 4/8/26 at 6:40 PM Give Ksh10,000.00 cash to KOINET Const CO Ltd CHAMPION GIKUMENE New M-PESA balance is Ksh10,032.49.")
        assertEquals("deposit", t.type)
        assertEquals("in", t.direction)
        assertEquals("KOINET Const CO Ltd CHAMPION GIKUMENE", t.name)
    }

    @Test fun withdraw() {
        val t = p("TKA7 Confirmed.on 6/10/26 at 9:11 AMWithdraw Ksh1,500.00 from 414489 - Unipros Agriculture & logistics ltd Sheda Holdings New M-PESA balance is Ksh500.00. Transaction cost, Ksh29.00.")
        assertEquals("withdraw", t.type)
        assertEquals("Unipros Agriculture & logistics ltd Sheda Holdings", t.name)
    }

    @Test fun insufficientFunds() {
        val t = p("Dear customer, you do not have sufficient funds in your M-PESA account to pay Ksh3,960.34 to FACEBK")
        assertEquals("failed", t.type)
        assertEquals("none", t.direction)
    }

    @Test fun receiveWithPhone() {
        val t = p("TKB1 Confirmed. You have received Ksh500.00 from JANE DOE 0712345678 on 1/1/26 at 1:00 PM. New M-PESA balance is Ksh600.00.")
        assertEquals("receive", t.type)
        assertEquals("JANE DOE", t.name)
        assertNotNull(t.phone)
    }
}
