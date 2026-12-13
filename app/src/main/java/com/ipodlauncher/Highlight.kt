package com.ipodlauncher

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Một "điểm dừng" của con trỏ vòng tròn: dòng (sub = -1) hoặc một nút chức năng của thông báo (sub >= 0). */
class Stop(val item: DItem, val sub: Int)

/** Trạng thái ô trả lời nhanh của thông báo (dùng chung để vòng tròn cũng mở được ô trả lời). */
class ReplyCtl {
    var key by mutableStateOf<String?>(null)
    var idx by mutableIntStateOf(-1)

    fun toggle(k: String, i: Int) {
        if (key == k && idx == i) close() else {
            key = k
            idx = i
        }
    }

    fun close() {
        key = null
        idx = -1
    }
}

/** Vị trí [top, bottom] (px, toạ độ trong danh sách) của vạch xanh. */
class BarRect(val top: Float, val bottom: Float)

/**
 * Vạch xanh highlight dạng "vị trí", không dính vào dòng:
 * khi danh sách phải trôi để con trỏ tới dòng mới (sang trang), vạch đứng yên ở mép trên / mép dưới,
 * chỉ có icon + chữ trôi qua. Khi không có trôi do vòng tròn thì vạch bám theo dòng đang chọn
 * (nên vuốt tay cuộn danh sách vẫn kéo vạch đi theo dòng như bình thường).
 */
class HlCtl {
    /** Khoá lazy của dòng đang chọn, chỉ số lazy của nó, và nút chức năng đang trỏ (-1 = cả dòng). */
    var selKey by mutableStateOf<String?>(null)
    var selIdx by mutableIntStateOf(-1)
    var sub by mutableIntStateOf(-1)

    /** Đang trôi do vòng tròn: vạch đứng yên tại [fixedTop, fixedTop + fixedH]. */
    var fixed by mutableStateOf(false)
    var fixedTop by mutableFloatStateOf(0f)
    var fixedH by mutableFloatStateOf(0f)

    /** Đánh số lần cuộn do vòng tròn, để lần cuộn cũ bị huỷ không tắt nhầm trạng thái của lần mới. */
    var runId = 0

    // chiều cao phần thân / phần nút của từng thông báo (đo khi layout)
    val bodyH = HashMap<String, Int>()
    val actH = HashMap<String, Int>()
    private var geoTick by mutableIntStateOf(0)

    fun setBody(k: String, v: Int) {
        if (bodyH[k] != v) {
            bodyH[k] = v
            geoTick++
        }
    }

    fun setAct(k: String, v: Int) {
        if (actH[k] != v) {
            actH[k] = v
            geoTick++
        }
    }

    /** Vạch cho dòng + điểm dừng đang chọn tại thời điểm hiện tại (null nếu dòng đang ngoài màn hình). */
    fun currentRect(state: LazyListState): BarRect? {
        val k = selKey ?: return null
        if (geoTick < 0) return null
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selIdx } ?: return null
        var top = info.offset.toFloat()
        var h = info.size.toFloat()
        val bh = bodyH[k] ?: 0
        val ah = actH[k] ?: 0
        if (bh > 0) {
            if (sub < 0) {
                h = bh.toFloat()
            } else if (ah > 0) {
                top += bh
                h = ah.toFloat()
            }
        }
        return BarRect(top, top + h)
    }

    fun rect(state: LazyListState): BarRect? {
        if (selKey == null || geoTick < 0) return null
        if (fixed) return BarRect(fixedTop, fixedTop + fixedH)
        return currentRect(state)
    }
}

/**
 * Tâm của phần dòng (từ subTop, cao subH; subH <= 0 nghĩa là cả dòng) có nằm trong vạch xanh không.
 * Dùng để đổi màu chữ: chữ nào đang trôi qua vạch thì thành chữ trắng.
 */
fun HlCtl.covers(state: LazyListState, idx: Int, subTop: Float, subH: Float): Boolean {
    val r = rect(state) ?: return false
    val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx } ?: return false
    val h = if (subH > 0f) subH else info.size.toFloat()
    val c = info.offset + subTop + h / 2f
    return c >= r.top && c <= r.bottom
}
