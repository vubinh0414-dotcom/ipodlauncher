package com.ipodlauncher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** Sao lưu / khôi phục toàn bộ cài đặt (theme, nút, thư mục, layout Home, ẩn app, widget...) ra 1 file JSON. */
object Backup {
    private val files = listOf("launcher", "stats")

    private fun dump(sp: SharedPreferences): JSONObject {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    fun export(ctx: Context): String {
        val root = JSONObject()
        root.put("app", "ipod-launcher")
        root.put("version", 1)
        for (f in files) {
            root.put(f, dump(ctx.getSharedPreferences(f, Context.MODE_PRIVATE)))
        }
        root.put("history", HistoryStore.exportJson(ctx))
        return root.toString(2)
    }

    private val SKIP_REMAP = setOf("pinned_notifs", "pinned_data")
    private val RX_AT = Regex("@(\\d+)(?![\\w])")
    private val RX_PIPE = Regex("(\\b[A-Za-z][\\w$]*(?:\\.[\\w$]+)+)\\|(\\d+)(?![\\w])")

    private val RX_PKG_AT = Regex("([A-Za-z][\\w$]*(?:\\.[\\w$]+)+)/[^@\"\\s;,|]*@(\\d+)(?![\\w])")

    /**
     * Số serial của profile (work / Secure Folder) khác nhau giữa các máy -> ghép profile cũ với profile mới
     * theo mức trùng bộ app: profile cũ dùng các gói nào (đọc từ chính file backup) so với gói đang cài ở từng profile của máy này.
     * Profile còn lại không có app trùng thì ghép theo thứ tự số hiệu.
     */
    private fun buildUidMap(ctx: Context, root: JSONObject): Map<Long, Long> {
        val oldPk = sortedMapOf<Long, MutableSet<String>>()
        fun add(uid: Long?, pkg: String) {
            if (uid != null && uid > 0) oldPk.getOrPut(uid) { HashSet() }.add(pkg)
        }
        fun scan(v: String) {
            RX_PKG_AT.findAll(v).forEach { m -> add(m.groupValues[2].toLongOrNull(), m.groupValues[1]) }
            RX_PIPE.findAll(v).forEach { m -> add(m.groupValues[2].toLongOrNull(), m.groupValues[1]) }
            RX_AT.findAll(v).forEach { m -> add(m.groupValues[1].toLongOrNull(), "") }
        }
        for (f in files) {
            if (f != "launcher") continue
            val o = root.optJSONObject(f) ?: continue
            val ks = o.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                if (k in SKIP_REMAP) continue
                val e = o.optJSONObject(k) ?: continue
                if (e.optString("t") != "s") continue
                scan(e.optString("v"))
            }
        }
        val hist = root.optJSONArray("history")
        if (hist != null) {
            for (i in 0 until hist.length()) {
                val nk = hist.optJSONArray(i)?.optString(1) ?: continue
                scan(nk)
            }
        }
        val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        val mine = android.os.Process.myUserHandle()
        val curPk = sortedMapOf<Long, Set<String>>()
        for (u in (la?.profiles ?: emptyList())) {
            if (u == mine) continue
            val pk = try {
                la!!.getActivityList(null, u).map { it.componentName.packageName }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
            curPk[uidOf(ctx, u)] = pk
        }
        val map = HashMap<Long, Long>()
        val usedNew = HashSet<Long>()
        // 1) ghép theo số gói trùng nhiều nhất
        val pairs = ArrayList<Triple<Int, Long, Long>>()
        for ((o, os) in oldPk) for ((n, ns) in curPk) {
            val sc = os.count { it.isNotEmpty() && it in ns }
            if (sc > 0) pairs.add(Triple(sc, o, n))
        }
        for ((_, o, n) in pairs.sortedByDescending { it.first }) {
            if (o in map || n in usedNew) continue
            map[o] = n
            usedNew.add(n)
        }
        // 2) còn lại ghép theo thứ tự
        val restOld = oldPk.keys.filter { it !in map }
        val restNew = curPk.keys.filter { it !in usedNew }
        restOld.forEachIndexed { i, o -> if (i < restNew.size) map[o] = restNew[i] }
        return map
    }

    /** Kết quả khớp app của lần restore gần nhất (để hiện cho người dùng). */
    @Volatile
    var report: String = ""

    /** Báo cáo đầy đủ (hiện trong hộp thoại, có nút sao chép). */
    @Volatile
    var detail: String = ""

    private val RX_UID_END = Regex("@(\\d+)$")
    private fun baseOf(k: String) = RX_UID_END.replace(k, "")
    private fun uidOfKey(k: String) = RX_UID_END.find(k)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    /**
     * Sau restore: khoá app nào trong Home / All Apps / ghim / ẩn không khớp app đang cài thì ghép lại theo gói + activity
     * (ghép với bản cài chưa được dùng, theo thứ tự profile) -> không phụ thuộc số hiệu profile cũ.
     * Trả về chuỗi báo cáo.
     */
    fun reconcile(ctx: Context, apps: List<AppInfo>): String {
        val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val have = apps.map { it.key }.toSet()
        val byBase = apps.groupBy { baseOf(it.key) }
        val lh = layoutFromJson(sp.getString("layout_home", null))
        val la = layoutFromJson(sp.getString("layout_all", null))
        fun lines(k: String) = (sp.getString(k, "") ?: "").split("\n").filter { it.isNotBlank() }
        val pinned = lines("pinned_apps")
        val hidden = lines("hidden")
        val refs = LinkedHashSet<String>()
        for (l in listOf(lh, la)) {
            if (l == null) continue
            l.order.filter { it.startsWith("a:") }.forEach { refs.add(it.substring(2)) }
            l.folders.forEach { refs.addAll(it.apps) }
        }
        refs.addAll(pinned)
        refs.addAll(hidden)
        val map = HashMap<String, String>()
        val claimed = refs.filter { it in have }.toHashSet()
        val missing = refs.filter { it !in have }
        for ((base, unres) in missing.groupBy { baseOf(it) }) {
            val cands = byBase[base] ?: continue
            val free = cands.map { it.key }.filter { it !in claimed }.sortedBy { uidOfKey(it) }
            unres.sortedBy { uidOfKey(it) }.forEachIndexed { i, k ->
                if (i < free.size) {
                    map[k] = free[i]
                    claimed.add(free[i])
                }
            }
        }
        // Vòng 2: cùng gói nhưng khác tên activity giữa 2 máy -> ghép theo gói (bỏ qua shortcut)
        val pkgMissing = missing.filter { it !in map && !it.startsWith("s:") }
        for ((pkg, unres) in pkgMissing.groupBy { baseOf(it).substringBefore('/') }) {
            val free = apps.filter { it.shortcutId == null && it.component.packageName == pkg && it.key !in claimed }
                .map { it.key }.sortedBy { uidOfKey(it) }
            unres.sortedBy { uidOfKey(it) }.forEachIndexed { i, k ->
                if (i < free.size) {
                    map[k] = free[i]
                    claimed.add(free[i])
                }
            }
        }
        if (map.isNotEmpty()) {
            fun m(k: String) = map[k] ?: k
            fun fix(l: Layout) = Layout(
                l.order.map { if (it.startsWith("a:")) "a:" + m(it.substring(2)) else it },
                l.folders.map { f -> f.copy(apps = f.apps.map { m(it) }) }
            )
            val ed = sp.edit()
            if (lh != null) ed.putString("layout_home", fix(lh).toJson())
            if (la != null) ed.putString("layout_all", fix(la).toJson())
            if (pinned.isNotEmpty()) ed.putString("pinned_apps", pinned.joinToString("\n") { m(it) })
            if (hidden.isNotEmpty()) ed.putString("hidden", hidden.joinToString("\n") { m(it) })
            ed.commit()
        }
        val leftKeys = missing.filter { it !in map }
        detail = "Đã ghép lại " + map.size + " / " + missing.size + " khoá app không khớp.\n\n" +
            "Chưa ghép được (" + leftKeys.size + "):\n" + leftKeys.joinToString("\n") +
            "\n\nĐã ghép:\n" + map.entries.joinToString("\n") { it.key + "  ->  " + it.value }
        val left = missing.filter { it !in map }.map { baseOf(it).removePrefix("s:").substringBefore('/') }.distinct()
        return "Đã ghép lại " + map.size + " app" +
            (if (left.isEmpty()) "" else ". Chưa thấy trên máy này (" + left.size + "): " + left.take(6).joinToString(", "))
    }

    private fun remapUids(v: String, map: Map<Long, Long>): String {
        if (map.isEmpty() || map.all { it.key == it.value }) return v
        var r = RX_AT.replace(v) { m ->
            val n = m.groupValues[1].toLongOrNull()
            "@" + (if (n != null) (map[n] ?: n) else m.groupValues[1])
        }
        r = RX_PIPE.replace(r) { m ->
            val n = m.groupValues[2].toLongOrNull()
            m.groupValues[1] + "|" + (if (n != null) (map[n] ?: n) else m.groupValues[2])
        }
        return r
    }

    /** validWidget: chỉ giữ widget còn tồn tại trên máy (id widget không mang sang máy/bản cài mới được). */
    fun restore(ctx: Context, json: String, validWidget: (Int) -> Boolean): Boolean {
        return try {
            val root = JSONObject(json)
            if (root.optString("app") != "ipod-launcher") return false
            val uidMap = buildUidMap(ctx, root)
            for (f in files) {
                val o = root.optJSONObject(f) ?: continue
                val ed = ctx.getSharedPreferences(f, Context.MODE_PRIVATE).edit()
                ed.clear()
                val ks = o.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    val e = o.getJSONObject(k)
                    when (e.getString("t")) {
                        "b" -> ed.putBoolean(k, e.getBoolean("v"))
                        "i" -> ed.putInt(k, e.getInt("v"))
                        "l" -> ed.putLong(k, e.getLong("v"))
                        "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                        "s" -> {
                            var v = e.getString("v")
                            if (f == "launcher" && k == "widgets") {
                                v = v.split(";").filter { part ->
                                    val id = part.split(":").getOrNull(0)?.toIntOrNull()
                                    id != null && validWidget(id)
                                }.joinToString(";")
                            }
                            if (f == "launcher" && k !in SKIP_REMAP) v = remapUids(v, uidMap)
                            ed.putString(k, v)
                        }
                    }
                }
                ed.commit()
            }
            report = try {
                reconcile(ctx, loadApps(ctx))
            } catch (e: Exception) {
                ""
            }
            root.optJSONArray("history")?.let { h ->
                val c = ctx.applicationContext
                Thread { HistoryStore.importJson(c, h) { remapUids(it, uidMap) } }.start()
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
