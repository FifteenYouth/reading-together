package com.readingtogether.reader.updates

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Enabled in the opt-in preview manifest only. No activity is launched by a receiver. */
class PreviewInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PreviewUpdater.get(context.applicationContext).handleInstallStatus(intent)
    }
}
