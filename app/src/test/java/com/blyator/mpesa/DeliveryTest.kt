package com.blyator.mpesa

import com.blyator.mpesa.Delivery.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class DeliveryTest {

    private val pick = Outbox.PATH_CATEGORY
    private val ingest = Outbox.PATH_INGEST

    @Test fun success() {
        assertEquals(Action.DONE, Delivery.decide(pick, 200))
        assertEquals(Action.DONE, Delivery.decide(pick, 202))
        assertEquals(Action.DONE, Delivery.decide(ingest, 200))
    }

    @Test fun unknownCategoryAsksAgain() {
        assertEquals(Action.ASK_AGAIN, Delivery.decide(pick, 400))
    }

    @Test fun badKeyStops() {
        assertEquals(Action.STOP, Delivery.decide(pick, 401))
        assertEquals(Action.STOP, Delivery.decide(ingest, 401))
    }

    @Test fun serverTroubleRetries() {
        assertEquals(Action.RETRY, Delivery.decide(pick, 500))
        assertEquals(Action.RETRY, Delivery.decide(pick, 503))
        assertEquals(Action.RETRY, Delivery.decide(ingest, 429))
        assertEquals(Action.RETRY, Delivery.decide(ingest, 408))
    }

    @Test fun otherClientErrorsDrop() {
        assertEquals(Action.DROP, Delivery.decide(ingest, 400))
        assertEquals(Action.DROP, Delivery.decide(pick, 404))
        assertEquals(Action.DROP, Delivery.decide(pick, 413))
    }
}
