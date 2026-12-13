package com.ipodlauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color as AColor
import android.os.Bundle
import android.content.pm.PackageManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.BaseAdapter
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch

/** View widget: nền trong suốt / đổi màu chữ / ẩn chữ trùng tên app hoặc tên widget. */
class StyledHostView(ctx: Context) : AppWidgetHostView(ctx) {
    private var transparent = false
    private var textColor = AColor.WHITE
    private var hide: Set<String> = emptySet()
    private val applyRunnable = Runnable {
        if (transparent || hide.isNotEmpty()) styleTree(this)
    }

    fun setStyle(t: Boolean, color: Int, hideTexts: Set<String>) {
        transparent = t
        textColor = color
        hide = hideTexts
        schedule()
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        super.updateAppWidget(remoteViews)
        schedule()
    }

    // Widget dạng danh sách (Google Tasks...): sau khi chạm (tick, xoá...) app widget xử lý bất đồng bộ nên
    // launcher chủ động nạp lại dữ liệu danh sách, và nhắc nhà cung cấp widget cập nhật.
    private val reloadLists = Runnable { reloadAdapters() }
    private val pokeProvider = Runnable { requestProviderUpdate() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val r = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            removeCallbacks(reloadLists)
            removeCallbacks(pokeProvider)
            postDelayed(reloadLists, 350)
            postDelayed(pokeProvider, 700)
            postDelayed(reloadLists, 1300)
            postDelayed(reloadLists, 2500)
        }
        return r
    }

    private fun reloadAdapters() {
        val ids = ArrayList<Int>()
        collectAdapters(this, ids)
        val mgr = AppWidgetManager.getInstance(context)
        for (vid in ids) {
            try {
                mgr.notifyAppWidgetViewDataChanged(appWidgetId, vid)
            } catch (_: Throwable) {
            }
        }
    }

    private fun collectAdapters(v: View, ids: MutableList<Int>) {
        if (v is AdapterView<*>) {
            try {
                (v.adapter as? BaseAdapter)?.notifyDataSetChanged()
            } catch (_: Throwable) {
            }
            if (v.id != View.NO_ID) ids.add(v.id)
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) collectAdapters(v.getChildAt(i), ids)
        }
    }

    private fun requestProviderUpdate() {
        val info = appWidgetInfo ?: return
        try {
            context.sendBroadcast(
                Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setComponent(info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(appWidgetId))
            )
        } catch (_: Throwable) {
        }
    }

    private fun schedule() {
        removeCallbacks(applyRunnable)
        post(applyRunnable)
        postDelayed(applyRunnable, 400)
    }

    private fun styleTree(v: View) {
        if (transparent) v.background = null
        if (v is TextView) {
            if (transparent) v.setTextColor(textColor)
            if (hide.isNotEmpty() && hide.contains(v.text.toString().trim().lowercase())) {
                v.visibility = View.GONE
            }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) styleTree(v.getChildAt(i))
        }
    }
}

private fun appLabelOf(pm: PackageManager, p: AppWidgetProviderInfo): String = try {
    pm.getApplicationLabel(pm.getApplicationInfo(p.provider.packageName, 0)).toString()
} catch (e: Exception) {
    ""
}

private fun widgetLabels(ctx: Context, p: AppWidgetProviderInfo): Set<String> {
    val pm = ctx.packageManager
    val s = HashSet<String>()
    s.add(p.loadLabel(pm).lowercase())
    s.add(appLabelOf(pm, p).lowercase())
    s.remove("")
    return s
}

class LauncherWidgetHost(ctx: Context, id: Int) : AppWidgetHost(ctx, id) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView = StyledHostView(context)
}

val LocalWidgetCtl = staticCompositionLocalOf<WidgetCtl?> { null }
val LocalWidgetStyle = staticCompositionLocalOf { WidgetStyle(20, false, 0xFFFFFFFF.toInt()) }
val LocalPalette = staticCompositionLocalOf { makePalette(Color(0xFF74747E), true) }

/**
 * Quản lý widget gắn vào từng app (không còn trang Widgets riêng):
 * widget ẩn dưới app như thư mục, chỉ hiện khi bấm nút tròn của app.
 */
class WidgetCtl(private val env: MainActivity, private val prefs: Prefs) {
    var items by mutableStateOf(prefs.widgets())
        private set

    /** App đang cần chọn widget (khi app có nhiều hơn 1 widget để chọn). */
    var pickerFor by mutableStateOf<AppInfo?>(null)

    private var pendingKey: String? = null

    init {
        // widget từ trang Widgets cũ (không thuộc app nào) thì dọn đi
        val drop = items.filter { it.appKey.isEmpty() }
        if (drop.isNotEmpty()) {
            for (w in drop) {
                try {
                    env.widgetHost.deleteAppWidgetId(w.id)
                } catch (_: Exception) {
                }
            }
            items = items.filter { it.appKey.isNotEmpty() }
            prefs.saveWidgets(items)
        }
    }

    val byApp: Map<String, List<WidgetItem>>
        get() = items.groupBy { it.appKey }

    fun providersFor(app: AppInfo): List<AppWidgetProviderInfo> =
        try {
            env.widgetMgr.installedProviders.filter { it.provider.packageName == app.component.packageName }
        } catch (e: Exception) {
            emptyList()
        }

    fun requestAdd(app: AppInfo) {
        val ps = providersFor(app)
        when {
            ps.isEmpty() -> Toast.makeText(env, "App này không có widget", Toast.LENGTH_SHORT).show()
            ps.size == 1 -> start(app, ps[0])
            else -> pickerFor = app
        }
    }

    fun start(app: AppInfo, info: AppWidgetProviderInfo) {
        pendingKey = app.nkey
        pickerFor = null
        env.startAddWidget(info)
    }

    fun onReady(id: Int) {
        val k = pendingKey
        if (k == null) {
            try {
                env.widgetHost.deleteAppWidgetId(id)
            } catch (_: Exception) {
            }
            return
        }
        pendingKey = null
        val info = env.widgetMgr.getAppWidgetInfo(id)
        val h = if (info != null) (info.minHeight / env.resources.displayMetrics.density).toInt().coerceIn(80, 400) else 160
        val n = items + WidgetItem(id, h, k)
        items = n
        prefs.saveWidgets(n)
    }

    fun resize(id: Int, delta: Int) {
        val n = items.map { if (it.id == id) it.copy(heightDp = (it.heightDp + delta).coerceIn(80, 600)) else it }
        items = n
        prefs.saveWidgets(n)
    }

    fun remove(id: Int) {
        try {
            env.widgetHost.deleteAppWidgetId(id)
        } catch (_: Exception) {
        }
        val n = items.filter { it.id != id }
        items = n
        prefs.saveWidgets(n)
    }
}

/** Dòng widget trong danh sách app (nằm dưới app / thông báo của app). */
@Composable
fun WidgetRow(d: DWidget, rowMod: Modifier) {
    val env = LocalContext.current as? MainActivity ?: return
    val ws = LocalWidgetStyle.current
    val pal = LocalPalette.current
    val info = remember(d.w.id) { env.widgetMgr.getAppWidgetInfo(d.w.id) }
    Box(
        rowMod.padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (info == null) {
            Text(
                "Widget không còn tồn tại (xoá trong menu nhấn giữ của app)",
                color = pal.screenFg.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            WidgetHostBox(env, d.w.id, info, d.w.heightDp, ws, pal)
        }
    }
}

@Composable
private fun WidgetHostBox(
    env: MainActivity,
    id: Int,
    info: AppWidgetProviderInfo,
    heightDp: Int,
    ws: WidgetStyle,
    pal: Palette
) {
    val shape = RoundedCornerShape(ws.radius.dp)
    // Nền trong suốt: chữ ngược màu với nền màn hình (nền sáng -> chữ tối, nền tối -> chữ sáng)
    val textArgb = if (ws.autoText) pal.screenFg.toArgb() else ws.textColor
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(shape)
    ) {
        val w = maxWidth.value.toInt()
        val h = heightDp
        key(ws.transparent, textArgb, ws.hideLabel) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    val v = env.widgetHost.createView(c, id, info) as StyledHostView
                    v.setStyle(
                        ws.transparent,
                        textArgb,
                        if (ws.hideLabel) widgetLabels(c, info) else emptySet()
                    )
                    v
                },
                update = { v -> v.updateAppWidgetSize(Bundle(), w, h, w, h) }
            )
        }
    }
}

private fun loadWidgetPreview(ctx: Context, p: AppWidgetProviderInfo, dpi: Int): ImageBitmap? = try {
    val d = p.loadPreviewImage(ctx, dpi) ?: p.loadIcon(ctx, dpi)
    if (d == null) {
        null
    } else {
        val w0 = if (d.intrinsicWidth > 0) d.intrinsicWidth else 256
        val h0 = if (d.intrinsicHeight > 0) d.intrinsicHeight else 128
        val sc = minOf(1f, 480f / maxOf(w0, h0))
        d.toBitmap(maxOf(1, (w0 * sc).toInt()), maxOf(1, (h0 * sc).toInt())).asImageBitmap()
    }
} catch (e: Exception) {
    null
}

@Composable
fun WidgetPicker(
    providers: List<AppWidgetProviderInfo>,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val dpi = ctx.resources.displayMetrics.densityDpi
    val sorted = remember(providers) {
        providers.sortedBy { appLabelOf(pm, it).lowercase() + it.loadLabel(pm).lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn widget") },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        text = {
            LazyColumn(Modifier.height(480.dp)) {
                itemsIndexed(sorted) { _, p ->
                    val preview = remember(p) { loadWidgetPreview(ctx, p, dpi) }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Gray.copy(alpha = 0.14f))
                            .clickable { onPick(p) }
                            .padding(10.dp)
                    ) {
                        if (preview != null) {
                            Image(
                                bitmap = preview,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 140.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            p.loadLabel(pm),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sizeText =
                            if (p.targetCellWidth > 0 && p.targetCellHeight > 0)
                                "  ·  " + p.targetCellWidth + "×" + p.targetCellHeight
                            else ""
                        Text(
                            appLabelOf(pm, p) + sizeText,
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    )
}
