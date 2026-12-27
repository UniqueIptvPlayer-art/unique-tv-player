package com.jyan.nebulatv.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jyan.nebulatv.MainActivity
import com.jyan.nebulatv.appContainer

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") return
        val container = runCatching { context.appContainer }.getOrNull() ?: return
        if (!container.settings.current.openLastChannel) return
        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("open_last", true)
        }
        context.startActivity(launch)
    }
}
