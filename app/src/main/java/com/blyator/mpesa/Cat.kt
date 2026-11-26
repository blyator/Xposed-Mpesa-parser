package com.blyator.mpesa

/**
 * The SMS hook runs inside the host app, so it only sends broadcasts. Our app
 * posts and cancels the notifications and does all network calls.
 */
object Cat {
    const val PKG = "com.blyator.mpesa"

    const val ACTION_SHOW = "com.blyator.mpesa.action.SHOW_CATEGORIES"
    const val ACTION_PICK = "com.blyator.mpesa.action.PICK_CATEGORY"
    const val ACTION_QUEUE_TXN = "com.blyator.mpesa.action.QUEUE_TXN"

    const val EX_RAW = "rawMessage"
    const val EX_SENDER = "sender"
    const val EX_TS = "timestamp"
    const val EX_DIRECTION = "direction"
    const val EX_TXN = "txnId"
    const val EX_CATEGORY = "category"
    const val EX_LABEL = "label"
    const val EX_NOTIF_ID = "notifId"

    // Importance is locked at creation; DEFAULT keeps the status-bar icon
    const val CHANNEL_ID = "mpesa_notifications_bar"
    const val CHANNEL_NAME = "M-PESA transactions"

    fun notifId(key: String): Int = key.hashCode()
}
