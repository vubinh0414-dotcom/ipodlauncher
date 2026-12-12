package com.ipodlauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color as AColor
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** View widget: khi bật "nền trong suốt" thì xoá nền và đổi màu mọi chữ bên trong. */
class StyledHostView(ctx: Context) : AppWidgetHostView(ctx) {
    private var transparent = false
    private var textColor = AColor.WHITE
    private val applyRunnable = Runnable { if (transparent) styleTree(this) }

    fun setStyle(t: Boolean, color: Int) {
        transparent = t
        textColor = color
        schedule()
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        super.updateAppWidget(remoteViews)
        schedule()
    }

    private fun schedule() {
        removeCallbacks(applyRunnable)
        post(applyRunnable)
        postDelayed(applyRunnable, 400)
    }

    private fun styleTree(v: View) {
        v.background = null
        if (v is TextView) v.setTextColor(textColor)
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) styleTree(v.getChildAt(i))
        }
    }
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
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            if (items.isEmpty()) {
                Text(
                    "Chưa có widget nào.",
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
            Text(
                "＋ Thêm widget",
                color = pal.screenFg.copy(alpha = 0.85f),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.screenFg.copy(alpha = 0.08f))
                    .clickable { showPicker = true }
                    .padding(vertical = 14.dp)
            )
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
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(item.heightDp.dp)
            .clip(shape)
    ) {
        val w = maxWidth.value.toInt()
        val h = item.heightDp
        key(ws.transparent, ws.textColor) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    val v = env.widgetHost.createView(c, item.id, info) as StyledHostView
                    v.setStyle(ws.transparent, ws.textColor)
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

@Composable
private fun WidgetPicker(
    env: MainActivity,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    fun appLabel(p: AppWidgetProviderInfo): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(p.provider.packageName, 0)).toString()
    } catch (e: Exception) {
        ""
    }
    val providers = remember {
        env.widgetMgr.installedProviders.sortedBy {
            appLabel(it).lowercase() + it.loadLabel(pm).lowercase()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn widget") },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        text = {
            LazyColumn(Modifier.height(420.dp)) {
                itemsIndexed(providers) { _, p ->
                    Text(
                        appLabel(p).let { a -> if (a.isEmpty()) "" else a + " · " } + p.loadLabel(pm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(p) }
                            .padding(vertical = 13.dp, horizontal = 4.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    )
}
