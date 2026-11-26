package com.blyator.mpesa

import android.content.Context
import android.content.SharedPreferences

// Module app only; never read in the host
class Settings(ctx: Context) {
    private val p: SharedPreferences = ctx.applicationContext.getSharedPreferences("ingest_settings", Context.MODE_PRIVATE)

    var ingestKey: String
        get() = p.getString("ingest_key", "").orEmpty()
        set(v) = p.edit().putString("ingest_key", v.trim()).putBoolean("key_rejected_shown", false).apply()

    val configured: Boolean get() = ingestKey.isNotBlank()

    var modelEtag: String?
        get() = p.getString("model_etag", null)
        set(v) = p.edit().putString("model_etag", v).apply()

    // True once per rejected key
    fun claimKeyRejectedNotice(): Boolean {
        if (p.getBoolean("key_rejected_shown", false)) return false
        p.edit().putBoolean("key_rejected_shown", true).apply()
        return true
    }
}
