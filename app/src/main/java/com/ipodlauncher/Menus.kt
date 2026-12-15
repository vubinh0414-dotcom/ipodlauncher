package com.ipodlauncher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class MenuItem(val label: String, val sub: Boolean = false, val onClick: () -> Unit)

/**
 * Menu nhấn giữ: bảng "Apps" thu nhỏ (cùng khung, thanh tiêu đề, dòng và vạch xanh highlight khi chạm).
 * kind: 0 = danh sách Apps (Home), 1 = All Apps, 2 = kết quả tìm kiếm.
 */
@Composable
fun ItemMenu(
    target: DItem,
    kind: Int,
    apps: List<AppInfo>,
    homeLayout: Layout?,
    onHomeLayout: (Layout?) -> Unit,
    allLayout: Layout?,
    onAllLayout: (Layout?) -> Unit,
    onHide: (AppInfo) -> Unit,
    onDismiss: () -> Unit,
    pinned: Boolean = false,
    onPin: (AppInfo) -> Unit = {},
    onWindow: (AppInfo) -> Unit = {}
) {
    val ctx = LocalContext.current
    val pal = LocalPalette.current
    val wctl = LocalWidgetCtl.current
    var stage by remember { mutableStateOf("root") }
    var name by remember { mutableStateOf(if (target is DFolder) target.name else "") }
    val homeBase = homeLayout ?: defaultLayout(apps)
    val ctxLayout = if (kind == 1) (allLayout ?: defaultLayout(apps)) else homeBase
    val app: AppInfo? = (target as? DApp)?.app
    val folderId: String? = (target as? DApp)?.folderId
    val title = when (target) {
        is DApp -> target.app.label
        is DFolder -> target.name
        else -> ""
    }
    val isSc = app?.shortcutId != null
    val shortcuts = remember(app?.key) {
        if (app != null && app.shortcutId == null) loadShortcuts(ctx, app.component.packageName, app.user).take(4)
        else emptyList()
    }
    val fieldFocus = remember { FocusRequester() }

    fun setCtx(n: Layout) {
        if (kind == 1) onAllLayout(n) else onHomeLayout(n)
    }

    fun done(n: Layout) {
        setCtx(n)
        onDismiss()
    }

    fun back() {
        if (stage == "root") onDismiss() else stage = "root"
    }

    fun confirmName() {
        val n = if (name.isBlank()) "Thư mục" else name.trim()
        if (stage == "newFolder" && app != null) {
            done(ctxLayout.newFolder(n, app.key))
        } else if (stage == "rename" && target is DFolder) {
            done(ctxLayout.renameFolder(target.id, n))
        }
    }

    val items = ArrayList<MenuItem>()
    if (stage == "root") {
        if (app != null) {
            // 1) chức năng nhanh của app (quét QR, chuyển khoản nhanh...)
            for (sc in shortcuts) {
                items.add(MenuItem("⚡ " + sc.second) {
                    startShortcutFor(ctx, app.component.packageName, sc.first, app.user)
                    onDismiss()
                })
            }
            // mở app thành cửa sổ nổi vừa khung Apps
            items.add(MenuItem("Mở dạng cửa sổ") {
                onWindow(app)
                onDismiss()
            })
            // 2) ghim lên đầu danh sách Apps
            if (folderId == null) {
                items.add(MenuItem(if (pinned) "Bỏ ghim" else "Ghim lên đầu") {
                    onPin(app)
                    onDismiss()
                })
            }
            // 3) widget của app (ẩn dưới app, bung ra khi bấm nút tròn)
            if (wctl != null && !isSc) {
                items.add(MenuItem("Thêm widget…") {
                    onDismiss()
                    wctl.requestAdd(app)
                })
                val ws = wctl.byApp[app.nkey].orEmpty()
                for ((i, w) in ws.withIndex()) {
                    val sfx = if (ws.size > 1) " " + (i + 1) else ""
                    items.add(MenuItem("Widget$sfx cao hơn") { wctl.resize(w.id, 40) })
                    items.add(MenuItem("Widget$sfx thấp hơn") { wctl.resize(w.id, -40) })
                    items.add(MenuItem("Xoá widget$sfx") {
                        wctl.remove(w.id)
                        onDismiss()
                    })
                }
            }
            val onHome = homeBase.homeKeys().contains(app.key)
            if (kind == 0) {
                items.add(MenuItem("Xoá khỏi Home") { done(homeBase.removeApp(app.key)) })
                if (folderId == null) {
                    items.add(MenuItem("Đưa lên trên") { done(homeBase.move("a:" + app.key, -1)) })
                    items.add(MenuItem("Đưa xuống dưới") { done(homeBase.move("a:" + app.key, 1)) })
                } else {
                    items.add(MenuItem("Đưa ra khỏi thư mục") { done(homeBase.outOfFolder(folderId, app.key)) })
                }
            } else {
                if (onHome) {
                    items.add(MenuItem("Xoá khỏi Home") {
                        onHomeLayout(homeBase.removeApp(app.key))
                        onDismiss()
                    })
                } else {
                    items.add(MenuItem("Thêm vào Home") {
                        onHomeLayout(homeBase.addApp(app.key))
                        onDismiss()
                    })
                }
                if (kind == 1 && folderId != null) {
                    items.add(MenuItem("Đưa ra khỏi thư mục") { done(ctxLayout.outOfFolder(folderId, app.key)) })
                }
            }
            if (kind != 2) {
                items.add(MenuItem("Thêm vào thư mục…", true) { stage = "pickFolder" })
                items.add(MenuItem("Tạo thư mục mới…", true) {
                    name = ""
                    stage = "newFolder"
                })
            }
            if (isSc) {
                items.add(MenuItem("Xoá shortcut") {
                    ShortcutStore.remove(ctx, app.key)
                    (ctx as? MainActivity)?.reloadApps()
                    onDismiss()
                })
            } else {
                items.add(MenuItem("Thông tin ứng dụng") {
                    openAppInfo(ctx, app.component.packageName)
                    onDismiss()
                })
                items.add(MenuItem("Gỡ cài đặt") {
                    uninstallApp(ctx, app.component.packageName)
                    onDismiss()
                })
            }
            if (kind == 1) {
                items.add(MenuItem("Ẩn khỏi All Apps") {
                    onHide(app)
                    onDismiss()
                })
            }
        } else if (target is DFolder) {
            items.add(MenuItem("Đổi tên…", true) { stage = "rename" })
            if (kind == 1) {
                items.add(MenuItem("Thêm thư mục vào Home") {
                    onHomeLayout(homeBase.addFolderCopy(target.name, target.apps.map { it.key }))
                    onDismiss()
                })
            }
            items.add(MenuItem("Xoá thư mục (app trả về ngoài)") { done(ctxLayout.deleteFolder(target.id)) })
            if (kind == 0) {
                items.add(MenuItem("Đưa lên trên") { done(homeBase.move("f:" + target.id, -1)) })
                items.add(MenuItem("Đưa xuống dưới") { done(homeBase.move("f:" + target.id, 1)) })
            }
        }
    } else if (stage == "pickFolder" && app != null) {
        val fs = ctxLayout.folders.filter { it.id != folderId }
        if (fs.isEmpty()) {
            items.add(MenuItem("Chưa có thư mục nào, hãy tạo mới") { stage = "root" })
        }
        for (f in fs) {
            items.add(MenuItem(f.name) { done(ctxLayout.addToFolder(f.id, app.key)) })
        }
    }

    val isField = stage == "newFolder" || stage == "rename"
    LaunchedEffect(isField) {
        if (isField) {
            try {
                fieldFocus.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    Dialog(
        onDismissRequest = { back() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            val bodyH = if (isField) 124 else (items.size * 44).coerceIn(44, 352)
            ScreenFrame(
                pal = pal,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height((40 + 1 + bodyH).dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { },
                header = {
                    ScreenHeader(
                        title = title,
                        pal = pal,
                        onLongPress = {},
                        leading = {
                            if (stage != "root") {
                                Text(
                                    "‹",
                                    color = pal.screenFg,
                                    fontSize = 26.sp,
                                    modifier = Modifier
                                        .clickable { back() }
                                        .padding(horizontal = 16.dp, vertical = 0.dp)
                                )
                            } else if (app != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                )
                            }
                        },
                        trailing = {
                            Text(
                                "✕",
                                color = pal.screenFg.copy(alpha = 0.8f),
                                fontSize = 16.sp,
                                modifier = Modifier
                                    .clickable { onDismiss() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    )
                }
            ) {
                if (isField) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(pal.screenFg.copy(alpha = 0.10f))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (name.isEmpty()) {
                                Text(
                                    "Tên thư mục",
                                    color = pal.screenFg.copy(alpha = 0.45f),
                                    fontSize = 15.sp
                                )
                            }
                            BasicTextField(
                                value = name,
                                onValueChange = { name = it },
                                singleLine = true,
                                textStyle = TextStyle(color = pal.screenFg, fontSize = 15.sp),
                                cursorBrush = SolidColor(pal.screenFg),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { confirmName() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(fieldFocus)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                "OK",
                                color = pal.highlight,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { confirmName() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(items) { _, m -> MenuRow(m, pal) }
                    }
                }
            }
        }
    }
}

/** Một dòng của menu mini: cao bằng dòng app, khi chạm hiện vạch xanh highlight như danh sách Apps. */
@Composable
private fun MenuRow(m: MenuItem, pal: Palette) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val fg = if (pressed) pal.highlightFg else pal.screenFg
    val hl = Brush.verticalGradient(listOf(lerp(pal.highlight, Color.White, 0.18f), pal.highlight))
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .then(if (pressed) Modifier.background(hl) else Modifier)
            .clickable(interactionSource = src, indication = null) { m.onClick() }
            .padding(start = 16.dp, end = if (m.sub) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            m.label,
            color = fg,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (m.sub) Chevron(fg.copy(alpha = 0.6f), false)
    }
}

@Composable
fun HomeAppsPicker(
    apps: List<AppInfo>,
    layout: Layout?,
    onLayout: (Layout?) -> Unit,
    onDismiss: () -> Unit
) {
    val allKeys = remember(apps) { apps.map { it.key } }
    val initial = remember { layout?.homeKeys() ?: allKeys.toSet() }
    var sel by remember { mutableStateOf(initial) }

    fun save() {
        val all = allKeys.all { sel.contains(it) }
        if (layout == null && all) return
        var l = layout ?: defaultLayout(apps)
        for (k in allKeys) {
            val has = l.homeKeys().contains(k)
            val want = sel.contains(k)
            if (has && !want) l = l.removeApp(k) else if (!has && want) l = l.addApp(k)
        }
        onLayout(l)
    }

    AlertDialog(
        onDismissRequest = {
            save()
            onDismiss()
        },
        title = { Text("Ứng dụng trên Home") },
        confirmButton = {
            TextButton(onClick = {
                save()
                onDismiss()
            }) { Text("Xong") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { sel = allKeys.toSet() }) { Text("Tất cả") }
                TextButton(onClick = { sel = emptySet() }) { Text("Bỏ hết") }
            }
        },
        text = {
            LazyColumn(Modifier.height(420.dp)) {
                itemsIndexed(apps) { _, a ->
                    val on = sel.contains(a.key)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { sel = if (on) sel - a.key else sel + a.key }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = on,
                            onCheckedChange = { sel = if (on) sel - a.key else sel + a.key }
                        )
                        Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    )
}

/** Danh sách app đã ẩn: bỏ chọn để hiện lại. */
@Composable
fun HiddenAppsPicker(
    apps: List<AppInfo>,
    hidden: Set<String>,
    onHidden: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val hiddenApps = remember(apps, hidden) { apps.filter { hidden.contains(it.key) } }
    var still by remember { mutableStateOf(hidden) }
    AlertDialog(
        onDismissRequest = {
            onHidden(still)
            onDismiss()
        },
        title = { Text("Ứng dụng đã ẩn") },
        confirmButton = {
            TextButton(onClick = {
                onHidden(still)
                onDismiss()
            }) { Text("Xong") }
        },
        text = {
            if (hiddenApps.isEmpty()) {
                Text("Chưa ẩn ứng dụng nào. Nhấn giữ một app trong All Apps để ẩn.")
            } else {
                LazyColumn(Modifier.height(360.dp)) {
                    itemsIndexed(hiddenApps) { _, a ->
                        val on = still.contains(a.key)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { still = if (on) still - a.key else still + a.key }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { still = if (on) still - a.key else still + a.key }
                            )
                            Text(
                                a.label + (if (on) "  (đang ẩn)" else "  (sẽ hiện lại)"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    )
}
