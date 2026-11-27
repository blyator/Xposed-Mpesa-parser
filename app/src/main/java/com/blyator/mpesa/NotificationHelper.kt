package com.blyator.mpesa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo

/**
 * Spend notifications, built offline from the cached model. A custom view
 * because standard notifications cap at 3 action buttons.
 */
object NotificationHelper {

    private val SLOTS = intArrayOf(R.id.btn_0, R.id.btn_1, R.id.btn_2, R.id.btn_3)
    private const val KEY_NOTIF_ID = 4710
    private const val SYNC_NOTIF_ID = 4711
    private const val SYNC_CHANNEL = "mpesa_fgs"

    // again: a pick was refused, so always offer buttons
    fun showSpend(ctx: Context, raw: String, sender: String, again: Boolean = false) {
        val model = ModelStore.load(ctx)
        val d = model.decide(raw).let { if (again) it.copy(category = null, by = null) else it }
        val code = SmsText.code(raw)
        val notifId = Cat.notifId(SmsText.key(sender, raw))
        val label = "${SmsText.formatKsh(SmsText.amount(raw))} · ${displayName(raw, sender, d.counterparty)}"

        if (d.by == "rule" || code == null) {
            val title = if (d.by == "rule" && d.category != null) "✓ $label → ${d.category.name}" else label
            notify(ctx, notifId, base(ctx, title).setContentIntent(openWeb(ctx, notifId)).setAutoCancel(true).build())
            return
        }

        val title = when {
            again -> "Category removed — pick again · $label"
            d.by == "people" && d.category != null -> "✓ $label → ${d.category.name} (auto)"
            else -> label
        }
        val rv = RemoteViews(ctx.packageName, R.layout.notification_categories)
        rv.setTextViewText(R.id.notif_title, title)
        SLOTS.forEachIndexed { i, id ->
            val c = d.buttons.getOrNull(i)
            when {
                i < CatModel.BUTTONS && c != null -> {
                    rv.setViewVisibility(id, View.VISIBLE)
                    rv.setTextViewText(id, if (c == d.category) "✓ ${c.shortLabel}" else c.shortLabel)
                    rv.setOnClickPendingIntent(id, pickIntent(ctx, code, c.name, label, notifId, i, raw, sender))
                }
                i == CatModel.BUTTONS -> {
                    rv.setViewVisibility(id, View.VISIBLE)
                    rv.setTextViewText(id, "More…")
                    rv.setOnClickPendingIntent(id, moreIntent(ctx, code, label, notifId, raw, sender))
                }
                else -> rv.setViewVisibility(id, View.GONE)
            }
        }
        val n = base(ctx, title)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomBigContentView(rv)
            .setAutoCancel(true)
            .build()
        notify(ctx, notifId, n)
    }

    // Replace with a short confirmation, then let it time out
    fun picked(ctx: Context, txnId: String, category: String, label: String, notifId: Int, raw: String?, sender: String?) {
        Outbox.pick(ctx, txnId, category, raw, sender)
        val title = if (label.isBlank()) "✓ $category" else "✓ $label → $category"
        notify(ctx, notifId, base(ctx, title).setTimeoutAfter(3000).setAutoCancel(true).build())
    }

    fun keyRejected(ctx: Context) {
        if (!Settings(ctx).claimKeyRejectedNotice()) return
        val open = PendingIntent.getActivity(
            ctx, KEY_NOTIF_ID, Intent(ctx, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        notify(ctx, KEY_NOTIF_ID, base(ctx, "Ingest key rejected").setContentText("Open MPESA Tracker to update the key")
            .setContentIntent(open).setAutoCancel(true).build())
    }

    fun syncForeground(ctx: Context): ForegroundInfo {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(SYNC_CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(SYNC_CHANNEL, "Saving", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null); enableVibration(false); setShowBadge(false)
            })
        }
        val n = NotificationCompat.Builder(ctx, SYNC_CHANNEL).setSmallIcon(R.drawable.ic_stat_mpesa)
            .setContentTitle("Syncing…").setSilent(true).setOngoing(true).build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ForegroundInfo(SYNC_NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(SYNC_NOTIF_ID, n)
    }

    private fun displayName(raw: String, sender: String, cp: String?): String {
        val text = SmsText.clean(raw)
        if (cp != null) {
            val i = text.indexOf(cp, ignoreCase = true)
            if (i >= 0) return text.substring(i, i + cp.length)
        }
        return MPesaParser.parse(raw, sender, 0L).name ?: "M-PESA"
    }

    private fun base(ctx: Context, title: String): NotificationCompat.Builder {
        ensureChannel(ctx)
        return NotificationCompat.Builder(ctx, Cat.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mpesa)
            .setContentTitle(title)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(true)
    }

    private fun notify(ctx: Context, id: Int, n: Notification) {
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    private fun openWeb(ctx: Context, notifId: Int): PendingIntent {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse("${BuildConfig.SERVER_URL}/transactions")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(ctx, notifId, view, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun pickIntent(ctx: Context, txnId: String, category: String, label: String, notifId: Int, slot: Int, raw: String, sender: String): PendingIntent {
        val intent = Intent(Cat.ACTION_PICK).setClass(ctx, CategoryActionReceiver::class.java)
            .putExtra(Cat.EX_TXN, txnId)
            .putExtra(Cat.EX_CATEGORY, category)
            .putExtra(Cat.EX_LABEL, label)
            .putExtra(Cat.EX_NOTIF_ID, notifId)
            .putExtra(Cat.EX_RAW, raw)
            .putExtra(Cat.EX_SENDER, sender)
        return PendingIntent.getBroadcast(ctx, notifId * 31 + slot, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun moreIntent(ctx: Context, txnId: String, label: String, notifId: Int, raw: String, sender: String): PendingIntent {
        val intent = Intent(ctx, PickerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(Cat.EX_TXN, txnId)
            .putExtra(Cat.EX_LABEL, label)
            .putExtra(Cat.EX_NOTIF_ID, notifId)
            .putExtra(Cat.EX_RAW, raw)
            .putExtra(Cat.EX_SENDER, sender)
        return PendingIntent.getActivity(ctx, notifId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(Cat.CHANNEL_ID) != null) return
        nm.createNotificationChannel(NotificationChannel(Cat.CHANNEL_ID, Cat.CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "M-PESA transaction categorization"
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
        })
    }
}
