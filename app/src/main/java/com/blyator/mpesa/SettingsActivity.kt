package com.blyator.mpesa

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.io.IOException

class SettingsActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var form: View
    private lateinit var connected: View
    private lateinit var key: EditText
    private lateinit var save: Button
    private lateinit var result: TextView
    private lateinit var offline: TextView
    private lateinit var status: TextView
    private lateinit var sync: Button
    private lateinit var syncNote: TextView
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        settings = Settings(this)
        form = findViewById(R.id.form)
        connected = findViewById(R.id.connected)
        key = findViewById(R.id.ingest_key)
        save = findViewById(R.id.save)
        result = findViewById(R.id.result)
        offline = findViewById(R.id.offline)
        status = findViewById(R.id.status)
        findViewById<TextView>(R.id.host).text = Uri.parse(BuildConfig.SERVER_URL).host
        save.setOnClickListener { save() }
        findViewById<Button>(R.id.change_key).setOnClickListener { showForm("") }
        sync = findViewById(R.id.sync)
        syncNote = findViewById(R.id.sync_note)
        sync.setOnClickListener { sync() }

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Outbox.schedulePeriodic(applicationContext)
        Outbox.resendAll(applicationContext)

        if (settings.ingestKey.isEmpty()) showForm("") else {
            showConnected(online = true)
            quietCheck()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    // -1 when the server can't be reached
    private fun check(k: String, done: (Int) -> Unit) {
        Thread {
            val code = try {
                Api.get(BuildConfig.SERVER_URL, k, "/api/categories").code
            } catch (e: IOException) {
                -1
            }
            main.post { if (!isDestroyed) done(code) }
        }.start()
    }

    private fun quietCheck() = check(settings.ingestKey) { code ->
        when {
            code == 401 -> showForm("Key rejected — enter a new one")
            code in 200..299 -> showConnected(online = true)
            else -> showConnected(online = false)
        }
    }

    // A wrong key is never saved; an unreachable server still saves it
    private fun save() {
        val k = key.text.toString().trim()
        if (k.isEmpty()) return
        save.isEnabled = false
        result.text = "Checking…"
        check(k) { code ->
            save.isEnabled = true
            if (code == 401) {
                result.text = "Wrong key"
                return@check
            }
            settings.ingestKey = k
            key.text.clear()
            Outbox.resendAll(applicationContext)
            showConnected(online = code in 200..299)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == SMS_REQUEST && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) sync()
    }

    private fun sync() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_SMS), SMS_REQUEST)
            return
        }
        sync.isEnabled = false
        syncNote.text = "Syncing…"
        val ctx = applicationContext
        Thread {
            val ok = runCatching { Inbox.queueAll(ctx) }.isSuccess
            main.post {
                if (isDestroyed) return@post
                sync.isEnabled = true
                syncNote.text = if (ok) "Done" else "Couldn't read texts"
                refresh()
            }
        }.start()
    }

    private fun showForm(message: String) {
        connected.visibility = View.GONE
        form.visibility = View.VISIBLE
        result.text = message
        key.hint = "Paste key"
    }

    private fun showConnected(online: Boolean) {
        key.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(key.windowToken, 0)
        form.visibility = View.GONE
        connected.visibility = View.VISIBLE
        offline.visibility = if (online) View.GONE else View.VISIBLE
        refresh()
    }

    private fun refresh() {
        val n = Outbox.count(this)
        status.text = if (n > 0) "$n waiting to upload" else ""
        status.visibility = if (n > 0) View.VISIBLE else View.GONE
    }

    companion object {
        private const val SMS_REQUEST = 2
    }
}
