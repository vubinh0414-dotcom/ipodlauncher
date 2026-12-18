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

    /** Số serial của profile (work/Secure Folder) khác nhau giữa các máy -> map theo thứ tự: profile phụ thứ i của file -> profile phụ thứ i của máy này. */
    private fun buildUidMap(ctx: Context, root: JSONObject): Map<Long, Long> {
        val found = sortedSetOf<Long>()
        for (f in files) {
            val o = root.optJSONObject(f) ?: continue
            val ks = o.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                if (f != "launcher" || k in SKIP_REMAP) continue
                val e = o.optJSONObject(k) ?: continue
                if (e.optString("t") != "s") continue
                val v = e.optString("v")
                RX_AT.findAll(v).forEach { m -> m.groupValues[1].toLongOrNull()?.let { if (it > 0) found.add(it) } }
                RX_PIPE.findAll(v).forEach { m -> m.groupValues[2].toLongOrNull()?.let { if (it > 0) found.add(it) } }
            }
        }
        val hist = root.optJSONArray("history")
        if (hist != null) {
            for (i in 0 until hist.length()) {
                val nk = hist.optJSONArray(i)?.optString(1) ?: continue
                RX_PIPE.findAll(nk).forEach { m -> m.groupValues[2].toLongOrNull()?.let { if (it > 0) found.add(it) } }
            }
        }
        val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        val mine = android.os.Process.myUserHandle()
        val cur = (la?.profiles ?: emptyList()).filter { it != mine }.map { uidOf(ctx, it) }.sorted()
        val map = HashMap<Long, Long>()
        found.toList().forEachIndexed { i, old -> if (i < cur.size) map[old] = cur[i] }
        return map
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
            root.optJSONArray("history")?.let { h ->
                HistoryStore.importJson(ctx, h) { remapUids(it, uidMap) }
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
