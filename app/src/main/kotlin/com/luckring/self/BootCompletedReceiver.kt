package com.luckring.self

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.luckring.self.service.RingKeepAliveService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores the foreground keep-alive service automatically after phone reboot or app update
 * when the user has enabled background keep-alive.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as? RingApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val enabled = app.container.userPreferences.keepAliveEnabled.first()
                if (enabled && RingKeepAliveService.hasBluetoothConnectPermission(context)) {
                    app.container.logStore.log("SVC", "boot/update ($action) -> restarting keep-alive service")
                    RingKeepAliveService.start(context)
                    app.container.ringRepository.autoConnectIfBound()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
