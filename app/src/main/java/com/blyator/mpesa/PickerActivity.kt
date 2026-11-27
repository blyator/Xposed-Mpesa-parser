package com.blyator.mpesa

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView

// "More…" from the notification: every category, ranked
class PickerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val txnId = intent.getStringExtra(Cat.EX_TXN) ?: return finish()
        val label = intent.getStringExtra(Cat.EX_LABEL).orEmpty()
        val notifId = intent.getIntExtra(Cat.EX_NOTIF_ID, Cat.notifId(txnId))
        val model = ModelStore.load(this)
        val raw = intent.getStringExtra(Cat.EX_RAW)
        val sender = intent.getStringExtra(Cat.EX_SENDER)
        val choices = raw?.let { model.decide(it).ordered } ?: model.outChoices()
        title = label.ifBlank { "Category" }
        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, choices.map { it.label })
        list.setOnItemClickListener { _, _, pos, _ ->
            NotificationHelper.picked(applicationContext, txnId, choices[pos].name, label, notifId, raw, sender)
            finish()
        }
        setContentView(list)
    }
}
