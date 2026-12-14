package com.ipodlauncher

import org.json.JSONArray
import org.json.JSONObject

data class FolderData(val id: String, val name: String, val apps: List<String>)

/** order: "a:<appKey>" hoặc "f:<folderId>" theo thứ tự người dùng sắp xếp. */
data class Layout(val order: List<String>, val folders: List<FolderData>)

fun defaultLayout(apps: List<AppInfo>) = Layout(apps.map { "a:" + it.key }, emptyList())

fun Layout.folderKeys(): Set<String> = folders.flatMap { it.apps }.toSet()

fun Layout.homeKeys(): Set<String> =
    order.filter { it.startsWith("a:") }.map { it.substring(2) }.toSet() + folderKeys()

fun Layout.addApp(key: String): Layout =
    if (homeKeys().contains(key)) this else copy(order = order + ("a:" + key))

fun Layout.removeApp(key: String): Layout =
    Layout(order.filter { it != "a:" + key }, folders.map { it.copy(apps = it.apps - key) })

fun Layout.move(token: String, delta: Int): Layout {
    val i = order.indexOf(token)
    if (i < 0) return this
    val j = (i + delta).coerceIn(0, order.lastIndex)
    if (i == j) return this
    val l = order.toMutableList()
    l.removeAt(i)
    l.add(j, token)
    return copy(order = l)
}

/** Đặt token vào ngay trước / sau token đích (dùng khi kéo thả sắp xếp). */
fun Layout.moveTo(token: String, target: String, after: Boolean): Layout {
    val i = order.indexOf(token)
    if (i < 0 || order.indexOf(target) < 0 || token == target) return this
    val l = order.toMutableList()
    l.removeAt(i)
    val j = l.indexOf(target)
    l.add(if (after) j + 1 else j, token)
    return copy(order = l)
}

fun Layout.newFolder(name: String, key: String): Layout {
    val id = System.currentTimeMillis().toString()
    val idx = order.indexOf("a:" + key)
    val l = order.filter { it != "a:" + key }.toMutableList()
    l.add(if (idx < 0) l.size else idx.coerceAtMost(l.size), "f:" + id)
    val fs = folders.map { it.copy(apps = it.apps - key) } + FolderData(id, name, listOf(key))
    return Layout(l, fs)
}

fun Layout.addToFolder(folderId: String, key: String): Layout {
    val fs = folders.map { f ->
        if (f.id == folderId) f.copy(apps = (f.apps - key) + key) else f.copy(apps = f.apps - key)
    }
    return Layout(order.filter { it != "a:" + key }, fs)
}

fun Layout.outOfFolder(folderId: String, key: String): Layout {
    val fs = folders.map { f -> if (f.id == folderId) f.copy(apps = f.apps - key) else f }
    val l = order.toMutableList()
    val i = l.indexOf("f:" + folderId)
    l.add(if (i < 0) l.size else i + 1, "a:" + key)
    return Layout(l, fs)
}

fun Layout.renameFolder(folderId: String, name: String): Layout =
    copy(folders = folders.map { if (it.id == folderId) it.copy(name = name) else it })

fun Layout.deleteFolder(folderId: String): Layout {
    val f = folders.firstOrNull { it.id == folderId } ?: return this
    val l = ArrayList<String>()
    for (t in order) {
        if (t == "f:" + folderId) f.apps.forEach { l.add("a:" + it) } else l.add(t)
    }
    return Layout(l, folders.filter { it.id != folderId })
}

fun Layout.toJson(): String {
    val o = JSONObject()
    o.put("order", JSONArray(order))
    val fo = JSONArray()
    for (f in folders) {
        fo.put(
            JSONObject()
                .put("id", f.id)
                .put("name", f.name)
                .put("apps", JSONArray(f.apps))
        )
    }
    o.put("folders", fo)
    return o.toString()
}

fun layoutFromJson(s: String?): Layout? {
    if (s == null) return null
    return try {
        val o = JSONObject(s)
        val oa = o.getJSONArray("order")
        val order = (0 until oa.length()).map { oa.getString(it) }
        val fa = o.getJSONArray("folders")
        val folders = (0 until fa.length()).map { i ->
            val fo = fa.getJSONObject(i)
            val aa = fo.getJSONArray("apps")
            FolderData(
                fo.getString("id"),
                fo.getString("name"),
                (0 until aa.length()).map { aa.getString(it) }
            )
        }
        Layout(order, folders)
    } catch (e: Exception) {
        null
    }
}

// ---------- mục hiển thị ----------

sealed class ListEntry
class AppEntry(val app: AppInfo) : ListEntry()
class FolderEntry(val id: String, val name: String, val apps: List<AppInfo>) : ListEntry()

fun entriesHome(apps: List<AppInfo>, layout: Layout?): List<ListEntry> {
    if (layout == null) return apps.map { AppEntry(it) }
    val byKey = apps.associateBy { it.key }
    val folderMap = layout.folders.associateBy { it.id }
    val inFolder = layout.folderKeys()
    val out = ArrayList<ListEntry>()
    for (t in layout.order) {
        if (t.startsWith("a:")) {
            val k = t.substring(2)
            if (!inFolder.contains(k)) byKey[k]?.let { out.add(AppEntry(it)) }
        } else if (t.startsWith("f:")) {
            folderMap[t.substring(2)]?.let { f ->
                out.add(FolderEntry(f.id, f.name, f.apps.mapNotNull { byKey[it] }))
            }
        }
    }
    return out
}

/** All Apps: luôn theo ABC; thư mục xen vào theo tên. */
fun entriesAll(apps: List<AppInfo>, layout: Layout?): List<ListEntry> {
    if (layout == null || layout.folders.isEmpty()) return apps.map { AppEntry(it) }
    val byKey = apps.associateBy { it.key }
    val inFolder = layout.folderKeys()
    val list = ArrayList<Pair<String, ListEntry>>()
    for (a in apps) {
        if (!inFolder.contains(a.key)) list.add(Pair(a.label.lowercase(), AppEntry(a)))
    }
    for (f in layout.folders) {
        list.add(Pair(f.name.lowercase(), FolderEntry(f.id, f.name, f.apps.mapNotNull { byKey[it] })))
    }
    return list.sortedBy { it.first }.map { it.second }
}

fun latestNotif(e: ListEntry, notifs: Map<String, List<NotifItem>>): Long = when (e) {
    is AppEntry -> notifs[e.app.nkey]?.firstOrNull()?.time ?: -1L
    is FolderEntry -> e.apps.maxOfOrNull { notifs[it.nkey]?.firstOrNull()?.time ?: -1L } ?: -1L
}

fun hasMedia(e: ListEntry, notifs: Map<String, List<NotifItem>>): Boolean = when (e) {
    is AppEntry -> notifs[e.app.nkey]?.any { it.isMedia } == true
    is FolderEntry -> e.apps.any { a -> notifs[a.nkey]?.any { it.isMedia } == true }
}

/**
 * Chỉ dùng cho Home: app đang phát media nổi lên trước (kể cả khi app khác có thông báo mới hơn),
 * rồi tới mục có thông báo (mới nhất ở trên), rồi phần còn lại. App ghim (floatPinned) vẫn nằm trên cả media.
 */
fun floatNotified(entries: List<ListEntry>, notifs: Map<String, List<NotifItem>>): List<ListEntry> {
    val media = entries.filter { hasMedia(it, notifs) }
        .sortedByDescending { latestNotif(it, notifs) }
    val withN = entries.filter { !hasMedia(it, notifs) && latestNotif(it, notifs) >= 0L }
        .sortedByDescending { latestNotif(it, notifs) }
    val rest = entries.filter { !hasMedia(it, notifs) && latestNotif(it, notifs) < 0L }
    return media + withN + rest
}

/** App ghim luôn nằm trên cùng (cái ghim sau cùng ở trên cùng), trên cả app có thông báo. */
fun floatPinned(entries: List<ListEntry>, pinned: List<String>): List<ListEntry> {
    if (pinned.isEmpty()) return entries
    val top = ArrayList<ListEntry>()
    for (k in pinned) {
        entries.firstOrNull { it is AppEntry && it.app.key == k }?.let { if (!top.contains(it)) top.add(it) }
    }
    if (top.isEmpty()) return entries
    return top + entries.filter { !top.contains(it) }
}

sealed class DItem {
    abstract val key: String
    abstract val depth: Int
}

class DApp(val app: AppInfo, val folderId: String?, override val depth: Int) : DItem() {
    val expandKey: String = "a:" + app.key + "|" + (folderId ?: "")
    override val key: String = expandKey
}

class DFolder(val id: String, val name: String, val apps: List<AppInfo>) : DItem() {
    override val depth: Int = 0
    val expandKey: String = "f:" + id
    override val key: String = expandKey
}

class DNotif(
    val app: AppInfo,
    val n: NotifItem,
    val folderId: String?,
    override val depth: Int
) : DItem() {
    override val key: String = "n:" + app.key + "|" + (folderId ?: "") + "|" + n.key
}

/** Widget gắn vào app: nằm dưới các thông báo của app, chỉ hiện khi app đang mở (bấm nút tròn). Không phải điểm dừng của vòng tròn. */
class DWidget(
    val app: AppInfo,
    val w: WidgetItem,
    val folderId: String?,
    override val depth: Int
) : DItem() {
    override val key: String = "w:" + app.key + "|" + (folderId ?: "") + "|" + w.id
}

fun folderNotifCount(f: DFolder, notifs: Map<String, List<NotifItem>>): Int =
    f.apps.sumOf { notifs[it.nkey]?.size ?: 0 }

fun buildDisplay(
    entries: List<ListEntry>,
    expanded: Set<String>,
    notifs: Map<String, List<NotifItem>>,
    widgets: Map<String, List<WidgetItem>> = emptyMap()
): List<DItem> {
    val out = ArrayList<DItem>()
    for (e in entries) {
        when (e) {
            is AppEntry -> {
                val d = DApp(e.app, null, 0)
                out.add(d)
                if (expanded.contains(d.expandKey)) {
                    notifs[e.app.nkey]?.forEach { n -> out.add(DNotif(e.app, n, null, 1)) }
                    widgets[e.app.nkey]?.forEach { w -> out.add(DWidget(e.app, w, null, 1)) }
                }
            }
            is FolderEntry -> {
                val f = DFolder(e.id, e.name, e.apps)
                out.add(f)
                if (expanded.contains(f.expandKey)) {
                    for (a in e.apps) {
                        val d = DApp(a, e.id, 1)
                        out.add(d)
                        if (expanded.contains(d.expandKey)) {
                            notifs[a.nkey]?.forEach { n -> out.add(DNotif(a, n, e.id, 2)) }
                            widgets[a.nkey]?.forEach { w -> out.add(DWidget(a, w, e.id, 2)) }
                        }
                    }
                }
            }
        }
    }
    return out
}

// ---------- thao tác thư mục bổ sung ----------

fun Layout.mergeIntoFolder(targetKey: String, draggedKey: String, name: String): Layout {
    val l1 = newFolder(name, targetKey)
    val id = l1.folders.last().id
    return l1.addToFolder(id, draggedKey)
}

fun Layout.createFolderWith(keys: List<String>, name: String): Layout {
    if (keys.isEmpty()) return this
    var l = newFolder(name, keys[0])
    val id = l.folders.last().id
    for (k in keys.drop(1)) l = l.addToFolder(id, k)
    return l
}

/** Thêm nguyên 1 thư mục (từ layout khác) vào layout này. */
fun Layout.addFolderCopy(name: String, keys: List<String>): Layout {
    val id = System.currentTimeMillis().toString()
    val rest = Layout(
        order.filter { t -> !(t.startsWith("a:") && keys.contains(t.substring(2))) },
        folders.map { f -> f.copy(apps = f.apps.filter { k -> !keys.contains(k) }) }
    )
    return Layout(rest.order + ("f:" + id), rest.folders + FolderData(id, name, keys))
}
