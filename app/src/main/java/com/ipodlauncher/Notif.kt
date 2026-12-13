package com.ipodlauncher

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

data class NotifItem(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long,
    val intent: PendingIntent?,
    val clearable: Boolean
)

object NotifStore {
    var byPkg by mutableStateOf<Map<String, List<NotifItem>>>(emptyMap())
        private set

    fun set(m: Map<String, List<NotifItem>>) {
        byPkg = m
    }
}

class NotifService : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
        refresh()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        Handler(Looper.getMainLooper()).post { NotifStore.set(emptyMap()) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    private fun refresh() {
        val list = (try {
            activeNotifications
        } catch (e: Exception) {
            null
        }) ?: return
        val map = HashMap<String, MutableList<NotifItem>>()
        for (sbn in list) {
            val n = sbn.notification ?: continue
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
            if (sbn.isOngoing) continue
            val ex = n.extras
            val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
            if (title.isBlank() && text.isBlank()) continue
            map.getOrPut(sbn.packageName + "|" + uidOf(this, sbn.user)) { mutableListOf() }.add(
                NotifItem(sbn.key, sbn.packageName, title, text, sbn.postTime, n.contentIntent, sbn.isClearable)
            )
        }
        for (l in map.values) l.sortByDescending { it.time }
        Handler(Looper.getMainLooper()).post { NotifStore.set(map) }
    }

    companion object {
        var instance: NotifService? = null

        fun cancel(key: String) {
            try {
                instance?.cancelNotification(key)
            } catch (_: Exception) {
            }
        }
    }
}

class LauncherAccessibility : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    companion object {
        var instance: LauncherAccessibility? = null
    }
}

/** Kéo từ trên xuống: thử mở bảng thông báo bằng StatusBarManager, dự phòng bằng Trợ năng. */
fun openNotificationShade(ctx: Context) {
    try {
        val sbs = ctx.getSystemService("statusbar")
        if (sbs != null) {
            sbs.javaClass.getMethod("expandNotificationsPanel").invoke(sbs)
            return
        }
    } catch (_: Throwable) {
    }
    try {
        LauncherAccessibility.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
    } catch (_: Throwable) {
    }
}

fun isNotifAccessEnabled(ctx: Context): Boolean =
    try {
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    } catch (e: Exception) {
        false
    }

fun openSystemSettings(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}
