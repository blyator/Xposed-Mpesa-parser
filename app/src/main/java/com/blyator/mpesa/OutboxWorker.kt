package com.blyator.mpesa

import android.content.Context
import android.util.Log
import androidx.work.ForegroundInfo
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.IOException

class OutboxWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val name = inputData.getString(NAME) ?: return Result.failure()
        val f = Outbox.file(applicationContext, name)
        val text = runCatching { f.readText() }.getOrNull() ?: return Result.success()
        val item = runCatching { JSONObject(text) }.getOrNull() ?: run { f.delete(); return Result.failure() }
        val s = Settings(applicationContext)
        if (!s.configured) return Result.failure()

        val reply = try {
            Api.post(BuildConfig.SERVER_URL, s.ingestKey, item.getString("path"), item.getString("body"))
        } catch (e: IOException) {
            return Result.retry()
        } catch (e: IllegalArgumentException) {
            return Result.failure()
        }

        val path = item.getString("path")
        return when (Delivery.decide(path, reply.code)) {
            Delivery.Action.DONE -> {
                if (path == Outbox.PATH_INGEST) Outbox.saveSuggestion(applicationContext, name.removePrefix("post-"), reply.body)
                done(f, text)
                Outbox.refreshModel(applicationContext)
                Result.success()
            }
            Delivery.Action.STOP -> {
                NotificationHelper.keyRejected(applicationContext)
                Result.failure()
            }
            Delivery.Action.RETRY -> Result.retry()
            Delivery.Action.ASK_AGAIN -> {
                done(f, text)
                ModelStore.fetch(applicationContext)
                val raw = item.optString("raw")
                if (raw.isNotEmpty()) NotificationHelper.showSpend(applicationContext, raw, item.optString("sender"), again = true)
                Result.failure()
            }
            Delivery.Action.DROP -> {
                Log.w(TAG, "$name dropped: http ${reply.code}")
                done(f, text)
                Result.failure()
            }
        }
    }

    // Keep a newer item written while this one was in flight
    private fun done(f: java.io.File, sent: String) {
        if (runCatching { f.readText() }.getOrNull() == sent) f.delete()
    }

    override fun getForegroundInfo(): ForegroundInfo = NotificationHelper.syncForeground(applicationContext)

    companion object {
        const val NAME = "name"
        const val TAG = "MPESA"
    }
}

// What to do with a server answer; pure so it can be unit tested
object Delivery {
    enum class Action { DONE, STOP, RETRY, ASK_AGAIN, DROP }

    fun decide(path: String, code: Int): Action = when {
        code in 200..299 -> Action.DONE
        code == 401 -> Action.STOP
        code == 408 || code == 429 || code >= 500 -> Action.RETRY
        code == 400 && path == Outbox.PATH_CATEGORY -> Action.ASK_AGAIN
        else -> Action.DROP
    }
}
