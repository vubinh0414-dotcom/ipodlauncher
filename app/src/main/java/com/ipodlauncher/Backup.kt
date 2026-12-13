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
        return root.toString(2)
    }

    /** validWidget: chỉ giữ widget còn tồn tại trên máy (id widget không mang sang máy/bản cài mới được). */
    fun restore(ctx: Context, json: String, validWidget: (Int) -> Boolean): Boolean {
        return try {
            val root = JSONObject(json)
            if (root.optString("app") != "ipod-launcher") return false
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
                            ed.putString(k, v)
                        }
                    }
                }
                ed.commit()
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
