package com.blyator.mpesa

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException

class ModelWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        if (!Settings(applicationContext).configured) return Result.success()
        val code = ModelStore.fetch(applicationContext)
        return when {
            code == 401 -> {
                NotificationHelper.keyRejected(applicationContext)
                Result.failure()
            }
            code in 200..299 || code == 304 -> Result.success()
            code == -1 || code >= 500 || code == 429 -> Result.retry()
            else -> Result.failure()
        }
    }
}

object ModelStore {
    fun file(ctx: Context) = File(ctx.filesDir, "model.json")

    // Conditional GET; returns the HTTP code, -1 when unreachable
    fun fetch(ctx: Context): Int {
        val s = Settings(ctx)
        val reply = try {
            Api.get(BuildConfig.SERVER_URL, s.ingestKey, "/api/categories/model", ModelFetch.ifNoneMatch(s.modelEtag, file(ctx).exists()))
        } catch (e: IOException) {
            return -1
        }
        val out = ModelFetch.outcome(reply.code, reply.body, reply.etag, s.modelEtag)
        if (out != null) {
            if (out.changed) save(ctx, out.json!!)
            s.modelEtag = out.etag
        }
        return reply.code
    }

    fun save(ctx: Context, json: String) {
        val f = file(ctx)
        val tmp = File(f.parentFile, "model.json.tmp")
        tmp.writeText(json)
        tmp.renameTo(f)
    }

    fun load(ctx: Context): CatModel =
        runCatching { CatModel.parse(file(ctx).readText()) }.getOrNull()?.takeIf { it.categories.isNotEmpty() } ?: CatModel.FALLBACK
}
