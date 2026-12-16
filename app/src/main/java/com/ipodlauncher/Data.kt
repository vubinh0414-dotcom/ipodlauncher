package com.ipodlauncher

import android.app.ActivityOptions
import android.os.Bundle
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.net.Uri
import android.provider.Settings
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppInfo(
    val label: String,
    val component: ComponentName,
    val icon: ImageBitmap,
    val user: UserHandle,
    val uid: Long,
    /** Khác null = đây là shortcut ghim (trang web Chrome, shortcut trong Thư mục bảo mật...), không phải app. */
    val shortcutId: String? = null
) {
    /** Khoá duy nhất: app profile chính giữ nguyên dạng cũ, app work profile thêm "@serial". */
    val key: String =
        if (shortcutId != null) shortcutKey(component.packageName, shortcutId, uid)
        else if (uid == 0L) component.flattenToString() else component.flattenToString() + "@" + uid

    /** Khoá thông báo: phân biệt cùng 1 package ở profile chính / work / thư mục bảo mật. */
    val nkey: String = if (shortcutId != null) key else component.packageName + "|" + uid
}

fun shortcutKey(pkg: String, id: String, uid: Long): String =
    "s:" + pkg + "/" + id + (if (uid == 0L) "" else "@" + uid)

data class SavedShortcut(val pkg: String, val id: String, val uid: Long, val label: String)

/** Shortcut đã ghim vào launcher (lưu trong SharedPreferences). */
object ShortcutStore {
    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun load(ctx: Context): List<SavedShortcut> {
        val out = ArrayList<SavedShortcut>()
        try {
            val a = org.json.JSONArray(sp(ctx).getString("pinned_shortcuts", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(SavedShortcut(o.getString("pkg"), o.getString("id"), o.optLong("uid", 0L), o.optString("label")))
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun save(ctx: Context, l: List<SavedShortcut>) {
        val a = org.json.JSONArray()
        for (s in l) {
            a.put(
                org.json.JSONObject().put("pkg", s.pkg).put("id", s.id).put("uid", s.uid).put("label", s.label)
            )
        }
        sp(ctx).edit().putString("pinned_shortcuts", a.toString()).apply()
    }

    /** Thêm shortcut mới và đánh dấu để tự thêm vào danh sách Apps (Home). */
    fun add(ctx: Context, s: SavedShortcut) {
        val l = load(ctx).filter { !(it.pkg == s.pkg && it.id == s.id && it.uid == s.uid) } + s
        save(ctx, l)
        val k = shortcutKey(s.pkg, s.id, s.uid)
        val p = pendingHome(ctx)
        if (!p.contains(k)) {
            sp(ctx).edit().putString("pending_home", (p + k).joinToString("\n")).apply()
        }
    }

    fun remove(ctx: Context, key: String) {
        val all = load(ctx)
        val gone = all.firstOrNull { shortcutKey(it.pkg, it.id, it.uid) == key }
        val keep = all.filter { shortcutKey(it.pkg, it.id, it.uid) != key }
        save(ctx, keep)
        if (gone != null) {
            // bỏ ghim phía hệ thống (chỉ giữ lại các shortcut khác cùng app / cùng profile)
            try {
                val la = ctx.getSystemService(LauncherApps::class.java)
                val u = la?.profiles?.firstOrNull { uidOf(ctx, it) == gone.uid }
                if (la != null && u != null) {
                    la.pinShortcuts(
                        gone.pkg,
                        keep.filter { it.pkg == gone.pkg && it.uid == gone.uid }.map { it.id },
                        u
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    fun pendingHome(ctx: Context): List<String> =
        (sp(ctx).getString("pending_home", "") ?: "").split("\n").filter { it.isNotBlank() }

    fun clearPending(ctx: Context, keys: Collection<String>) {
        val rest = pendingHome(ctx).filter { !keys.contains(it) }
        sp(ctx).edit().putString("pending_home", rest.joinToString("\n")).apply()
    }
}

fun uidOf(ctx: Context, u: UserHandle): Long {
    if (u == Process.myUserHandle()) return 0L
    val um = ctx.getSystemService(UserManager::class.java)
    val serial = try {
        um?.getSerialNumberForUser(u) ?: 1L
    } catch (e: Exception) {
        1L
    }
    return if (serial <= 0L) 1L else serial
}

fun loadApps(ctx: Context): List<AppInfo> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    val mine = Process.myUserHandle()
    val out = ArrayList<AppInfo>()
    for (u in la.profiles) {
        val isMine = u == mine
        val uid = uidOf(ctx, u)
        val list = try {
            la.getActivityList(null, u)
        } catch (e: Exception) {
            emptyList()
        }
        for (info in list) {
            if (isMine && info.componentName.packageName == ctx.packageName) continue
            out.add(
                AppInfo(
                    label = info.label.toString(),
                    component = info.componentName,
                    icon = info.getBadgedIcon(0).toBitmap(96, 96).asImageBitmap(),
                    user = u,
                    uid = uid
                )
            )
        }
    }
    // shortcut ghim (Chrome, Thư mục bảo mật...)
    val saved = ShortcutStore.load(ctx)
    if (saved.isNotEmpty()) {
        val byUid = HashMap<Long, UserHandle>()
        for (u in la.profiles) byUid[uidOf(ctx, u)] = u
        for (s in saved) {
            val u = byUid[s.uid] ?: continue
            try {
                val q = LauncherApps.ShortcutQuery()
                    .setPackage(s.pkg)
                    .setShortcutIds(listOf(s.id))
                    .setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                    )
                val si = la.getShortcuts(q, u)?.firstOrNull() ?: continue
                val dr = la.getShortcutBadgedIconDrawable(si, 0) ?: la.getShortcutIconDrawable(si, 0) ?: continue
                out.add(
                    AppInfo(
                        label = (si.shortLabel ?: s.label).toString(),
                        component = ComponentName(s.pkg, "shortcut"),
                        icon = dr.toBitmap(96, 96).asImageBitmap(),
                        user = u,
                        uid = s.uid,
                        shortcutId = s.id
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
    return out.sortedBy { it.label.lowercase() }
}

fun centerRect(view: View): Rect {
    val w = view.width.toFloat()
    val h = view.height.toFloat()
    return Rect(w / 2f - 40f, h / 3f, w / 2f + 40f, h / 3f + 80f)
}

object Stats {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("stats", Context.MODE_PRIVATE)
    }

    fun hit(key: String) {
        val s = sp ?: return
        s.edit().putInt(key, s.getInt(key, 0) + 1).apply()
    }

    fun count(key: String): Int = sp?.getInt(key, 0) ?: 0
}

fun launchComponent(ctx: Context, view: View, cn: ComponentName, r: Rect) {
    Stats.hit(cn.flattenToString())
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(cn)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    try {
        val opts = ActivityOptions.makeScaleUpAnimation(
            view, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt()
        )
        ctx.startActivity(intent, opts.toBundle())
    } catch (e: Exception) {
        try {
            ctx.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}

/** Mở app (kể cả work profile) qua LauncherApps. noAnim = true: tắt hiệu ứng hệ thống (launcher tự vẽ hiệu ứng). */
fun launchApp(ctx: Context, view: View, app: AppInfo, r: Rect, noAnim: Boolean = false) {
    Stats.hit(app.key)
    val la = ctx.getSystemService(LauncherApps::class.java)
    val opts = try {
        if (noAnim) ActivityOptions.makeCustomAnimation(ctx, R.anim.none, R.anim.none)
        else ActivityOptions.makeScaleUpAnimation(
            view, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt()
        )
    } catch (e: Exception) {
        null
    }
    if (app.shortcutId != null) {
        try {
            la?.startShortcut(
                app.component.packageName,
                app.shortcutId,
                android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()),
                opts?.toBundle(),
                app.user
            )
        } catch (_: Exception) {
        }
        return
    }
    try {
        if (la == null) throw IllegalStateException()
        la.startMainActivity(
            app.component,
            app.user,
            android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()),
            opts?.toBundle()
        )
    } catch (e: Exception) {
        if (app.user == Process.myUserHandle()) launchComponent(ctx, view, app.component, r)
    }
}

/** Danh sách shortcut (id, nhãn) của 1 app. Cần launcher là launcher mặc định. */
fun loadShortcuts(
    ctx: Context,
    pkg: String,
    user: UserHandle = Process.myUserHandle()
): List<Pair<String, String>> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    return try {
        val q = LauncherApps.ShortcutQuery()
            .setPackage(pkg)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        la.getShortcuts(q, user)
            ?.map { Pair(it.id, (it.shortLabel ?: it.id).toString()) }
            ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}

fun launchShortcut(ctx: Context, arg: String) {
    val parts = arg.split("\u001E", limit = 2)
    if (parts.size < 2) return
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return
    try {
        la.startShortcut(parts[0], parts[1], null, null, Process.myUserHandle())
    } catch (_: Exception) {
    }
}

fun startShortcutFor(ctx: Context, pkg: String, id: String, user: UserHandle) {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return
    try {
        la.startShortcut(pkg, id, null, null, user)
    } catch (_: Exception) {
    }
}

fun openAppInfo(ctx: Context, pkg: String) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
    }
}

fun uninstallApp(ctx: Context, pkg: String) {
    try {
        ctx.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
    }
}

/** Hành động gán cho 1 nút của vòng tròn. */
data class BtnAction(val type: String, val arg: String = "", val label: String = "") {
    fun encode(): String = listOf(type, arg, label).joinToString("\u001F")

    companion object {
        fun decode(s: String?): BtnAction? {
            if (s == null) return null
            val p = s.split("\u001F", limit = 3)
            if (p.size < 3) return null
            return BtnAction(p[0], p[1], p[2])
        }
    }
}

data class WidgetStyle(
    val radius: Int,
    val transparent: Boolean,
    val textColor: Int,
    val hideLabel: Boolean = false,
    /** true: khi nền trong suốt, chữ widget tự lấy màu ngược với nền (cùng màu chữ của màn hình). */
    val autoText: Boolean = true
)

/** appKey = AppInfo.nkey của app mà widget này được gắn vào (ẩn dưới app, bung ra khi bấm nút tròn). */
data class WidgetItem(val id: Int, val heightDp: Int, val appKey: String = "")

data class ThemeState(
    val auto: Boolean,
    val forceDark: Boolean,
    val darkBase: Int,
    val lightBase: Int
)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    init {
        Stats.init(ctx)
    }

    fun themeState(): ThemeState = ThemeState(
        auto = sp.getBoolean("auto", true),
        forceDark = sp.getBoolean("force_dark", true),
        darkBase = sp.getInt("dark_base", 0xFF74747E.toInt()),
        lightBase = sp.getInt("light_base", 0xFFC4C7CE.toInt())
    )

    fun widgetStyle(): WidgetStyle = WidgetStyle(
        radius = sp.getInt("w_radius", 20),
        transparent = sp.getBoolean("w_transp", false),
        textColor = sp.getInt("w_color", 0xFFFFFFFF.toInt()),
        hideLabel = sp.getBoolean("w_hide_label", false),
        autoText = sp.getBoolean("w_auto_text", true)
    )

    fun saveWidgetStyle(s: WidgetStyle) {
        sp.edit()
            .putInt("w_radius", s.radius)
            .putBoolean("w_transp", s.transparent)
            .putInt("w_color", s.textColor)
            .putBoolean("w_hide_label", s.hideLabel)
            .putBoolean("w_auto_text", s.autoText)
            .apply()
    }

    fun widgets(): List<WidgetItem> {
        val raw = sp.getString("widgets", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull {
            val p = it.split(":")
            val id = p.getOrNull(0)?.toIntOrNull()
            val h = p.getOrNull(1)?.toIntOrNull()
            if (id != null && h != null) WidgetItem(id, h, p.getOrNull(2) ?: "") else null
        }
    }

    fun saveWidgets(l: List<WidgetItem>) {
        sp.edit().putString("widgets", l.joinToString(";") { it.id.toString() + ":" + it.heightDp + ":" + it.appKey }).apply()
    }

    fun layout(name: String): Layout? {
        val j = sp.getString("layout_" + name, null)
        if (j != null) return layoutFromJson(j)
        if (name == "home") {
            val old = sp.getString("home_apps", null) ?: return null
            return Layout(old.split("\n").filter { it.isNotBlank() }.map { "a:" + it }, emptyList())
        }
        return null
    }

    fun saveLayout(name: String, l: Layout?) {
        val e = sp.edit()
        if (l == null) {
            e.remove("layout_" + name)
            if (name == "home") e.remove("home_apps")
        } else {
            e.putString("layout_" + name, l.toJson())
        }
        e.apply()
    }

    fun fullscreen(): Boolean = sp.getBoolean("fullscreen", false)

    fun saveFullscreen(b: Boolean) {
        sp.edit().putBoolean("fullscreen", b).apply()
    }

    fun sysAnim(): Boolean = sp.getBoolean("sys_anim", false)

    fun saveSysAnim(b: Boolean) {
        sp.edit().putBoolean("sys_anim", b).apply()
    }

    /** App ghim lên đầu danh sách Apps (khoá app, cái ghim sau cùng ở trên cùng). */
    fun pinnedApps(): List<String> =
        (sp.getString("pinned_apps", "") ?: "").split("\n").filter { it.isNotBlank() }

    fun savePinnedApps(l: List<String>) {
        sp.edit().putString("pinned_apps", l.joinToString("\n")).apply()
    }

    /** Chế độ iPod: app mở từ bảng Apps thành cửa sổ nổi vừa khung Apps (All Apps vẫn toàn màn hình). */
    fun popupMode(): Boolean = sp.getBoolean("popup_mode", false)

    fun savePopupMode(b: Boolean) {
        sp.edit().putBoolean("popup_mode", b).apply()
    }

    fun hidden(): Set<String> =
        (sp.getString("hidden", "") ?: "").split("\n").filter { it.isNotBlank() }.toSet()

    fun saveHidden(s: Set<String>) {
        sp.edit().putString("hidden", s.joinToString("\n")).apply()
    }

    fun saveTheme(t: ThemeState) {
        sp.edit()
            .putBoolean("auto", t.auto)
            .putBoolean("force_dark", t.forceDark)
            .putInt("dark_base", t.darkBase)
            .putInt("light_base", t.lightBase)
            .apply()
    }

    private val defaults = listOf(
        BtnAction("settings", "", "MENU"),
        BtnAction("pgup", "", "◀◀"),
        BtnAction("pgdn", "", "▶▶"),
        BtnAction("page", "2", "▶ II")
    )

    // 0 = trên, 1 = trái, 2 = phải, 3 = dưới
    fun button(i: Int): BtnAction =
        BtnAction.decode(sp.getString("btn$i", null)) ?: defaults[i]

    fun setButton(i: Int, a: BtnAction) {
        sp.edit().putString("btn$i", a.encode()).apply()
    }

    /** Nhấn giữ nút: chưa cài thì suy ra từ chức năng nhấn thường (giữ nguyên hành vi cũ). */
    fun longButton(i: Int): BtnAction =
        BtnAction.decode(sp.getString("btnL$i", null)) ?: when (button(i).type) {
            "dismiss1" -> BtnAction("dismissall", "", "")
            "checkall" -> BtnAction("scrolltop", "", "")
            "swap" -> BtnAction("popupmode", "", "")
            else -> BtnAction("none", "", "")
        }

    fun setLongButton(i: Int, a: BtnAction) {
        sp.edit().putString("btnL$i", a.encode()).apply()
    }

    /** Nhấn giữ nút khi đang có cửa sổ popup: chưa cài thì suy ra từ chức năng nhấn thường. */
    fun popupButton(i: Int): BtnAction =
        BtnAction.decode(sp.getString("btnP$i", null)) ?: when {
            button(i).type == "swap" -> BtnAction("popupfull", "", "")
            button(i).type == "search" -> BtnAction("popupclose", "", "")
            i == 0 -> BtnAction("popuptop", "", "")
            else -> BtnAction("inherit", "", "")
        }

    fun setPopupButton(i: Int, a: BtnAction) {
        sp.edit().putString("btnP$i", a.encode()).apply()
    }

    /** Số ngày lưu lịch sử thông báo (0 = vĩnh viễn). */
    fun historyDays(): Int = sp.getInt("hist_days", 30)

    fun saveHistoryDays(d: Int) {
        sp.edit().putInt("hist_days", d).apply()
    }
}

class Haptics(ctx: Context) {
    private val vib: Vibrator? = try {
        ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } catch (e: Exception) {
        null
    }

    fun tick() {
        try {
            vib?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } catch (_: Exception) {
        }
    }

    fun click() {
        try {
            vib?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } catch (_: Exception) {
        }
    }
}


/** Các app đồng hồ phổ biến (dự phòng khi máy không có app nào xử lý intent báo thức chuẩn). */
private val CLOCK_PACKAGES = listOf(
    "com.google.android.deskclock",
    "com.sec.android.app.clockpackage",
    "com.android.deskclock",
    "com.coloros.alarmclock",
    "com.oplus.alarmclock",
    "com.oneplus.deskclock",
    "com.android.BBKClock",
    "com.vivo.alarmclock",
    "com.huawei.deskclock",
    "com.hihonor.deskclock",
    "com.miui.clock",
    "com.asus.deskclock",
    "com.motorola.blur.alarmclock",
    "com.lge.clock",
    "com.sonyericsson.organizer",
    "com.nothing.deskclock"
)

/** Chạm đồng hồ trên banner: mở app đồng hồ (thử intent chuẩn -> app đồng hồ quen thuộc -> app có tên "clock"/"đồng hồ"). */
fun openClock(ctx: Context) {
    fun start(i: Intent?): Boolean {
        if (i == null) return false
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            false
        }
    }
    val pm = ctx.packageManager
    // 1) intent chuẩn của Android
    for (act in listOf(
        android.provider.AlarmClock.ACTION_SHOW_ALARMS,
        android.provider.AlarmClock.ACTION_SHOW_TIMERS,
        android.provider.AlarmClock.ACTION_SET_ALARM
    )) {
        if (start(Intent(act))) return
    }
    // 2) app đồng hồ của các hãng
    for (p in CLOCK_PACKAGES) {
        if (start(try { pm.getLaunchIntentForPackage(p) } catch (_: Throwable) { null })) return
    }
    // 3) quét app có icon launcher mà tên gói / tên hiển thị giống app đồng hồ
    try {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = pm.queryIntentActivities(q, 0).firstOrNull { ri ->
            val pkg = ri.activityInfo.packageName.lowercase()
            val label = ri.loadLabel(pm).toString().lowercase()
            pkg.contains("clock") || pkg.contains("alarm") ||
                label == "clock" || label == "đồng hồ" || label.contains("báo thức") || label.contains("alarm")
        }
        if (found != null && start(pm.getLaunchIntentForPackage(found.activityInfo.packageName))) return
    } catch (_: Throwable) {
    }
    try {
        android.widget.Toast.makeText(ctx, "Không tìm thấy app đồng hồ", android.widget.Toast.LENGTH_SHORT).show()
    } catch (_: Throwable) {
    }
}

/** Chạm pin / sóng trên banner: mở app Cài đặt của hệ thống. */
fun openSystemSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}


/**
 * Mở app thành cửa sổ nổi (freeform / pop-up) đúng vị trí và kích thước [r] (toạ độ màn hình, px).
 * Thử 2 cách cùng lúc: toạ độ cửa sổ (setLaunchBounds) + chế độ cửa sổ freeform (windowingMode = 5).
 * Máy / ROM nào không cho thì app sẽ mở toàn màn hình như bình thường.
 */
fun launchAppWindowed(ctx: Context, app: AppInfo, r: Rect) {
    Stats.hit(app.key)
    val bounds = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
    PopupCtl.onLaunched(app, bounds) { startWindowed(ctx, app, bounds) }
    startWindowed(ctx, app, bounds)
}

/** Tuỳ chọn mở Activity thành cửa sổ nổi đúng toạ độ [bounds]. */
fun windowedBundle(bounds: android.graphics.Rect): Bundle {
    val bundle: Bundle = try {
        val o = ActivityOptions.makeBasic()
        o.setLaunchBounds(bounds)
        o.toBundle() ?: Bundle()
    } catch (e: Exception) {
        Bundle()
    }
    try {
        bundle.putInt("android.activity.windowingMode", 5) // WINDOWING_MODE_FREEFORM
    } catch (_: Exception) {
    }
    return bundle
}

private fun startWindowed(ctx: Context, app: AppInfo, bounds: android.graphics.Rect) {
    val bundle = windowedBundle(bounds)
    try {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: throw IllegalStateException()
        if (app.shortcutId != null) {
            la.startShortcut(app.component.packageName, app.shortcutId, null, bundle, app.user)
        } else {
            la.startMainActivity(app.component, app.user, null, bundle)
        }
    } catch (e: Exception) {
        try {
            val i = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            ctx.startActivity(i, bundle)
        } catch (_: Exception) {
        }
    }
}

/** Đưa app đang là cửa sổ nổi ra toàn màn hình (mở lại với chế độ cửa sổ fullscreen). */
fun launchAppFullscreen(ctx: Context, app: AppInfo) {
    val bundle: Bundle = try {
        ActivityOptions.makeBasic().toBundle() ?: Bundle()
    } catch (e: Exception) {
        Bundle()
    }
    try {
        bundle.putInt("android.activity.windowingMode", 1) // WINDOWING_MODE_FULLSCREEN
    } catch (_: Exception) {
    }
    try {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: throw IllegalStateException()
        if (app.shortcutId != null) {
            la.startShortcut(app.component.packageName, app.shortcutId, null, bundle, app.user)
        } else {
            la.startMainActivity(app.component, app.user, null, bundle)
        }
    } catch (e: Exception) {
        try {
            val i = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i, bundle)
        } catch (_: Exception) {
        }
    }
}
