package com.blyator.mpesa

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException

class ModelWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val s = Settings(applicationContext)
        if (!s.configured) return Result.success()
        val f = ModelStore.file(applicationContext)
        val reply = try {
            Api.get(BuildConfig.SERVER_URL, s.ingestKey, "/api/categories/model", ModelFetch.ifNoneMatch(s.modelEtag, f.exists()))
        } catch (e: IOException) {
            return Result.retry()
        } catch (e: IllegalArgumentException) {
            return Result.failure()
        }
        if (reply.code == 401) {
            NotificationHelper.keyRejected(applicationContext)
            return Result.failure()
        }
        val out = ModelFetch.outcome(reply.code, reply.body, reply.etag, s.modelEtag)
            ?: return if (reply.code >= 500 || reply.code == 429) Result.retry() else Result.failure()
        if (out.changed) ModelStore.save(applicationContext, out.json!!)
        s.modelEtag = out.etag
        return Result.success()
    }
}

object ModelStore {
    fun file(ctx: Context) = File(ctx.filesDir, "model.json")

    fun save(ctx: Context, json: String) {
        val f = file(ctx)
        val tmp = File(f.parentFile, "model.json.tmp")
        tmp.writeText(json)
        tmp.renameTo(f)
    }

    fun load(ctx: Context): CatModel =
        runCatching { CatModel.parse(file(ctx).readText()) }.getOrNull()?.takeIf { it.categories.isNotEmpty() } ?: CatModel.FALLBACK
}
