package com.blyator.mpesa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

// Woken by the host for money out; builds the notification from the cached model
class ShowCategoryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            if (intent.action != Cat.ACTION_SHOW) return
            val raw = intent.getStringExtra(Cat.EX_RAW) ?: return
            val sender = intent.getStringExtra(Cat.EX_SENDER).orEmpty()
            if (!SmsText.isWatchedSender(sender) || SmsText.direction(raw) != "out") return
            NotificationHelper.showSpend(context.applicationContext, raw, sender)
        } catch (t: Throwable) {
            Log.e(OutboxWorker.TAG, "show failed: ${t.message}")
        }
    }
}
