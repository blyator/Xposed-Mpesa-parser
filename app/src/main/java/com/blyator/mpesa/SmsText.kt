package com.blyator.mpesa

import java.security.MessageDigest

// Pure text checks; safe to run in the host process
object SmsText {

    private val SENDERS = setOf("mpesa", "m-pesa", "airtelmoney")

    private val IC = setOf(RegexOption.IGNORE_CASE)
    private val CODE = Regex("^([A-Z0-9]{10}) ?(?i:confirmed|completed)\\b")
    private val AIRTEL_TID = Regex("^TID: ?(\\w+)\\.", IC)
    private val AIRTEL_SEND = Regex("^(\\w{8,14})\\. Ksh", IC)
    private val AIRTEL_CONFIRMED = Regex("^(\\w+) Confirmed\\.", IC)
    private val KSH = Regex("Ksh ?([\\d,]+(?:\\.\\d{1,2})?)", IC)
    private val SPACE = Regex("\\s+")
    private val PHONE = Regex("\\b(?:\\+?254|0)?[17]\\d{8}\\b|\\b0\\d{3}\\*{3}\\d{3}\\b")

    private val SKIP = Regex(
        "do not have sufficient funds|insufficient funds|failed|Your account balance was|You have cancelled the transaction|" +
            "Reversal of transaction|has been (?:successfully )?reversed|Hakikisha",
        IC
    )
    private val MONEY_IN = Regex(
        "You have received|^TID: ?\\w+\\. Received|transferred from M-Shwari|from your KCB M-PESA account|Give Ksh ?[\\d,.]+ cash to",
        IC
    )
    private val MONEY_OUT = Regex(
        "sent to|paid to|Withdraw Ksh|of airtime|Bundle purchase successful|transferred to M-Shwari|transfered to KCB M-PESA account",
        IC
    )

    fun isWatchedSender(sender: String?): Boolean = sender?.trim()?.lowercase() in SENDERS

    fun clean(body: String): String = SPACE.replace(body, " ").trim()

    fun code(body: String): String? {
        val s = clean(body)
        return CODE.find(s)?.groupValues?.get(1)
            ?: AIRTEL_TID.find(s)?.groupValues?.get(1)
            ?: AIRTEL_SEND.find(s)?.groupValues?.get(1)
            ?: AIRTEL_CONFIRMED.find(s)?.groupValues?.get(1)
    }

    // Unique key per SMS: the code, else a hash
    fun key(sender: String, body: String): String = code(body) ?: ("h" + sha1(sender.lowercase() + "|" + clean(body)).take(20))

    // First Ksh figure after the code
    fun amount(body: String): Double? {
        val s = clean(body)
        val c = code(s)
        val from = if (c != null) s.indexOf(c) + c.length else 0
        return KSH.find(s, from)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    }

    fun direction(body: String): String {
        val s = clean(body)
        return when {
            SKIP.containsMatchIn(s) -> "none"
            MONEY_IN.containsMatchIn(s) -> "in"
            MONEY_OUT.containsMatchIn(s) -> "out"
            else -> "none"
        }
    }

    fun kind(body: String): String? {
        val s = body.lowercase()
        return when {
            "for account" in s -> "paybill"
            "paid to" in s -> "till"
            "airtime" in s || "bundle" in s -> "airtime"
            // Pochi (no number) orders like a till
            "sent to" in s -> if (PHONE.containsMatchIn(s)) "person" else "till"
            else -> null
        }
    }

    fun formatKsh(amount: Double?): String {
        if (amount == null) return "M-PESA"
        val whole = amount % 1.0 == 0.0
        return if (whole) "Ksh%,d".format(amount.toLong()) else "Ksh%,.2f".format(amount)
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
