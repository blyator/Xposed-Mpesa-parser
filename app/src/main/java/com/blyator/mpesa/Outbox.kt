package com.blyator.mpesa

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

// File-backed queue of server calls; WorkManager delivers each one
object Outbox {

    const val PATH_INGEST = "/api/ingest"
    const val PATH_CATEGORY = "/api/ingest/category"
    private const val MODEL_WORK = "model-refresh"
    private const val MODEL_PERIODIC = "model-periodic"

    private val NET = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun dir(ctx: Context): File = File(ctx.filesDir, "outbox").apply { mkdirs() }

    fun file(ctx: Context, name: String): File = File(dir(ctx), "$name.json")

    fun ingest(ctx: Context, raw: String, sender: String, timestamp: Long) {
        val body = JSONObject().put("rawMessage", raw).put("sender", sender).put("timestamp", timestamp)
        add(ctx, "post-" + safe(SmsText.key(sender, raw)), PATH_INGEST, body.toString(), ExistingWorkPolicy.KEEP)
    }

    // raw + sender ride along so a rejected pick can be asked again
    fun pick(ctx: Context, txnId: String, category: String, raw: String?, sender: String?) {
        val body = JSONObject().put("txnId", txnId).put("category", category)
        val extra = JSONObject().putOpt("raw", raw).putOpt("sender", sender)
        add(ctx, "pick-" + safe(txnId), PATH_CATEGORY, body.toString(), ExistingWorkPolicy.REPLACE, extra)
    }

    fun count(ctx: Context): Int = dir(ctx).listFiles { f -> f.name.endsWith(".json") }?.size ?: 0

    // Resend everything queued and refresh the model
    fun resendAll(ctx: Context) {
        dir(ctx).listFiles { f -> f.name.endsWith(".json") }?.forEach { enqueue(ctx, it.name.removeSuffix(".json"), ExistingWorkPolicy.REPLACE) }
        refreshModel(ctx)
    }

    fun refreshModel(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<ModelWorker>().setConstraints(NET)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(MODEL_WORK, ExistingWorkPolicy.REPLACE, req)
    }

    fun schedulePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<ModelWorker>(6, TimeUnit.HOURS).setConstraints(NET).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(MODEL_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun add(ctx: Context, name: String, path: String, body: String, policy: ExistingWorkPolicy, extra: JSONObject = JSONObject()) {
        val f = file(ctx, name)
        if (policy == ExistingWorkPolicy.KEEP && f.exists()) return
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(extra.put("path", path).put("body", body).toString())
        tmp.renameTo(f)
        enqueue(ctx, name, policy)
    }

    private fun enqueue(ctx: Context, name: String, policy: ExistingWorkPolicy) {
        val req = OneTimeWorkRequestBuilder<OutboxWorker>()
            .setInputData(workDataOf(OutboxWorker.NAME to name))
            .setConstraints(NET)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(OutboxWorker.TAG)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(name, policy, req)
    }

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60)

    // Last server answers per txn, newest last
    fun saveSuggestion(ctx: Context, key: String, reply: String?) {
        val r = runCatching { JSONObject(reply ?: return) }.getOrNull() ?: return
        val f = File(ctx.filesDir, "suggestions.json")
        val all = runCatching { JSONObject(f.readText()) }.getOrElse { JSONObject() }
        all.remove(key)
        all.put(key, JSONObject().put("id", r.opt("id")).put("suggested", r.opt("suggested")).put("suggestedBy", r.opt("suggestedBy")))
        val keys = all.keys().asSequence().toList()
        keys.take((keys.size - 200).coerceAtLeast(0)).forEach { all.remove(it) }
        f.writeText(all.toString())
    }
}
