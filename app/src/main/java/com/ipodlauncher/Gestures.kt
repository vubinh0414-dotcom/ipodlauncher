package com.ipodlauncher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputScope

/** Trạng thái kéo-thả một dòng app (để gộp thành thư mục). */
class DragCtl {
    var item by mutableStateOf<DItem?>(null)
    var pos by mutableStateOf(Offset.Zero)
    var hover by mutableStateOf<String?>(null)
    val bounds = HashMap<String, Rect>()
}

class RowCb(
    val onTap: (Rect) -> Unit,
    val onHold: () -> Unit,
    val onDragStart: () -> Unit,
    val onMove: (Offset) -> Unit,
    val onEnd: (Boolean) -> Unit
)

fun findHover(drag: DragCtl, display: List<DItem>, selfKey: String, p: Offset): String? {
    for (d in display) {
        if (d.key == selfKey) continue
        if (d !is DApp && d !is DFolder) continue
        val b = drag.bounds[d.key] ?: continue
        if (p.x >= b.left && p.x <= b.right && p.y >= b.top && p.y <= b.bottom) return d.key
    }
    return null
}

/**
 * Chạm = onTap. Giữ yên = onHold (hiện menu). Giữ rồi kéo = onDragStart, onMove...
 * onEnd(moved) khi nhả tay.
 */
suspend fun PointerInputScope.rowGestures(
    onTap: () -> Unit,
    onHold: () -> Unit,
    onDragStart: () -> Unit,
    onMove: (Offset) -> Unit,
    onEnd: (Boolean) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var held = false
        try {
            val up = withTimeout(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation()
            }
            if (up != null) {
                up.consume()
                onTap()
            }
        } catch (e: PointerEventTimeoutCancellationException) {
            held = true
        }
        if (!held) return@awaitEachGesture

        onHold()
        var moved = false
        val slop = viewConfiguration.touchSlop * 1.5f
        while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.first()
            if (!ch.pressed) {
                onEnd(moved)
                break
            }
            if (!moved && (ch.position - down.position).getDistance() > slop) {
                moved = true
                onDragStart()
            }
            if (moved) {
                ch.consume()
                onMove(ch.position)
            }
        }
    }
}
