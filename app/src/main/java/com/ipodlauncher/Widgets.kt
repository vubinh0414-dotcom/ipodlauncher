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

@Composable
fun WidgetPage(
    pal: Palette,
    env: MainActivity,
    prefs: Prefs,
    ws: WidgetStyle,
    onSettings: () -> Unit
) {
    var items by remember { mutableStateOf(prefs.widgets()) }
    var edit by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        env.onWidgetReady = { id ->
            val info = env.widgetMgr.getAppWidgetInfo(id)
            val h = if (info != null) (info.minHeight / density).toInt().coerceIn(80, 400) else 160
            val n = items + WidgetItem(id, h)
            items = n
            prefs.saveWidgets(n)
        }
        onDispose { env.onWidgetReady = null }
    }

    ScreenFrame(
        pal = pal,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        header = {
            ScreenHeader(
                title = "Widgets",
                pal = pal,
                onLongPress = onSettings,
                onTap = { scope.launch { scrollState.animateScrollTo(0) } },
                leading = {
                    Text(
                        "+",
                        color = pal.screenFg,
                        fontSize = 24.sp,
                        modifier = Modifier
                            .clickable { showPicker = true }
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                },
                trailing = {
                    Text(
                        if (edit) "Xong" else "Sửa",
                        color = pal.screenFg,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clickable { edit = !edit }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(10.dp)
        ) {
            if (items.isEmpty()) {
                Text(
                    "Chưa có widget nào. Bấm + để thêm.",
                    color = pal.screenFg.copy(alpha = 0.6f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                )
            }
            items.forEach { item ->
                key(item.id) {
                    WidgetItemView(
                        env = env,
                        item = item,
                        ws = ws,
                        pal = pal,
                        edit = edit,
                        onHeight = { nh ->
                            val n = items.map { if (it.id == item.id) it.copy(heightDp = nh) else it }
                            items = n
                            prefs.saveWidgets(n)
                        },
                        onRemove = {
                            env.widgetHost.deleteAppWidgetId(item.id)
                            val n = items.filter { it.id != item.id }
                            items = n
                            prefs.saveWidgets(n)
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }

    if (showPicker) {
        WidgetPicker(
            env = env,
            onPick = {
                showPicker = false
                env.startAddWidget(it)
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun WidgetItemView(
    env: MainActivity,
    item: WidgetItem,
    ws: WidgetStyle,
    pal: Palette,
    edit: Boolean,
    onHeight: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val info = remember(item.id) { env.widgetMgr.getAppWidgetInfo(item.id) }
    if (info == null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Widget không còn tồn tại", modifier = Modifier.weight(1f), fontSize = 14.sp)
            Text("✕", modifier = Modifier
                .clickable { onRemove() }
                .padding(8.dp))
        }
        return
    }
    val shape = RoundedCornerShape(ws.radius.dp)
    // Nền trong suốt: chữ ngược màu với nền màn hình (nền sáng -> chữ tối, nền tối -> chữ sáng)
    val textArgb = if (ws.autoText) pal.screenFg.toArgb() else ws.textColor
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(item.heightDp.dp)
            .clip(shape)
    ) {
        val w = maxWidth.value.toInt()
        val h = item.heightDp
        key(ws.transparent, textArgb, ws.hideLabel) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    val v = env.widgetHost.createView(c, item.id, info) as StyledHostView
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
        if (edit) {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.55f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditBtn("−") { onHeight((item.heightDp - 40).coerceAtLeast(80)) }
                EditBtn("+") { onHeight((item.heightDp + 40).coerceAtMost(600)) }
                EditBtn("✕") { onRemove() }
            }
        }
    }
}

@Composable
private fun EditBtn(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Color.White,
        fontSize = 18.sp,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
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
private fun WidgetPicker(
    env: MainActivity,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val dpi = ctx.resources.displayMetrics.densityDpi
    val providers = remember {
        env.widgetMgr.installedProviders.sortedBy {
            appLabelOf(pm, it).lowercase() + it.loadLabel(pm).lowercase()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn widget") },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        text = {
            LazyColumn(Modifier.height(480.dp)) {
                itemsIndexed(providers) { _, p ->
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
