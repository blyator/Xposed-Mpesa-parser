package com.blyator.mpesa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

// Woken by the host for every wallet SMS; queues the raw text for the server
class QueueReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Cat.ACTION_QUEUE_TXN) return
        val raw = intent.getStringExtra(Cat.EX_RAW) ?: return
        val sender = intent.getStringExtra(Cat.EX_SENDER).orEmpty()
        if (!SmsText.isWatchedSender(sender)) return
        val ts = intent.getLongExtra(Cat.EX_TS, System.currentTimeMillis())
        try {
            Outbox.ingest(context.applicationContext, raw, sender, ts)
            Outbox.schedulePeriodic(context.applicationContext)
        } catch (t: Throwable) {
            Log.e(OutboxWorker.TAG, "queue failed: ${t.message}")
        }
    }
}
