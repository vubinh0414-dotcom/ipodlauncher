package com.ipodlauncher

import android.app.Notification
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

/** 1 thông báo đã lưu trong lịch sử. skey = khoá thông báo của hệ thống (để nối với thông báo còn sống), nkey = khoá app (gói|profile). */
data class HistEntry(
    val id: Long,
    val skey: String,
    val nkey: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long
)

/** Dòng thông báo trong bảng Notification history: dòng đầu của mỗi nhóm kèm icon tròn + tên app + số lượng. */
class DHist(
    val app: AppInfo?,
    val e: HistEntry,
    /** Thông báo còn đang hiện ở hệ thống (có nút chức năng / PendingIntent), null nếu đã tắt. */
    val live: NotifItem?,
    val header: Boolean,
    val count: Int
) : DItem() {
    override val key: String = "h:" + e.id
    override val depth: Int = 0
    val actions: List<NotifAction>
        get() = live?.actions ?: emptyList()

    /** NotifItem dùng để mở thông báo (bản còn sống có PendingIntent; bản cũ chỉ mở app). */
    fun asNotif(): NotifItem = live ?: NotifItem(
        key = e.skey, pkg = e.pkg, title = e.title, text = e.text, time = e.time,
        intent = null, clearable = false
    )
}

/** Mốc "đã xem": thông báo đến sau mốc này hiện chấm xanh lá. Mốc cập nhật khi rời bảng Notifications (hoặc khi app dừng lúc đang ở bảng này). */
object HistSeen {
    /** Mốc đang dùng để hiện chấm (chỉ đổi lúc vào bảng, nên chấm không biến mất khi đang xem / đang lướt ra). */
    var ts by mutableLongStateOf(0L)
        private set
    private var pending = 0L
    private var inited = false

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        var v = sp(ctx).getLong("hist_seen", -1L)
        if (v < 0L) {
            v = System.currentTimeMillis()
            sp(ctx).edit().putLong("hist_seen", v).apply()
        }
        pending = v
        ts = v
    }

    fun enter() {
        ts = pending
    }

    fun leave(ctx: Context) {
        pending = System.currentTimeMillis()
        sp(ctx).edit().putLong("hist_seen", pending).apply()
    }
}

private const val HIST_GAP_MS = 30L * 60L * 1000L

/** Gom các thông báo liên tiếp của cùng 1 app (cách nhau tối đa 30 phút) thành 1 nhóm. [entries] sắp xếp mới -> cũ. */
fun buildHistDisplay(
    entries: List<HistEntry>,
    appOf: Map<String, AppInfo>,
    live: Map<String, NotifItem>
): List<DItem> {
    val out = ArrayList<DItem>(entries.size)
    val used = HashSet<String>()
    var i = 0
    while (i < entries.size) {
        var j = i + 1
        while (j < entries.size && entries[j].nkey == entries[i].nkey &&
            entries[j - 1].time - entries[j].time <= HIST_GAP_MS
        ) j++
        val count = j - i
        for (k in i until j) {
            val e = entries[k]
            // chỉ bản mới nhất của mỗi thông báo còn sống mới có nút chức năng
            val lv = if (used.add(e.skey)) live[e.skey] else null
            out.add(DHist(appOf[e.nkey], e, lv, k == i, count))
        }
        i = j
    }
    return out
}

private class HistoryDb(ctx: Context) : SQLiteOpenHelper(ctx, "notif_history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE h(id INTEGER PRIMARY KEY AUTOINCREMENT, skey TEXT, nkey TEXT, pkg TEXT, " +
                "title TEXT, text TEXT, time INTEGER)"
        )
        db.execSQL("CREATE INDEX ih_time ON h(time)")
        db.execSQL("CREATE INDEX ih_skey ON h(skey)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
}

object HistoryStore {
    /** Tăng mỗi khi lịch sử thay đổi để giao diện nạp lại. */
    var version by mutableIntStateOf(0)
        private set

    private var helper: HistoryDb? = null
    private val exec: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastPurge = 0L

    @Synchronized
    private fun db(ctx: Context): SQLiteDatabase {
        var h = helper
        if (h == null) {
            h = HistoryDb(ctx.applicationContext)
            helper = h
        }
        return h.writableDatabase
    }

    private fun bump() {
        main.post { version++ }
    }

    /** Số ngày lưu lịch sử (0 = vĩnh viễn). */
    fun days(ctx: Context): Int =
        ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("hist_days", 30)

    private fun purgeNow(ctx: Context) {
        val d = days(ctx)
        if (d <= 0) return
        try {
            db(ctx).execSQL(
                "DELETE FROM h WHERE time < ?",
                arrayOf<Any>(System.currentTimeMillis() - d * 86_400_000L)
            )
        } catch (_: Exception) {
        }
    }

    /** Dọn các thông báo quá hạn (gọi khi đổi số ngày lưu hoặc khởi động). */
    fun purge(ctx: Context) {
        val c = ctx.applicationContext
        exec.execute {
            purgeNow(c)
            bump()
        }
    }

    /** Lấy chữ của tin mới nhất: chat -> tin cuối (nhóm thì kèm tên người gửi); tin của chính mình thì bỏ qua (null). */
    private fun latestText(n: Notification, title: String): String? {
        try {
            val ms = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
            if (ms != null) {
                val m = ms.messages.lastOrNull()
                if (m != null) {
                    val p = m.person ?: return null
                    val t = m.text?.toString()?.trim().orEmpty()
                    if (t.isNotEmpty()) {
                        val who = p.name?.toString()?.trim().orEmpty()
                        val label = when {
                            who.isEmpty() -> ""
                            ms.isGroupConversation -> who
                            !who.equals(title.trim(), ignoreCase = true) -> who
                            else -> ""
                        }
                        return if (label.isEmpty()) t else "$label: $t"
                    }
                }
            }
        } catch (_: Throwable) {
        }
        val ex = n.extras
        val s = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        return s.trim().take(600)
    }

    /** Ghi lại 1 thông báo mới đến (gọi từ NotifService). */
    fun record(ctx: Context, sbn: StatusBarNotification) {
        try {
            val n = sbn.notification ?: return
            if (sbn.packageName == ctx.packageName) return
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            val ex = n.extras
            val isMedia = (ex?.getString(Notification.EXTRA_TEMPLATE) ?: "").endsWith("MediaStyle") ||
                ex?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
            if (isMedia || sbn.isOngoing) return
            val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
            val text = latestText(n, title) ?: return
            if (title.isBlank() && text.isBlank()) return
            val nkey = sbn.packageName + "|" + uidOf(ctx, sbn.user)
            val skey = sbn.key
            val pkg = sbn.packageName
            val time = sbn.postTime
            val c = ctx.applicationContext
            exec.execute { insert(c, skey, nkey, pkg, title, text, time) }
        } catch (_: Throwable) {
        }
    }

    private fun insert(ctx: Context, skey: String, nkey: String, pkg: String, title: String, text: String, time: Long) {
        try {
            val d = db(ctx)
            d.rawQuery("SELECT title,text,time FROM h WHERE skey=? ORDER BY id DESC LIMIT 1", arrayOf(skey)).use { c ->
                if (c.moveToFirst() && c.getString(0) == title && c.getString(1) == text &&
                    abs(time - c.getLong(2)) < 15_000L
                ) return
            }
            d.execSQL(
                "INSERT INTO h(skey,nkey,pkg,title,text,time) VALUES(?,?,?,?,?,?)",
                arrayOf<Any>(skey, nkey, pkg, title, text, time)
            )
            val now = System.currentTimeMillis()
            if (now - lastPurge > 6L * 3_600_000L) {
                lastPurge = now
                purgeNow(ctx)
            }
            bump()
        } catch (_: Exception) {
        }
    }

    /** Đọc [limit] thông báo mới nhất (gọi ở luồng nền). */
    fun query(ctx: Context, limit: Int): List<HistEntry> {
        val out = ArrayList<HistEntry>()
        try {
            db(ctx).rawQuery(
                "SELECT id,skey,nkey,pkg,title,text,time FROM h ORDER BY time DESC, id DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        HistEntry(
                            c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "",
                            c.getString(4) ?: "", c.getString(5) ?: "", c.getLong(6)
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun count(ctx: Context): Int {
        try {
            db(ctx).rawQuery("SELECT COUNT(*) FROM h", null).use { c ->
                if (c.moveToFirst()) return c.getInt(0)
            }
        } catch (_: Exception) {
        }
        return 0
    }

    /** Xuất toàn bộ lịch sử cho file sao lưu: mỗi dòng [skey, nkey, pkg, title, text, time], cũ -> mới. */
    fun exportJson(ctx: Context): org.json.JSONArray {
        val arr = org.json.JSONArray()
        try {
            db(ctx).rawQuery("SELECT skey,nkey,pkg,title,text,time FROM h ORDER BY time ASC, id ASC", null).use { c ->
                while (c.moveToNext()) {
                    arr.put(
                        org.json.JSONArray()
                            .put(c.getString(0) ?: "").put(c.getString(1) ?: "").put(c.getString(2) ?: "")
                            .put(c.getString(3) ?: "").put(c.getString(4) ?: "").put(c.getLong(5))
                    )
                }
            }
        } catch (_: Exception) {
        }
        return arr
    }

    /** Thay toàn bộ lịch sử bằng dữ liệu trong file sao lưu; [fixNkey] đổi số hiệu profile cho khớp máy này. */
    fun importJson(ctx: Context, arr: org.json.JSONArray, fixNkey: (String) -> String) {
        try {
            val d = db(ctx)
            d.beginTransaction()
            try {
                d.execSQL("DELETE FROM h")
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONArray(i) ?: continue
                    d.execSQL(
                        "INSERT INTO h(skey,nkey,pkg,title,text,time) VALUES(?,?,?,?,?,?)",
                        arrayOf<Any>(
                            r.optString(0), fixNkey(r.optString(1)), r.optString(2),
                            r.optString(3), r.optString(4), r.optLong(5)
                        )
                    )
                }
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
        } catch (_: Exception) {
        }
        bump()
    }

    /** Xoá 1 thông báo khỏi lịch sử (đã được xác nhận ở giao diện). */
    fun delete(ctx: Context, id: Long) {
        val c = ctx.applicationContext
        exec.execute {
            try {
                db(c).execSQL("DELETE FROM h WHERE id=?", arrayOf<Any>(id))
            } catch (_: Exception) {
            }
            bump()
        }
    }
}

/** Icon + tên của gói không có activity launcher (Samsung capture, dịch vụ hệ thống...): lấy thẳng từ PackageManager. */
object PkgIcons {
    private val cache = HashMap<String, Pair<String?, androidx.compose.ui.graphics.ImageBitmap?>>()

    fun get(ctx: Context, pkg: String): Pair<String?, androidx.compose.ui.graphics.ImageBitmap?> {
        cache[pkg]?.let { return it }
        var label: String? = null
        var icon: androidx.compose.ui.graphics.ImageBitmap? = null
        try {
            val pm = ctx.packageManager
            label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            icon = pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        } catch (_: Throwable) {
        }
        val r = Pair(label, icon)
        cache[pkg] = r
        return r
    }
}
