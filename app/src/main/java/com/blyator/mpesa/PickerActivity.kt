package com.blyator.mpesa

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView

// "More…" from the notification: every category in the model
class PickerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val txnId = intent.getStringExtra(Cat.EX_TXN) ?: return finish()
        val label = intent.getStringExtra(Cat.EX_LABEL).orEmpty()
        val notifId = intent.getIntExtra(Cat.EX_NOTIF_ID, Cat.notifId(txnId))
        val choices = ModelStore.load(this).outChoices()
        title = label.ifBlank { "Category" }
        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, choices.map { it.label })
        list.setOnItemClickListener { _, _, pos, _ ->
            NotificationHelper.picked(applicationContext, txnId, choices[pos].name, label, notifId)
            finish()
        }
        setContentView(list)
    }
}
