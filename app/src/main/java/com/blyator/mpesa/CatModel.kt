package com.blyator.mpesa

import org.json.JSONArray
import org.json.JSONObject

data class Choice(val name: String, val emoji: String?) {
    val label: String get() = if (emoji.isNullOrBlank()) name else "$emoji $name"

    // Button text: long names keep the first word; a still-long word drops the emoji to fit
    val shortLabel: String get() {
        val n = if (name.length > 10 && ' ' in name) name.substringBefore(' ') else name
        return if (emoji.isNullOrBlank() || n.length > 10) n else "$emoji $n"
    }
}

// Offline copy of GET /api/categories/model
data class CatModel(
    val version: String?,
    val categories: List<Choice>,
    val rules: Map<String, String>,
    val people: Map<String, List<String>>,
    val kinds: Map<String, List<String>>,
    val overall: List<String>,
) {
    private val byName = categories.associateBy { it.name.lowercase() }

    fun choice(name: String?): Choice? = name?.let { byName[it.lowercase()] }

    // Categories a spend can take
    fun outChoices(): List<Choice> = categories.filter { !it.name.equals(RECEIVE, ignoreCase = true) }

    // Longest known counterparty inside the text
    fun counterparty(text: String): String? {
        val t = text.lowercase()
        return (rules.keys + people.keys).filter { it.isNotBlank() && it in t }.maxByOrNull { it.length }
    }

    fun rank(kind: String?, cp: String?): List<Choice> {
        val score = HashMap<String, Double>()
        fun add(list: List<String>?, w: Double) {
            if (list.isNullOrEmpty()) return
            list.forEachIndexed { i, n -> score.merge(n.lowercase(), w * (list.size - i) / list.size, Double::plus) }
        }
        add(cp?.let { people[it] }, 5.0)
        add(kind?.let { kinds[it] }, 2.0)
        add(overall, 1.0)
        return outChoices().withIndex()
            .sortedWith(compareByDescending<IndexedValue<Choice>> { score[it.value.name.lowercase()] ?: 0.0 }.thenBy { it.index })
            .map { it.value }
    }

    fun decide(body: String): Decision {
        val text = SmsText.clean(body)
        val cp = counterparty(text)
        val ranked = rank(SmsText.kind(text), cp)
        val rule = cp?.let { rules[it] }?.let(::choice)
        if (rule != null) return Decision(cp, rule, "rule", ranked)
        val guess = cp?.let { people[it]?.firstOrNull() }?.let(::choice)?.takeIf { it in ranked }
        return Decision(cp, guess, if (guess != null) "people" else null, listOfNotNull(guess) + ranked.filter { it != guess })
    }

    companion object {
        const val RECEIVE = "receive"
        const val BUTTONS = 3

        val FALLBACK: CatModel = listOf(
            "Food & Groceries" to "🍽️", "Shopping" to "🛒", "Bar & Drinks" to "🍻", "Fare" to "🚌", "Bills" to "🧾", "Airtime & Data" to "📱",
            "Transfer" to "👤", "Family" to "👪", "Entertainment" to "🎬", "Investment" to "📈", "Other" to "💸",
        ).map { Choice(it.first, it.second) }.let { CatModel(null, it, emptyMap(), emptyMap(), emptyMap(), it.map(Choice::name)) }

        fun parse(json: String): CatModel {
            val o = JSONObject(json)
            val cats = o.optJSONArray("categories").objects().mapNotNull { c ->
                c.optString("name").takeIf { it.isNotBlank() }?.let { Choice(it, c.optStringOrNull("emoji")) }
            }
            val rules = o.optJSONObject("rules").entries { k, v -> (v as? String)?.let { k.lowercase() to it } }
            val people = o.optJSONObject("people").entries { k, v -> (v as? JSONArray)?.let { k.lowercase() to it.strings() } }
            val kinds = o.optJSONObject("kinds").entries { k, v -> (v as? JSONArray)?.let { k to it.strings() } }
            return CatModel(o.optStringOrNull("version"), cats, rules, people, kinds, o.optJSONArray("overall").strings())
        }

        private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).ifBlank { null } }

        private fun <V> JSONObject?.entries(f: (String, Any?) -> Pair<String, V>?): Map<String, V> =
            if (this == null) emptyMap() else keys().asSequence().mapNotNull { f(it, opt(it)) }.toMap()
    }
}

// by: "rule" = success only, "people" = guess plus buttons, null = buttons only
// ordered: guess first, then ranked; the picker lists all of it
data class Decision(val counterparty: String?, val category: Choice?, val by: String?, val ordered: List<Choice>) {
    val buttons: List<Choice> get() = if (by == "rule") emptyList() else ordered.take(CatModel.BUTTONS)
}

// Conditional GET outcome for the cached model
object ModelFetch {
    data class Outcome(val json: String?, val etag: String?, val changed: Boolean)

    fun ifNoneMatch(storedEtag: String?, haveModel: Boolean): String? = storedEtag?.takeIf { haveModel && it.isNotBlank() }

    fun outcome(code: Int, body: String?, etag: String?, storedEtag: String?): Outcome? = when {
        code == 304 -> Outcome(null, storedEtag, false)
        code in 200..299 && body != null && runCatching { CatModel.parse(body) }.isSuccess -> Outcome(body, etag, true)
        else -> null
    }
}
