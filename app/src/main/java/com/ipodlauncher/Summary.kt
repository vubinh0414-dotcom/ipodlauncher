package com.ipodlauncher

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Dòng tóm tắt thông báo nằm đầu danh sách (không phải điểm dừng của con trỏ). */
class DSummary(
    val id: String,
    val text: String,
    val loading: Boolean,
    val error: String,
    val onRetry: () -> Unit
) : DItem() {
    override val key: String = "sum:" + id
    override val depth: Int = 0
}

/** Trạng thái 1 bản tóm tắt (Apps hoặc Notifications). */
class SummaryBox {
    var text by mutableStateOf("")
    var loading by mutableStateOf(false)
    var error by mutableStateOf("")
    var tick by mutableStateOf(0)
}

object Summarizer {
    private const val DEFAULT_MODEL = "gemini-2.5-flash"
    private const val MAX_ITEMS = 40
    private const val MAX_CHARS = 6000

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun apiKey(ctx: Context): String = sp(ctx).getString("gem_key", "")?.trim() ?: ""
    fun setApiKey(ctx: Context, v: String) {
        sp(ctx).edit().putString("gem_key", v.trim()).apply()
    }

    fun model(ctx: Context): String =
        (sp(ctx).getString("gem_model", "") ?: "").trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }

    fun setModel(ctx: Context, v: String) {
        sp(ctx).edit().putString("gem_model", v.trim()).apply()
    }

    fun appsOn(ctx: Context): Boolean = sp(ctx).getBoolean("sum_apps", true)
    fun setAppsOn(ctx: Context, b: Boolean) {
        sp(ctx).edit().putBoolean("sum_apps", b).apply()
    }

    fun notiOn(ctx: Context): Boolean = sp(ctx).getBoolean("sum_noti", true)
    fun setNotiOn(ctx: Context, b: Boolean) {
        sp(ctx).edit().putBoolean("sum_noti", b).apply()
    }

    // ---- lọc OTP / mã xác thực: thông báo dính các dấu hiệu này không bao giờ được gửi đi ----
    private val OTP_WORDS = Regex(
        "(?<![a-z])otp(?![a-z])|mã xác (thực|minh|nhận)|mã kích hoạt|mã đăng nhập|mã bảo mật|mã một lần|mật khẩu (một lần|dùng một lần)|" +
            "verification code|security code|one[- ]?time|passcode|login code|confirmation code|your code|" +
            "\\bcode\\b|\\b2fa\\b|xác thực hai|mã pin|\\bpin\\b",
        RegexOption.IGNORE_CASE
    )
    private val OTP_ONLY = Regex("(?<![a-z])otp(?![a-z])", RegexOption.IGNORE_CASE)
    private val DIGITS = Regex("\\b\\d{4,8}\\b|\\b\\d{3}[- ]\\d{3}\\b")

    fun isSensitive(vararg parts: String): Boolean {
        val s = parts.joinToString(" ")
        if (OTP_ONLY.containsMatchIn(s)) return true
        return OTP_WORDS.containsMatchIn(s) && DIGITS.containsMatchIn(s)
    }

    /** 1 dòng đầu vào cho mô hình; null nếu là thông báo nhạy cảm (OTP). */
    fun lineOf(label: String, title: String, text: String, lines: List<String> = emptyList()): String? {
        if (isSensitive(title, text) || lines.any { isSensitive(it) }) return null
        val body = if (lines.isNotEmpty()) lines.takeLast(3).joinToString(" | ") else text
        val t = title.trim()
        val b = body.trim()
        if (t.isEmpty() && b.isEmpty()) return null
        return "[" + label + "] " + (if (t.isEmpty()) "" else t + ": ") + b.take(280)
    }

    private val cache = HashMap<String, String>()

    /** Gọi Gemini (chạy ở luồng nền). Trả về văn bản hoặc ném Exception có thông điệp dễ đọc. */
    private fun call(key: String, model: String, prompt: String, withThinkingOff: Boolean): String {
        val gen = JSONObject().put("temperature", 0.3).put("maxOutputTokens", 1024)
        if (withThinkingOff) gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            )
            .put("generationConfig", gen)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                if (code == 400 && withThinkingOff && resp.contains("thinking", ignoreCase = true)) {
                    return call(key, model, prompt, false)
                }
                val msg = try {
                    JSONObject(resp).getJSONObject("error").getString("message")
                } catch (_: Exception) {
                    resp.take(120)
                }
                throw RuntimeException("HTTP " + code + ": " + msg.take(160))
            }
            val j = JSONObject(resp)
            val parts = j.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            val out = sb.toString().trim()
            if (out.isEmpty()) throw RuntimeException("Gemini không trả về nội dung")
            return out
        } finally {
            c.disconnect()
        }
    }

    private fun prompt(lines: List<String>, kind: String): String =
        "Bạn là trợ lý tóm tắt thông báo điện thoại. Dưới đây là các thông báo " + kind + " (mỗi dòng dạng [Tên app] tiêu đề: nội dung).\n" +
            "Hãy tóm tắt bằng tiếng Việt, tối đa 4 gạch đầu dòng ngắn (mỗi dòng bắt đầu bằng \"• \"), gom theo app hoặc cuộc trò chuyện, " +
            "nêu việc quan trọng / cần phản hồi trước. Không bịa thêm, không lặp lại mã xác thực hay mật khẩu nếu có, " +
            "không dùng định dạng markdown (không **, không #).\n\nThông báo:\n" + lines.joinToString("\n")

    /** Tóm tắt [rawLines] vào [box]. Gọi từ coroutine (đã debounce ở nơi gọi). */
    suspend fun run(ctx: Context, box: SummaryBox, rawLines: List<String>, kind: String) {
        val lines = ArrayList<String>()
        var total = 0
        for (l in rawLines.take(MAX_ITEMS)) {
            if (total + l.length > MAX_CHARS) break
            lines.add(l)
            total += l.length
        }
        if (lines.isEmpty()) {
            box.text = ""
            box.error = ""
            box.loading = false
            return
        }
        val key = apiKey(ctx)
        if (key.isEmpty()) {
            box.text = ""
            box.error = "Chưa nhập Gemini API key (Cài đặt → Tóm tắt thông báo)"
            box.loading = false
            return
        }
        val model = model(ctx)
        val sig = model + "\n" + lines.joinToString("\n")
        val hit = synchronized(cache) { cache[sig] }
        if (hit != null) {
            box.text = hit
            box.error = ""
            box.loading = false
            return
        }
        box.loading = true
        box.error = ""
        try {
            val res = withContext(Dispatchers.IO) {
                call(key, model, prompt(lines, kind), model.contains("flash", ignoreCase = true))
            }
            synchronized(cache) {
                if (cache.size > 40) cache.clear()
                cache[sig] = res
            }
            box.text = res
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            box.error = "Lỗi tóm tắt: " + (e.message ?: e.javaClass.simpleName)
        } finally {
            box.loading = false
        }
    }
}

@Composable
fun SummaryRow(d: DSummary, rowMod: Modifier, pal: Palette) {
    val hasErr = d.error.isNotEmpty() && d.text.isEmpty()
    Column(
        rowMod
            .then(if (d.error.isNotEmpty()) Modifier.clickable { d.onRetry() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "✦ Tóm tắt",
                color = pal.screenFg.copy(alpha = 0.6f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            if (d.loading) {
                Text(
                    "  đang cập nhật…",
                    color = pal.screenFg.copy(alpha = 0.45f),
                    fontSize = 12.sp
                )
            }
        }
        val body = when {
            d.text.isNotEmpty() -> d.text
            hasErr -> d.error + "\n(chạm để thử lại)"
            d.loading -> "Đang tóm tắt…"
            else -> ""
        }
        if (body.isNotEmpty()) {
            Text(
                body,
                color = pal.screenFg.copy(alpha = if (hasErr) 0.6f else 0.92f),
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        if (d.text.isNotEmpty() && d.error.isNotEmpty()) {
            Text(
                d.error + " (chạm để thử lại)",
                color = pal.screenFg.copy(alpha = 0.5f),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
    Column(Modifier.fillMaxWidth().height(1.dp).background(pal.screenFg.copy(alpha = 0.12f))) {}
}
