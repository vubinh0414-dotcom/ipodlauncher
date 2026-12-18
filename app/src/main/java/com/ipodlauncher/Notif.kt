package com.ipodlauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject

class NotifAction(val title: String, val pi: PendingIntent?, val remote: RemoteInput?)

data class NotifItem(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long,
    val intent: PendingIntent?,
    val clearable: Boolean,
    val actions: List<NotifAction> = emptyList(),
    /** Toàn bộ tin nhắn của cuộc hội thoại (MessagingStyle / InboxStyle), cũ -> mới. Rỗng nếu thông báo thường. */
    val lines: List<String> = emptyList(),
    /** Thông báo của trình phát media (MediaStyle): launcher hiện bubble đang phát thay vì số. */
    val isMedia: Boolean = false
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

/** Chế độ iPod: mở thông báo thành cửa sổ nổi vừa khung Apps (không có PendingIntent thì mở app của nó). */
fun openNotifWindowed(ctx: Context, n: NotifItem, app: AppInfo?, r: androidx.compose.ui.geometry.Rect) {
    val pi = n.intent
    if (pi == null) {
        if (app != null) launchAppWindowed(ctx, app, r) else openNotifItem(ctx, n)
        return
    }
    val bounds = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
    val send = {
        try {
            val opts = ActivityOptions.makeBasic()
            opts.setLaunchBounds(bounds)
            if (Build.VERSION.SDK_INT >= 34) {
                opts.setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            }
            val b = opts.toBundle() ?: android.os.Bundle()
            b.putInt("android.activity.windowingMode", 5) // freeform
            pi.send(ctx, 0, null, null, null, null, b)
        } catch (e: Exception) {
            sendPending(ctx, pi)
        }
    }
    if (app != null) PopupCtl.onLaunched(app, bounds) { send() }
    send()
}

/** Mở thông báo; bản khôi phục từ đĩa không còn PendingIntent nên mở app của nó. */
fun openNotifItem(ctx: Context, n: NotifItem) {
    if (n.intent != null) {
        sendPending(ctx, n.intent)
        return
    }
    try {
        val li = ctx.packageManager.getLaunchIntentForPackage(n.pkg) ?: return
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(li)
    } catch (_: Exception) {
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

    /** Bản sao của thông báo đã ghim (khoá -> nhóm app + nội dung): giữ lại khi hệ thống đã gạt / app đã xoá nó. */
    private val retained = HashMap<String, Pair<String, NotifItem>>()
    private var lastActive: Set<String> = emptySet()

    fun initPins(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        sp = p
        pinned = (p.getString("pinned_notifs", "") ?: "").split("\n").filter { it.isNotBlank() }.toSet()
        // khôi phục nội dung thông báo ghim đã lưu (mất PendingIntent nên chỉ mở được app)
        try {
            val arr = JSONArray(p.getString("pinned_data", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val k = o.getString("key")
                if (!pinned.contains(k)) continue
                val la = o.optJSONArray("lines")
                val lines = if (la == null) emptyList() else (0 until la.length()).map { la.optString(it) }
                retained[k] = o.getString("gk") to NotifItem(
                    k, o.getString("pkg"), o.optString("title"), o.optString("text"),
                    o.optLong("time"), null, o.optBoolean("clearable", true),
                    emptyList(), lines
                )
            }
            savedData = p.getString("pinned_data", "[]") ?: "[]"
        } catch (_: Exception) {
        }
        if (retained.isNotEmpty()) {
            val m = HashMap<String, List<NotifItem>>(byPkg)
            for ((k, v) in retained) {
                if (m[v.first]?.any { it.key == k } == true) continue
                m[v.first] = ((m[v.first] ?: emptyList()) + v.second).sortedByDescending { it.time }
            }
            byPkg = m
        }
    }

    private var savedData = "[]"

    private fun savePins() {
        sp?.edit()?.putString("pinned_notifs", pinned.joinToString("\n"))?.apply()
        saveData()
    }

    private fun saveData() {
        val arr = JSONArray()
        for ((k, v) in retained) {
            if (!pinned.contains(k)) continue
            val n = v.second
            arr.put(
                JSONObject().put("key", k).put("gk", v.first).put("pkg", n.pkg)
                    .put("title", n.title).put("text", n.text).put("time", n.time)
                    .put("clearable", n.clearable)
                    .put("lines", JSONArray(n.lines))
            )
        }
        val str = arr.toString()
        if (str != savedData) {
            savedData = str
            sp?.edit()?.putString("pinned_data", str)?.apply()
        }
    }

    fun isPinned(key: String): Boolean = pinned.contains(key)

    fun togglePin(key: String) {
        if (pinned.contains(key)) {
            pinned = pinned - key
            dropGhost(key)
        } else {
            pinned = pinned + key
            for ((gk, l) in byPkg) l.firstOrNull { it.key == key }?.let { retained[key] = gk to it }
        }
        savePins()
    }

    /** Bỏ bản sao giữ lại của thông báo (nếu hệ thống không còn thông báo đó thì cũng gỡ khỏi danh sách). */
    private fun dropGhost(key: String) {
        retained.remove(key)
        if (!lastActive.contains(key)) {
            byPkg = byPkg.mapValues { (_, l) -> l.filter { it.key != key } }.filter { it.value.isNotEmpty() }
        }
    }

    /**
     * Nhận danh sách thông báo đang hoạt động của hệ thống rồi trộn thêm các thông báo đã ghim mà hệ thống
     * đã mất (gạt khỏi thanh thông báo, app tự xoá...), để thông báo ghim vẫn nằm trong launcher.
     */
    fun apply(active: Map<String, List<NotifItem>>, activeKeys: Set<String>) {
        lastActive = activeKeys
        val pins = pinned
        for ((gk, l) in active) for (n in l) if (pins.contains(n.key)) retained[n.key] = gk to n
        retained.keys.retainAll(pins)
        val out = HashMap<String, List<NotifItem>>(active)
        for ((k, v) in retained) {
            if (activeKeys.contains(k)) continue
            val (gk, n) = v
            out[gk] = ((out[gk] ?: emptyList()) + n).sortedByDescending { it.time }
        }
        byPkg = out
        // chỉ bỏ ghim khi cả hệ thống lẫn bản sao đều không còn
        val keep = pins.filter { activeKeys.contains(it) || retained.containsKey(it) }.toSet()
        if (keep.size != pins.size) {
            pinned = keep
            savePins()
        } else {
            saveData()
        }
    }

    /** Nút ✕: bỏ ghim (nếu có), xoá bản sao và tắt thông báo ở hệ thống. */
    fun remove(n: NotifItem) {
        if (pinned.contains(n.key)) {
            pinned = pinned - n.key
            savePins()
        }
        dropGhost(n.key)
        NotifService.cancel(n.key)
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

/**
 * Lấy mọi tin nhắn có trong thông báo, giống khi bấm mở rộng trên thanh thông báo hệ thống:
 * chat (MessagingStyle: Messenger, Zalo, Telegram...) -> từng tin; InboxStyle -> từng dòng.
 * EXTRA_TEXT chỉ chứa tin cuối nên trước đây launcher chỉ thấy 1 tin.
 */
private fun extractLines(ctx: Context, sbn: StatusBarNotification, n: Notification, title: String, text: String): List<String> {
    try {
        val ms = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (ms != null) {
            val group = ms.isGroupConversation
            val out = ArrayList<String>()
            for (m in ms.historicMessages + ms.messages) {
                val t = m.text?.toString()?.trim().orEmpty()
                if (t.isEmpty()) continue
                val p = m.person
                val who = p?.name?.toString()?.trim().orEmpty()
                val label = when {
                    p == null -> "Bạn" // người gửi rỗng = chính mình
                    who.isEmpty() -> ""
                    group || !who.equals(title.trim(), ignoreCase = true) -> who
                    else -> ""
                }
                out.add(if (label.isEmpty()) t else "$label: $t")
            }
            if (out.isNotEmpty()) return out.takeLast(MAX_LINES)
        }
    } catch (_: Throwable) {
    }
    try {
        val arr = n.extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (arr != null) {
            val out = arr.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            if (out.isNotEmpty()) return out.takeLast(MAX_LINES)
        }
    } catch (_: Throwable) {
    }
    // Thông báo tự vẽ giao diện (RemoteViews) hoặc giấu nội dung ngoài các trường chuẩn (vd FilterBox của Samsung)
    return extractHidden(ctx, sbn, n, title, text)
}

/**
 * Nội dung "ẩn" mà EXTRA_TITLE / EXTRA_TEXT không chứa:
 * 1) chữ nằm trong layout tuỳ biến (bigContentView / headsUpContentView / contentView) -> dựng lại RemoteViews rồi gom mọi TextView;
 * 2) các trường chữ phụ (subText, summaryText, infoText).
 * Chỉ dùng khi thông báo không có danh sách tin chuẩn.
 */
private fun extractHidden(ctx: Context, sbn: StatusBarNotification, n: Notification, title: String, text: String): List<String> {
    val out = LinkedHashSet<String>()
    val skip = HashSet<String>()
    skip.add(title.trim())
    skip.add(text.trim())
    try {
        val pm = ctx.packageManager
        skip.add(pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString().trim())
    } catch (_: Throwable) {
    }
    fun add(raw: CharSequence?) {
        val t = raw?.toString()?.trim().orEmpty()
        if (t.length < 2 || t in skip) return
        if (t.length <= 8 && t.any { it.isDigit() } && t.all { it.isDigit() || it in ":.APMapm SCH" }) return // giờ giấc
        out.add(t)
    }
    @Suppress("DEPRECATION")
    val views = listOfNotNull(n.bigContentView, n.headsUpContentView, n.contentView)
    for (rv in views) {
        try {
            val v = rv.apply(ctx, android.widget.FrameLayout(ctx))
            fun walk(x: android.view.View) {
                if (x is android.widget.TextView) add(x.text)
                if (x is android.view.ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
            }
            walk(v)
        } catch (_: Throwable) {
        }
    }
    val ex = n.extras
    if (ex != null) {
        for (k in listOf(Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_INFO_TEXT)) {
            try {
                add(ex.getCharSequence(k))
            } catch (_: Throwable) {
            }
        }
    }
    return out.toList().takeLast(MAX_LINES)
}

private const val MAX_LINES = 15

class NotifService : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
        Handler(Looper.getMainLooper()).post { NotifStore.initPins(applicationContext) }
        HistoryStore.purge(applicationContext)
        refresh()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        Handler(Looper.getMainLooper()).post { NotifStore.apply(emptyMap(), emptySet()) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) HistoryStore.record(applicationContext, sbn)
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
            val ex = n.extras
            val isMedia = (ex?.getString(Notification.EXTRA_TEMPLATE) ?: "").endsWith("MediaStyle") ||
                ex?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
            if (sbn.isOngoing && !isMedia) continue
            val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
            if (title.isBlank() && text.isBlank()) continue
            val acts = (n.actions ?: emptyArray()).take(3).mapNotNull { a ->
                val t = a.title?.toString()
                if (t.isNullOrBlank()) null
                else NotifAction(t, a.actionIntent, a.remoteInputs?.firstOrNull { ri -> ri.allowFreeFormInput })
            }
            val lines = extractLines(this, sbn, n, title, text)
            map.getOrPut(sbn.packageName + "|" + uidOf(this, sbn.user)) { mutableListOf() }.add(
                NotifItem(
                    sbn.key, sbn.packageName, title, text, sbn.postTime,
                    n.contentIntent, sbn.isClearable, acts, lines, isMedia
                )
            )
        }
        for (l in map.values) l.sortByDescending { it.time }
        val activeKeys = list.map { it.key }.toSet()
        Handler(Looper.getMainLooper()).post {
            NotifStore.initPins(applicationContext)
            NotifStore.apply(map, activeKeys)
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
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var scroller: PopupScroller? = null
    private var closePkg = ""
    private var closeTries = 0
    private var closeTapped = false

    override fun onServiceConnected() {
        instance = this
        scroller = PopupScroller(this, handler)
    }

    /** Vị trí cửa sổ của app [pkg] (null = không còn). */
    fun popupBounds(pkg: String): android.graphics.Rect? {
        val w = findPopupWindow(this, pkg) ?: return null
        val r = android.graphics.Rect()
        w.getBoundsInScreen(r)
        return r
    }

    /** Kéo cửa sổ nổi (nắm thanh quai ở mép trên) từ vị trí [b] về vị trí [t]. */
    fun movePopup(b: android.graphics.Rect, t: android.graphics.Rect) {
        val dm = resources.displayMetrics
        val sx = b.exactCenterX()
        val sy = b.top + 8f * dm.density
        val ex = (sx + (t.left - b.left)).coerceIn(10f, dm.widthPixels - 10f)
        val ey = (sy + (t.top - b.top)).coerceIn(10f, dm.heightPixels - 10f)
        val p = android.graphics.Path()
        p.moveTo(sx, sy)
        p.lineTo(ex, ey)
        try {
            dispatchGesture(
                GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(p, 0L, 450L))
                    .build(),
                null, null
            )
        } catch (_: Throwable) {
        }
    }

    fun scrollPopup(b: android.graphics.Rect, dy: Float) {
        scroller?.add(dy, b)
    }

    private var topPkg = ""
    private var topTries = 0
    private var topBounds = android.graphics.Rect()

    /**
     * Cuộn nội dung cửa sổ nổi lên đầu: tìm vùng cuộn dọc lớn nhất có thể cuộn lên rồi cuộn lặp lại tới khi hết;
     * app không cho Trợ năng cuộn thì vuốt nhanh nhiều lần.
     */
    fun scrollPopupToTop(pkg: String, b: android.graphics.Rect) {
        topPkg = pkg
        topTries = 0
        topBounds = android.graphics.Rect(b)
        handler.removeCallbacks(topStep)
        handler.post(topStep)
    }

    private class ScrollScan {
        var upNode: android.view.accessibility.AccessibilityNodeInfo? = null
        var upArea = 0
        var any = false
        var count = 0
    }

    private fun scanScrollable(n: android.view.accessibility.AccessibilityNodeInfo?, s: ScrollScan, depth: Int) {
        if (n == null || s.count > 600 || depth > 30) return
        s.count++
        if (n.isScrollable) {
            s.any = true
            val up = android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id
            if (n.actionList.any { it.id == up }) {
                val r = android.graphics.Rect()
                n.getBoundsInScreen(r)
                val a = r.width() * r.height()
                if (a > s.upArea) {
                    s.upArea = a
                    s.upNode = n
                }
            }
        }
        for (i in 0 until n.childCount) scanScrollable(n.getChild(i), s, depth + 1)
    }

    private val topStep = object : Runnable {
        override fun run() {
            val w = findPopupWindow(this@LauncherAccessibility, topPkg) ?: return
            val root = w.root ?: return
            val s = ScrollScan()
            scanScrollable(root, s, 0)
            val node = s.upNode
            if (node != null) {
                node.performAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id)
                if (topTries++ < 80) handler.postDelayed(this, 140)
            } else if (!s.any && topTries == 0) {
                scroller?.flingToTop(topBounds)
            }
        }
    }

    /** Đóng cửa sổ nổi: chạm vào thanh quai ở mép trên để cửa sổ nhận focus, rồi bấm Back cho tới khi cửa sổ biến mất. */
    fun closePopup(pkg: String) {
        closePkg = pkg
        closeTries = 0
        closeTapped = false
        handler.removeCallbacks(closeStep)
        handler.post(closeStep)
    }

    private val closeStep = object : Runnable {
        override fun run() {
            val w = findPopupWindow(this@LauncherAccessibility, closePkg) ?: return
            if (closeTries >= 7) return
            if (!w.isActive && !closeTapped) {
                closeTapped = true
                val r = android.graphics.Rect()
                w.getBoundsInScreen(r)
                val p = android.graphics.Path()
                p.moveTo(r.exactCenterX(), r.top + 6f * resources.displayMetrics.density)
                try {
                    dispatchGesture(
                        GestureDescription.Builder()
                            .addStroke(GestureDescription.StrokeDescription(p, 0L, 40L))
                            .build(),
                        null, null
                    )
                } catch (_: Throwable) {
                }
                handler.postDelayed(this, 350)
                return
            }
            closeTries++
            performGlobalAction(GLOBAL_ACTION_BACK)
            handler.postDelayed(this, 500)
        }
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
