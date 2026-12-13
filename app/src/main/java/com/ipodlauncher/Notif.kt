package com.ipodlauncher

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.Notification
import android.app.RemoteInput
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

class NotifAction(val title: String, val pi: PendingIntent?, val remote: RemoteInput?)

data class NotifItem(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long,
    val intent: PendingIntent?,
    val clearable: Boolean,
    val actions: List<NotifAction> = emptyList()
)

/** Gửi PendingIntent từ launcher (Android 14+ cần cho phép rõ ràng việc mở Activity). */
fun sendPending(ctx: Context, pi: PendingIntent?, fill: Intent? = null) {
    if (pi == null) return
    try {
        val opts = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 34) {
            opts.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }
        pi.send(ctx, 0, fill, null, null, null, opts.toBundle())
    } catch (e: Exception) {
        try {
            pi.send()
        } catch (_: Exception) {
        }
    }
}

/** Trả lời nhanh ngay trong launcher (RemoteInput của thông báo). */
fun sendReply(ctx: Context, a: NotifAction, text: String) {
    val ri = a.remote ?: return
    if (text.isBlank()) return
    val intent = Intent()
    val b = Bundle()
    b.putCharSequence(ri.resultKey, text)
    RemoteInput.addResultsToIntent(arrayOf(ri), intent, b)
    sendPending(ctx, a.pi, intent)
}

object NotifStore {
    var byPkg by mutableStateOf<Map<String, List<NotifItem>>>(emptyMap())
        private set

    /** Khoá (sbn.key) của các thông báo đã ghim; lưu bền trong prefs "launcher". */
    var pinned by mutableStateOf<Set<String>>(emptySet())
        private set

    private var sp: SharedPreferences? = null

    fun initPins(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        sp = p
        pinned = (p.getString("pinned_notifs", "") ?: "").split("\n").filter { it.isNotBlank() }.toSet()
    }

    private fun savePins() {
        sp?.edit()?.putString("pinned_notifs", pinned.joinToString("\n"))?.apply()
    }

    fun isPinned(key: String): Boolean = pinned.contains(key)

    fun togglePin(key: String) {
        pinned = if (pinned.contains(key)) pinned - key else pinned + key
        savePins()
    }

    /** Bỏ ghim của những thông báo không còn tồn tại. */
    fun prune(active: Set<String>) {
        if (pinned.isEmpty()) return
        val keep = pinned.filter { active.contains(it) }.toSet()
        if (keep.size != pinned.size) {
            pinned = keep
            savePins()
        }
    }

    fun set(m: Map<String, List<NotifItem>>) {
        byPkg = m
    }

    /** Danh sách theo app, thông báo đã ghim luôn nằm trên cùng (giữ nguyên thứ tự thời gian trong mỗi nhóm). */
    fun sorted(): Map<String, List<NotifItem>> {
        val pins = pinned
        val m = byPkg
        if (pins.isEmpty()) return m
        return m.mapValues { (_, l) ->
            if (l.any { pins.contains(it.key) }) l.filter { pins.contains(it.key) } + l.filter { !pins.contains(it.key) } else l
        }
    }

    /** Tắt 1 thông báo (bỏ qua nếu đã ghim hoặc không tắt được). */
    fun dismiss(n: NotifItem): Boolean {
        if (!n.clearable || pinned.contains(n.key)) return false
        NotifService.cancel(n.key)
        return true
    }

    /** Tắt mọi thông báo đang hiện trong launcher, trừ thông báo đã ghim. */
    fun dismissAll() {
        for (l in byPkg.values) for (n in l) dismiss(n)
    }
}

class NotifService : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
        Handler(Looper.getMainLooper()).post { NotifStore.initPins(applicationContext) }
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
            val acts = (n.actions ?: emptyArray()).take(3).mapNotNull { a ->
                val t = a.title?.toString()
                if (t.isNullOrBlank()) null
                else NotifAction(t, a.actionIntent, a.remoteInputs?.firstOrNull { ri -> ri.allowFreeFormInput })
            }
            map.getOrPut(sbn.packageName + "|" + uidOf(this, sbn.user)) { mutableListOf() }.add(
                NotifItem(
                    sbn.key, sbn.packageName, title, text, sbn.postTime,
                    n.contentIntent, sbn.isClearable, acts
                )
            )
        }
        for (l in map.values) l.sortByDescending { it.time }
        val activeKeys = list.map { it.key }.toSet()
        Handler(Looper.getMainLooper()).post {
            NotifStore.initPins(applicationContext)
            NotifStore.set(map)
            NotifStore.prune(activeKeys)
        }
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
