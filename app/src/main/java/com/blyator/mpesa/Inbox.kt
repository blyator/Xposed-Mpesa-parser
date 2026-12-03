package com.blyator.mpesa

import android.content.Context
import android.provider.Telephony

// Queues wallet texts already in the SMS inbox
object Inbox {

    fun queueAll(ctx: Context) {
        val cols = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        ctx.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, cols, null, null, "${Telephony.Sms.DATE} ASC")?.use { c ->
            while (c.moveToNext()) {
                val sender = c.getString(0) ?: continue
                if (!SmsText.isWatchedSender(sender)) continue
                val body = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                Outbox.ingest(ctx, body, sender, c.getLong(2))
            }
        }
    }
}
