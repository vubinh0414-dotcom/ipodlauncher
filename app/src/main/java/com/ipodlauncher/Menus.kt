package com.ipodlauncher

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class MenuItem(val label: String, val onClick: () -> Unit)

/**
 * Menu nhấn giữ.
 * kind: 0 = danh sách Home, 1 = All Apps, 2 = kết quả tìm kiếm.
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
    onDismiss: () -> Unit
) {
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

    val items = ArrayList<MenuItem>()
    if (stage == "root") {
        if (app != null) {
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
                items.add(MenuItem("Thêm vào thư mục…") { stage = "pickFolder" })
                items.add(MenuItem("Tạo thư mục mới…") {
                    name = ""
                    stage = "newFolder"
                })
            }
        } else if (target is DFolder) {
            items.add(MenuItem("Đổi tên…") { stage = "rename" })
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        confirmButton = {
            if (stage == "newFolder" || stage == "rename") {
                TextButton(onClick = {
                    val n = if (name.isBlank()) "Thư mục" else name.trim()
                    if (stage == "newFolder" && app != null) {
                        done(ctxLayout.newFolder(n, app.key))
                    } else if (stage == "rename" && target is DFolder) {
                        done(ctxLayout.renameFolder(target.id, n))
                    }
                }) { Text("OK") }
            }
        },
        dismissButton = {
            TextButton(onClick = { back() }) {
                Text(if (stage == "root") "Đóng" else "‹ Quay lại")
            }
        },
        text = {
            if (stage == "newFolder" || stage == "rename") {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Tên thư mục") },
                    keyboardOptions = KeyboardOptions.Default
                )
            } else {
                LazyColumn(Modifier.height(if (items.size > 6) 340.dp else (items.size * 50 + 8).dp)) {
                    itemsIndexed(items) { _, it ->
                        Text(
                            it.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { it.onClick() }
                                .padding(vertical = 13.dp, horizontal = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    )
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
