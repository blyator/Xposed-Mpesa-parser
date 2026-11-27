package com.blyator.mpesa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Category button taps from our own notification
class CategoryActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Cat.ACTION_PICK) return
        val txnId = intent.getStringExtra(Cat.EX_TXN) ?: return
        val category = intent.getStringExtra(Cat.EX_CATEGORY) ?: return
        NotificationHelper.picked(
            context.applicationContext, txnId, category,
            intent.getStringExtra(Cat.EX_LABEL).orEmpty(), intent.getIntExtra(Cat.EX_NOTIF_ID, Cat.notifId(txnId)),
            intent.getStringExtra(Cat.EX_RAW), intent.getStringExtra(Cat.EX_SENDER)
        )
    }
}
