package com.readingtogether.reader.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/** Unknown or invalid platform readings are not reported as a fabricated 0%. */
internal fun batteryPercentFromIntent(intent: Intent?): Int? {
    if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (scale <= 0 || level !in 0..scale) return null
    return (100.0 * level / scale).roundToInt().coerceIn(0, 100)
}

/**
 * ACTION_BATTERY_CHANGED is a protected sticky system broadcast: no permission,
 * polling or network. Register only while a battery metadata slot is visible,
 * unregister on reader disposal, and expose State so only the overlay redraws.
 */
@Composable
internal fun rememberReaderBatteryPercent(enabled: Boolean): State<Int?> {
    val context = LocalContext.current.applicationContext
    val percent = remember(context, enabled) { mutableStateOf<Int?>(null) }
    DisposableEffect(context, enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    percent.value = batteryPercentFromIntent(intent)
                }
            }
            var registered = false
            try {
                val current = ContextCompat.registerReceiver(context, receiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
                registered = true
                percent.value = batteryPercentFromIntent(current)
            } catch (_: RuntimeException) {
                // Some restricted/constrained environments don't expose the
                // system reading; leave the slot unavailable, never crash.
                percent.value = null
            }
            onDispose {
                if (registered) {
                    try { context.unregisterReceiver(receiver) }
                    catch (_: IllegalArgumentException) { /* already detached */ }
                }
            }
        }
    }
    return percent
}
