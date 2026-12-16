package com.ipodlauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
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

    private var app: AppInfo? = null
    private var bounds: Rect? = null
    private var target: Rect? = null
    private var relaunch: (() -> Unit)? = null
    private var corrected = false
    private var seen = false
    private var launchedAt = 0L

    /** Có cửa sổ nổi đã xác nhận + Trợ năng đang bật: vành tròn sẽ cuộn cửa sổ đó thay vì danh sách. */
    val active: Boolean
        get() = pkg != null && seen && LauncherAccessibility.instance != null

    val hasPopup: Boolean
        get() = pkg != null && seen

    fun onLaunched(a: AppInfo, want: Rect, again: () -> Unit) {
        app = a
        pkg = a.component.packageName
        target = want
        relaunch = again
        corrected = false
        seen = false
        bounds = null
        launchedAt = SystemClock.uptimeMillis()
    }

    fun clear() {
        pkg = null
        app = null
        seen = false
        bounds = null
        target = null
        relaunch = null
    }

    /** Gọi định kỳ khi đang có cửa sổ nổi: cập nhật vị trí, hoặc xoá khi cửa sổ đã đóng. */
    fun poll() {
        val p = pkg ?: return
        val acc = LauncherAccessibility.instance ?: return
        val b = acc.popupBounds(p)
        if (b != null) {
            bounds = b
            seen = true
            // Cửa sổ hiện sai chỗ / sai cỡ (app tự mở lại activity, hệ thống nhớ vị trí cũ...): mở lại 1 lần với đúng toạ độ
            val t = target
            if (!corrected && t != null) {
                val tol = 90
                if (Math.abs(b.left - t.left) > tol || Math.abs(b.top - t.top) > tol ||
                    Math.abs(b.right - t.right) > tol || Math.abs(b.bottom - t.bottom) > tol
                ) {
                    corrected = true
                    relaunch?.invoke()
                }
            }
        } else if (seen || SystemClock.uptimeMillis() - launchedAt > 6000L) {
            clear()
        }
    }

    /** steps > 0 (xoay thuận) = cuộn nội dung xuống. */
    fun scroll(steps: Int, density: Float) {
        val b = bounds ?: return
        LauncherAccessibility.instance?.scrollPopup(b, -steps * 56f * density)
    }

    /** Cuộn nội dung cửa sổ nổi lên đầu. */
    fun scrollToTop() {
        val p = pkg ?: return
        val b = bounds ?: return
        LauncherAccessibility.instance?.scrollPopupToTop(p, b)
    }

    fun close() {
        val p = pkg ?: return
        LauncherAccessibility.instance?.closePopup(p)
    }

    /** Đưa app đang popup ra toàn màn hình. */
    fun fullscreen(ctx: Context) {
        val a = app ?: return
        launchAppFullscreen(ctx, a)
        clear()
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
        // Chỉ trượt trong dải giữa cửa sổ (28% - 72% chiều cao): ngón tay không bao giờ đặt xuống thanh menu dưới / thanh tiêu đề
        val h = b.height().toFloat()
        val top = b.top + 0.28f * h
        val bot = b.top + 0.72f * h
        if (top >= bot) {
            pendingDy = 0f
            return
        }
        val down = pendingDy > 0f // ngón tay đi xuống
        val s = stroke
        if (s == null) {
            // nét mới mà quãng trượt nhỏ hơn ngưỡng kéo của Android sẽ thành 1 cú chạm (vd bấm trúng ô địa chỉ của Chrome): bỏ phần dư
            if (abs(pendingDy) < 30f * density) {
                pendingDy = 0f
                return
            }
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

    private var flingsLeft = 0

    /** Dự phòng khi app không cho Trợ năng cuộn: vuốt nhanh xuống nhiều lần để về đầu. */
    fun flingToTop(bounds: Rect) {
        b.set(bounds)
        pendingDy = 0f
        handler.removeCallbacks(liftRun)
        if (stroke != null) lift()
        flingsLeft = 7
        handler.postDelayed({ doFling() }, 150)
    }

    private fun doFling() {
        if (flingsLeft <= 0) return
        if (busy || stroke != null) {
            handler.postDelayed({ doFling() }, 100)
            return
        }
        flingsLeft--
        val h = b.height().toFloat()
        val path = Path()
        path.moveTo(b.exactCenterX(), b.top + 0.28f * h)
        path.lineTo(b.exactCenterX(), b.top + 0.72f * h)
        busy = true
        val ok = svc.dispatchGesture(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
                .build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    busy = false
                    handler.postDelayed({ doFling() }, 120)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    busy = false
                }
            },
            handler
        )
        if (!ok) busy = false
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
