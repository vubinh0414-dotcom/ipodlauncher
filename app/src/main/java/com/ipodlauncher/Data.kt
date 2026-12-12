package com.ipodlauncher

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.os.Process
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
    val icon: ImageBitmap
)

fun loadApps(ctx: Context): List<AppInfo> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    return la.getActivityList(null, Process.myUserHandle())
        .filter { it.componentName.packageName != ctx.packageName }
        .map {
            AppInfo(
                label = it.label.toString(),
                component = it.componentName,
                icon = it.getIcon(0).toBitmap(96, 96).asImageBitmap()
            )
        }
        .sortedBy { it.label.lowercase() }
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

fun launchApp(ctx: Context, view: View, app: AppInfo, r: Rect) =
    launchComponent(ctx, view, app.component, r)

/** Danh sách shortcut (id, nhãn) của 1 app. Cần launcher là launcher mặc định. */
fun loadShortcuts(ctx: Context, pkg: String): List<Pair<String, String>> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    return try {
        val q = LauncherApps.ShortcutQuery()
            .setPackage(pkg)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        la.getShortcuts(q, Process.myUserHandle())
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
    val hideTitle: Boolean = false
)

data class WidgetItem(val id: Int, val heightDp: Int)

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
        hideTitle = sp.getBoolean("w_hide_title", false)
    )

    fun saveWidgetStyle(s: WidgetStyle) {
        sp.edit()
            .putInt("w_radius", s.radius)
            .putBoolean("w_transp", s.transparent)
            .putInt("w_color", s.textColor)
            .putBoolean("w_hide_title", s.hideTitle)
            .apply()
    }

    fun widgets(): List<WidgetItem> {
        val raw = sp.getString("widgets", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull {
            val p = it.split(":")
            val id = p.getOrNull(0)?.toIntOrNull()
            val h = p.getOrNull(1)?.toIntOrNull()
            if (id != null && h != null) WidgetItem(id, h) else null
        }
    }

    fun saveWidgets(l: List<WidgetItem>) {
        sp.edit().putString("widgets", l.joinToString(";") { it.id.toString() + ":" + it.heightDp }).apply()
    }

    fun homeSet(): Set<String>? {
        val raw = sp.getString("home_apps", null) ?: return null
        return raw.split("\n").filter { it.isNotBlank() }.toSet()
    }

    fun saveHomeSet(s: Set<String>?) {
        if (s == null) sp.edit().remove("home_apps").apply()
        else sp.edit().putString("home_apps", s.joinToString("\n")).apply()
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
