package com.ipodlauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/**
 * Cửa sổ nổi (pop-up) vừa mở từ chế độ iPod: theo dõi cửa sổ còn không, cuộn nội dung bằng vành tròn
 * và đóng cửa sổ (qua dịch vụ Trợ năng).
 */
object PopupCtl {
    /** Gói app đang mở dạng cửa sổ nổi (null = không có). */
    var pkg by mutableStateOf<String?>(null)
        private set

    private var bounds: Rect? = null
    private var seen = false
    private var launchedAt = 0L

    /** Có cửa sổ nổi đã xác nhận + Trợ năng đang bật: vành tròn sẽ cuộn cửa sổ đó thay vì danh sách. */
    val active: Boolean
        get() = pkg != null && seen && LauncherAccessibility.instance != null

    val hasPopup: Boolean
        get() = pkg != null && seen

    fun onLaunched(p: String) {
        pkg = p
        seen = false
        bounds = null
        launchedAt = SystemClock.uptimeMillis()
    }

    /** Gọi định kỳ khi đang có cửa sổ nổi: cập nhật vị trí, hoặc xoá khi cửa sổ đã đóng. */
    fun poll() {
        val p = pkg ?: return
        val acc = LauncherAccessibility.instance ?: return
        val b = acc.popupBounds(p)
        if (b != null) {
            bounds = b
            seen = true
        } else if (seen || SystemClock.uptimeMillis() - launchedAt > 6000L) {
            pkg = null
            seen = false
            bounds = null
        }
    }

    /** steps > 0 (xoay thuận) = cuộn nội dung xuống. */
    fun scroll(steps: Int, density: Float) {
        val b = bounds ?: return
        LauncherAccessibility.instance?.scrollPopup(b, -steps * 56f * density)
    }

    fun close() {
        val p = pkg ?: return
        LauncherAccessibility.instance?.closePopup(p)
    }
}

/**
 * Cuộn mượt bằng 1 nét vuốt liên tục: mỗi bước xoay nối thêm 1 đoạn vào nét đang giữ (willContinue),
 * ngừng xoay một lúc thì nhấc ngón. Hết chỗ trượt trong cửa sổ thì nhấc ngón và bắt đầu lại ở đầu bên kia.
 */
class PopupScroller(private val svc: AccessibilityService, private val handler: Handler) {
    private var pendingDy = 0f
    private var stroke: GestureDescription.StrokeDescription? = null
    private var busy = false
    private var curX = 0f
    private var curY = 0f
    private val b = Rect()
    private val density = svc.resources.displayMetrics.density
    private val liftRun = object : Runnable {
        override fun run() {
            if (pendingDy != 0f || busy) handler.postDelayed(this, 80) else lift()
        }
    }

    fun add(dy: Float, bounds: Rect) {
        b.set(bounds)
        pendingDy = (pendingDy + dy).coerceIn(-900f * density, 900f * density)
        handler.removeCallbacks(liftRun)
        handler.postDelayed(liftRun, 160)
        pump()
    }

    private fun pump() {
        if (busy || pendingDy == 0f) return
        val margin = 28f * density
        val top = b.top + margin
        val bot = b.bottom - margin
        if (top >= bot) {
            pendingDy = 0f
            return
        }
        val down = pendingDy > 0f // ngón tay đi xuống
        val s = stroke
        if (s == null) {
            curX = b.exactCenterX()
            curY = if (down) top else bot
        }
        val room = if (down) bot - curY else curY - top
        if (room < 4f * density) {
            if (s != null) lift() // hết chỗ: nhấc ngón, xong sẽ tự bắt đầu lại ở đầu bên kia
            else pendingDy = 0f
            return
        }
        val cap = minOf(160f * density, room)
        val seg = pendingDy.coerceIn(-cap, cap)
        val path = Path()
        path.moveTo(curX, curY)
        path.lineTo(curX, curY + seg)
        val dur = (abs(seg) / (1.2f * density)).toLong().coerceIn(20L, 140L)
        val st = if (s == null) {
            GestureDescription.StrokeDescription(path, 0L, dur, true)
        } else {
            s.continueStroke(path, 0L, dur, true)
        }
        busy = true
        val ok = svc.dispatchGesture(
            GestureDescription.Builder().addStroke(st).build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    busy = false
                    pump()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    busy = false
                    stroke = null
                }
            },
            handler
        )
        if (ok) {
            stroke = st
            curY += seg
            pendingDy -= seg
        } else {
            busy = false
            stroke = null
            pendingDy = 0f
        }
    }

    private fun lift() {
        val s = stroke ?: return
        if (busy) {
            handler.postDelayed(liftRun, 50)
            return
        }
        val path = Path()
        path.moveTo(curX, curY)
        val st = s.continueStroke(path, 0L, 50L, false)
        busy = true
        val ok = svc.dispatchGesture(
            GestureDescription.Builder().addStroke(st).build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    busy = false
                    stroke = null
                    pump()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    busy = false
                    stroke = null
                }
            },
            handler
        )
        if (!ok) {
            busy = false
            stroke = null
        }
    }
}

fun findPopupWindow(svc: AccessibilityService, pkg: String): AccessibilityWindowInfo? {
    try {
        for (w in svc.windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = w.root ?: continue
            if (root.packageName?.toString() == pkg) return w
        }
    } catch (_: Throwable) {
    }
    return null
}
