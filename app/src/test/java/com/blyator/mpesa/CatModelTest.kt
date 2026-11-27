package com.blyator.mpesa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatModelTest {

    private val json = """
        {"version":"abc123","categories":[
          {"name":"Food","emoji":"🍽️"},{"name":"Transport","emoji":"🚗"},{"name":"Bills","emoji":"🧾"},
          {"name":"Transfer","emoji":"👤"},{"name":"Fun","emoji":null},{"name":"receive","emoji":"💰"},
          {"name":"Other","emoji":"💸"},{"name":"Drinks","emoji":"🍺"},{"name":"Family","emoji":"👪"}],
         "rules":{"kplc prepaid":"Bills"},
         "people":{"john":["Fun"],"john njihia":["Family","Transfer"],"triofuels_3":["Transport"]},
         "kinds":{"till":["Food","Transport"],"person":["Transfer"]},
         "overall":["Food","Transport","Transfer","Bills","Fun","Other","Drinks","Family","receive"]}
    """.trimIndent()

    private val m = CatModel.parse(json)

    @Test fun parse() {
        assertEquals("abc123", m.version)
        assertEquals(9, m.categories.size)
        assertNull(m.categories[4].emoji)
        assertEquals("Fun", m.categories[4].label)
        assertEquals("🍽️ Food", m.categories[0].label)
        assertEquals("Bills", m.rules["kplc prepaid"])
        assertEquals(listOf("Family", "Transfer"), m.people["john njihia"])
        assertEquals(listOf("Food", "Transport"), m.kinds["till"])
        assertEquals(9, m.overall.size)
    }

    @Test fun parseToleratesMissingParts() {
        val e = CatModel.parse("""{"categories":[{"name":"Food"}]}""")
        assertNull(e.version)
        assertTrue(e.rules.isEmpty() && e.people.isEmpty() && e.kinds.isEmpty() && e.overall.isEmpty())
    }

    @Test fun counterpartyLongestMatch() {
        assertEquals("john njihia", m.counterparty("Ksh100.00 sent to JOHN NJIHIA on 16/9/26"))
        assertEquals("john", m.counterparty("Ksh100.00 sent to JOHN KAMAU on 16/9/26"))
        assertEquals("kplc prepaid", m.counterparty("sent to KPLC PREPAID for account 123"))
        assertNull(m.counterparty("paid to NOBODY KNOWN"))
    }

    @Test fun rankingOrder() {
        val r = m.rank("person", "john njihia").map { it.name }
        assertEquals(listOf("Transfer", "Family", "Food"), r.take(3))
        val t = m.rank("till", null).map { it.name }
        assertEquals(listOf("Food", "Transport", "Transfer"), t.take(3))
        val o = m.rank(null, null).map { it.name }
        assertEquals(listOf("Food", "Transport", "Transfer", "Bills", "Fun", "Other", "Drinks", "Family"), o)
        assertFalse(o.contains("receive"))
    }

    @Test fun decideRule() {
        val d = m.decide("TKA1ABCDEF Confirmed. Ksh500.00 sent to KPLC PREPAID for account 1234 on 1/1/26 at 1:00 PM.")
        assertEquals("rule", d.by)
        assertEquals("Bills", d.category?.name)
        assertTrue(d.buttons.isEmpty())
    }

    @Test fun decidePeople() {
        val d = m.decide("TKA1ABCDEF Confirmed. Ksh2,000.00 paid to TRIOFUELS_3. on 7/11/26 at 10:28 AM.")
        assertEquals("people", d.by)
        assertEquals("Transport", d.category?.name)
        assertEquals("Transport", d.buttons.first().name)
        assertEquals(CatModel.BUTTONS, d.buttons.size)
    }

    @Test fun decidePeopleGuessFirst() {
        val d = m.decide("TKA1ABCDEF Confirmed. Ksh100.00 sent to JOHN NJIHIA on 16/9/26 at 7:42 PM.")
        assertEquals("Family", d.category?.name)
        assertEquals(listOf("Family", "Transfer", "Food"), d.buttons.map { it.name })
    }

    @Test fun decideNone() {
        val d = m.decide("TKA1ABCDEF Confirmed. Ksh300.00 paid to JAVA HOUSE. on 7/11/26 at 10:28 AM.")
        assertNull(d.by)
        assertNull(d.category)
        assertEquals(listOf("Food", "Transport"), d.buttons.take(2).map { it.name })
        assertEquals(3, d.buttons.size)
        assertEquals(8, d.ordered.size)
    }

    @Test fun fallbackMirrorsSeed() {
        val f = CatModel.FALLBACK
        assertEquals(
            listOf("🍽️ Food & Groceries", "🛒 Shopping", "🍻 Bar & Drinks", "🚌 Fare", "🧾 Bills", "📱 Airtime & Data", "👤 Transfer",
                "👪 Family", "🎬 Entertainment", "📈 Investment", "💸 Other"),
            f.categories.map { it.label }
        )
        assertEquals("🍽️ Food & Groceries", f.categories.first().label)
        assertEquals("💸 Other", f.categories.last().label)
        assertEquals("🍻 Bar & Drinks", f.choice("bar & drinks")?.label)
        val d = f.decide("TKA1ABCDEF Confirmed. Ksh300.00 paid to JAVA HOUSE. on 7/11/26")
        assertEquals(listOf("Food & Groceries", "Shopping", "Bar & Drinks"), d.buttons.map { it.name })
        assertEquals(11, d.ordered.size)
        assertEquals(listOf("🍽️ Food", "🛒 Shopping", "🍻 Bar"), d.buttons.map { it.shortLabel })
        assertEquals("📱 Airtime", f.choice("airtime & data")?.shortLabel)
        assertEquals("Entertainment", f.choice("entertainment")?.shortLabel)
        assertEquals("📈 Investment", f.choice("investment")?.shortLabel)
    }

    @Test fun etagHelpers() {
        assertEquals("\"v1\"", ModelFetch.ifNoneMatch("\"v1\"", haveModel = true))
        assertNull(ModelFetch.ifNoneMatch("\"v1\"", haveModel = false))
        assertNull(ModelFetch.ifNoneMatch(null, haveModel = true))

        val notModified = ModelFetch.outcome(304, null, null, "\"v1\"")!!
        assertFalse(notModified.changed)
        assertEquals("\"v1\"", notModified.etag)

        val fresh = ModelFetch.outcome(200, json, "\"v2\"", "\"v1\"")!!
        assertTrue(fresh.changed)
        assertEquals("\"v2\"", fresh.etag)
        assertEquals(json, fresh.json)

        assertNull(ModelFetch.outcome(200, "not json", "\"v3\"", "\"v1\""))
        assertNull(ModelFetch.outcome(500, null, null, "\"v1\""))
    }
}
