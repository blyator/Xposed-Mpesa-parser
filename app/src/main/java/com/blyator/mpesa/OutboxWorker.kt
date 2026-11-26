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

        return when {
            reply.code in 200..299 -> {
                if (item.getString("path") == Outbox.PATH_INGEST) Outbox.saveSuggestion(applicationContext, name.removePrefix("post-"), reply.body)
                done(f, text)
                Outbox.refreshModel(applicationContext)
                Result.success()
            }
            reply.code == 401 -> {
                NotificationHelper.keyRejected(applicationContext)
                Result.failure()
            }
            reply.code == 408 || reply.code == 429 || reply.code >= 500 -> Result.retry()
            else -> {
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
