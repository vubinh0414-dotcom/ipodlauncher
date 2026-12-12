package com.ipodlauncher

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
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

fun launchApp(ctx: Context, view: View, app: AppInfo, r: Rect) {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(app.component)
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

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var theme: Int
        get() = sp.getInt("theme", 0xFFD9CCD6.toInt())
        set(v) {
            sp.edit().putInt("theme", v).apply()
        }
}
