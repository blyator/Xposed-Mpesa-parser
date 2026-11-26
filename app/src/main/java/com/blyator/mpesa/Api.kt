package com.blyator.mpesa

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

object Api {

    class Reply(val code: Int, val body: String?, val etag: String?)

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient()

    // Blocking; throws IOException when unreachable
    fun post(base: String, key: String, path: String, json: String): Reply =
        call(Request.Builder().url(base + path).header("X-Ingest-Key", key).post(json.toRequestBody(JSON)).build())

    fun get(base: String, key: String, path: String, ifNoneMatch: String? = null): Reply {
        val b = Request.Builder().url(base + path).header("X-Ingest-Key", key).get()
        if (ifNoneMatch != null) b.header("If-None-Match", ifNoneMatch)
        return call(b.build())
    }

    private fun call(req: Request): Reply = client.newCall(req).execute().use { r ->
        Reply(r.code, r.body?.string(), r.header("ETag"))
    }
}
