package com.ipodlauncher

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val STEP_DEG = 18f
private const val CENTER_FRAC = 0.36f
private const val MAX_TILT = 0.052f // radian ~3 độ khi nhấn sát mép

@Composable
fun ClickWheel(
    modifier: Modifier,
    wheel: Color,
    center: Color,
    labelColor: Color,
    shadow: Float,
    labels: List<String>,
    haptics: Haptics,
    onStep: (Int) -> Unit,
    onButton: (Int) -> Unit,
    onCenter: () -> Unit,
    onCenterLong: () -> Unit = {},
    /** Nhấn giữ 1 nút ngoài vành (0 trên, 1 trái, 2 phải, 3 dưới); trả true nếu nút đó có chức năng nhấn giữ. */
    onButtonLong: (Int) -> Boolean = { false }
) {
    val uStep = rememberUpdatedState(onStep)
    val uButton = rememberUpdatedState(onButton)
    val uCenter = rememberUpdatedState(onCenter)
    val uCenterLong = rememberUpdatedState(onCenterLong)
    val uButtonLong = rememberUpdatedState(onButtonLong)
    val scope = rememberCoroutineScope()
    val tm = rememberTextMeasurer()

    // (ax, ay): vị trí nhấn chuẩn hoá trong đĩa (độ dài <= 1), animate bằng lò xo
    val ax = remember { Animatable(0f) }
    val ay = remember { Animatable(0f) }
    val depth = remember { Animatable(0f) }

    fun tilt(x: Float, y: Float, follow: Boolean) {
        val spec = if (follow) spring<Float>(dampingRatio = 1f, stiffness = 1500f)
        else spring<Float>(dampingRatio = 0.45f, stiffness = 420f)
        scope.launch { ax.animateTo(x, spec) }
        scope.launch { ay.animateTo(y, spec) }
    }

    Box(
        modifier
            .aspectRatio(1f)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.width / 2f
                    val d0 = down.position - c
                    val dist0 = d0.getDistance()
                    if (dist0 > r) return@awaitEachGesture

                    fun ang(p: Offset): Float {
                        val d = p - c
                        return Math.toDegrees(atan2(d.y, d.x).toDouble()).toFloat()
                    }

                    fun nrm(p: Offset): Offset {
                        val d = (p - c) / r
                        val l = d.getDistance()
                        return if (l > 1f) d / l else d
                    }

                    var last = ang(down.position)
                    var acc = 0f
                    var rotated = false
                    var longFired = false
                    var longDone = false
                    var lastPos = down.position
                    val inCenter = dist0 < r * CENTER_FRAC
                    val btnIdx = when {
                        inCenter -> -1
                        abs(d0.x) > abs(d0.y) -> if (d0.x < 0) 1 else 2
                        else -> if (d0.y < 0) 0 else 3
                    }
                    val t0 = SystemClock.uptimeMillis()
                    val n0 = nrm(down.position)
                    tilt(n0.x, n0.y, true)
                    if (inCenter) {
                        scope.launch { depth.animateTo(1f, tween(70)) }
                    }
                    try {
                        while (true) {
                            // nhấn giữ nút giữa (không xoay) => onCenterLong
                            val canLong = !rotated && !longDone
                            val ev = if (canLong) {
                                val left = viewConfiguration.longPressTimeoutMillis - (SystemClock.uptimeMillis() - t0)
                                if (left <= 0L) {
                                    null
                                } else {
                                    try {
                                        withTimeout(left) { awaitPointerEvent() }
                                    } catch (e: PointerEventTimeoutCancellationException) {
                                        null
                                    }
                                }
                            } else {
                                awaitPointerEvent()
                            }
                            if (ev == null) {
                                longDone = true
                                if (inCenter) {
                                    if ((lastPos - c).getDistance() < r * CENTER_FRAC) {
                                        longFired = true
                                        haptics.click()
                                        uCenterLong.value()
                                    }
                                } else if (uButtonLong.value(btnIdx)) {
                                    longFired = true
                                    haptics.click()
                                }
                                continue
                            }
                            val ch = ev.changes.first()
                            if (!ch.pressed) break
                            lastPos = ch.position
                            val nn = nrm(ch.position)
                            tilt(nn.x, nn.y, true)
                            if (longFired) {
                                ch.consume()
                                continue
                            }
                            if ((ch.position - c).getDistance() < r * CENTER_FRAC * 0.6f) continue
                            val a = ang(ch.position)
                            var d = a - last
                            if (d > 180f) d -= 360f
                            if (d < -180f) d += 360f
                            last = a
                            acc += d
                            if (abs(acc) >= STEP_DEG) {
                                val steps = (acc / STEP_DEG).toInt()
                                acc -= steps * STEP_DEG
                                rotated = true
                                uStep.value(steps)
                                haptics.tick()
                            }
                            ch.consume()
                        }
                    } finally {
                        tilt(0f, 0f, false)
                        scope.launch { depth.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 500f)) }
                    }

                    if (!rotated && !longFired) {
                        haptics.click()
                        if (inCenter) {
                            uCenter.value()
                        } else {
                            uButton.value(btnIdx)
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val big = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val cr = big * CENTER_FRAC
            val tx = ax.value
            val ty = ay.value
            val tl = hypot(tx, ty)
            val m = tl.coerceAtMost(1f)
            val nx = if (tl > 0.0001f) tx / tl else 0f
            val ny = if (tl > 0.0001f) ty / tl else 0f
            val light = wheel.luminance() > 0.5f
            val nc = drawContext.canvas.nativeCanvas

            nc.save()
            if (tl > 0.003f) {
                // Đòn bẩy: phía bị nhấn (a > 0) lún xuống = xa camera = nhỏ lại,
                // phía đối diện (a < 0) kênh lên = gần camera = to ra.
                val th = MAX_TILT * m
                val sinT = sin(th)
                val cosT = cos(th)
                val dCam = 4f * big
                val dst = FloatArray(8)
                val src = floatArrayOf(
                    c.x - big, c.y - big,
                    c.x + big, c.y - big,
                    c.x + big, c.y + big,
                    c.x - big, c.y + big
                )
                for (i in 0 until 4) {
                    val qx = src[i * 2] - c.x
                    val qy = src[i * 2 + 1] - c.y
                    val a = qx * nx + qy * ny
                    val b = -qx * ny + qy * nx
                    val s = dCam / (dCam + a * sinT)
                    val a2 = a * cosT * s
                    val b2 = b * s
                    dst[i * 2] = c.x + a2 * nx - b2 * ny
                    dst[i * 2 + 1] = c.y + a2 * ny + b2 * nx
                }
                val mat = android.graphics.Matrix()
                mat.setPolyToPoly(src, 0, dst, 0, 4)
                nc.concat(mat)
            }

            // bóng đổ của đĩa nổi: đặc sát mép đĩa rồi mờ dần ra ngoài, lệch xuống dưới
            val sc = Offset(c.x, c.y + big * 0.012f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.Black.copy(alpha = shadow),
                    0.90f to Color.Black.copy(alpha = shadow),
                    1.0f to Color.Transparent,
                    center = sc,
                    radius = big * 1.06f
                ),
                radius = big * 1.06f,
                center = sc
            )
            // mặt đĩa (cấu trúc như bản 2f)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        lerp(wheel, Color.White, 0.06f),
                        wheel,
                        lerp(wheel, Color.Black, if (light) 0.06f else 0.18f)
                    ),
                    start = Offset(c.x - big * 0.7f, c.y - big),
                    end = Offset(c.x + big * 0.7f, c.y + big)
                ),
                radius = big,
                center = c
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.04f), Color.Transparent),
                    center = Offset(c.x, c.y - big * 0.55f),
                    radius = big * 0.8f
                ),
                radius = big,
                center = c
            )
            // viền mảnh ở mép đĩa
            drawCircle(
                brush = Brush.linearGradient(
                    colors = if (light) listOf(
                        Color.White.copy(alpha = 0.95f),
                        Color.Black.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.60f)
                    ) else listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.28f)
                    ),
                    start = Offset(c.x - big, c.y - big),
                    end = Offset(c.x + big, c.y + big)
                ),
                radius = big - 0.75.dp.toPx(),
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )
            // quầng sáng rất nhẹ ngay ngoài mép (đĩa chỉ nổi lên một chút)
            if (!light) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = big + 1.5.dp.toPx(),
                    center = c,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
            // chỗ bị nhấn lõm tối đi, phía đối diện kênh lên sáng hơn
            if (m > 0.01f) {
                val sh = if (light) 0.6f else 1f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.30f * m * sh), Color.Transparent),
                        center = Offset(c.x + tx * big * 0.85f, c.y + ty * big * 0.85f),
                        radius = big * 0.8f
                    ),
                    radius = big,
                    center = c
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.22f * m * sh),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f * m)
                        ),
                        start = Offset(c.x + nx * big, c.y + ny * big),
                        end = Offset(c.x - nx * big, c.y - ny * big)
                    ),
                    radius = big,
                    center = c
                )
            }
            // nút giữa LÕM xuống so với đĩa
            val dep = depth.value
            val cr2 = cr * (1f - 0.04f * dep)
            // thành lõm: phía trên tối (bị che), phía dưới sáng (hứng sáng)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (light) 0.16f else 0.34f),
                        Color.White.copy(alpha = if (light) 0.80f else 0.20f)
                    ),
                    start = Offset(c.x, c.y - cr2),
                    end = Offset(c.x, c.y + cr2)
                ),
                radius = cr2 + 1.dp.toPx(),
                center = c
            )
            // đáy lõm
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        lerp(center, Color.Black, (if (light) 0.04f else 0.06f) + 0.12f * dep),
                        lerp(center, Color.White, 0.04f)
                    ),
                    start = Offset(c.x, c.y - cr2),
                    end = Offset(c.x, c.y + cr2)
                ),
                radius = cr2,
                center = c
            )
            // bóng đổ bên trong: mép trên tối hơn
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.Transparent,
                    0.6f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = (if (light) 0.07f else 0.10f) + 0.10f * dep),
                    center = Offset(c.x, c.y + cr2 * 0.5f),
                    radius = cr2 * 1.3f
                ),
                radius = cr2,
                center = c
            )

            // nhãn chữ / icon, vẽ cùng phép biến đổi nên nghiêng theo đĩa
            fun label(i: Int, qx: Float, qy: Float) {
                val t = labels.getOrElse(i) { "" }
                if (t.isBlank()) return
                if (t == "@search" || t == "Search") {
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val rr = 6.dp.toPx()
                    val sw = 2.dp.toPx()
                    drawCircle(
                        color = labelColor,
                        radius = rr,
                        center = Offset(cx - 2.dp.toPx(), cy - 2.dp.toPx()),
                        style = Stroke(width = sw)
                    )
                    drawLine(
                        color = labelColor,
                        start = Offset(cx + 2.2.dp.toPx(), cy + 2.2.dp.toPx()),
                        end = Offset(cx + 8.dp.toPx(), cy + 8.dp.toPx()),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                    return
                }
                if (t == "@prev" || t == "@next") {
                    // ⏮ / ⏭ như iPod thật: 2 tam giác đặc + 1 thanh dọc
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val dir = if (t == "@prev") -1f else 1f
                    val tw = 6.5.dp.toPx()
                    val th = 6.dp.toPx()
                    fun mx(x: Float) = cx + dir * x
                    val x0 = -8.5.dp.toPx()
                    for (k in 0..1) {
                        val b0 = x0 + k * (tw - 0.5.dp.toPx())
                        val path = androidx.compose.ui.graphics.Path()
                        path.moveTo(mx(b0), cy - th)
                        path.lineTo(mx(b0 + tw), cy)
                        path.lineTo(mx(b0), cy + th)
                        path.close()
                        drawPath(path, labelColor)
                    }
                    val barX = mx(x0 + 2 * (tw - 0.5.dp.toPx()) + 1.2.dp.toPx())
                    drawLine(labelColor, Offset(barX, cy - th), Offset(barX, cy + th), 2.dp.toPx(), StrokeCap.Round)
                    return
                }
                if (t == "@history") {
                    // chuông: mở Notification history
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val sw = 2.dp.toPx()
                    val r = 6.dp.toPx()
                    val topY = cy - 8.dp.toPx()
                    val baseY = cy + 5.dp.toPx()
                    drawArc(
                        color = labelColor, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                        topLeft = Offset(cx - r, topY), size = Size(2 * r, 2 * r),
                        style = Stroke(width = sw, cap = StrokeCap.Round)
                    )
                    drawLine(labelColor, Offset(cx - r, topY + r), Offset(cx - r - 1.5.dp.toPx(), baseY), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx + r, topY + r), Offset(cx + r + 1.5.dp.toPx(), baseY), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx - r - 3.dp.toPx(), baseY), Offset(cx + r + 3.dp.toPx(), baseY), sw, StrokeCap.Round)
                    drawCircle(labelColor, radius = 1.8.dp.toPx(), center = Offset(cx, baseY + 4.dp.toPx()))
                    return
                }
                if (t == "@swap") {
                    // 2 mũi tên ngược chiều: trên trỏ trái, dưới trỏ phải (đổi qua lại Apps <-> All Apps)
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val hw = 8.dp.toPx()
                    val dy = 3.6.dp.toPx()
                    val a = 3.6.dp.toPx()
                    val sw = 2.2.dp.toPx()
                    drawLine(labelColor, Offset(cx + hw, cy - dy), Offset(cx - hw, cy - dy), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx - hw, cy - dy), Offset(cx - hw + a, cy - dy - a), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx - hw, cy - dy), Offset(cx - hw + a, cy - dy + a), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx - hw, cy + dy), Offset(cx + hw, cy + dy), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx + hw, cy + dy), Offset(cx + hw - a, cy + dy - a), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx + hw, cy + dy), Offset(cx + hw - a, cy + dy + a), sw, StrokeCap.Round)
                    return
                }
                if (t == "@dismiss1") {
                    // dấu X: dismiss 1 thông báo đang trỏ
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val e = 6.dp.toPx()
                    val sw = 2.2.dp.toPx()
                    drawLine(labelColor, Offset(cx - e, cy - e), Offset(cx + e, cy + e), sw, StrokeCap.Round)
                    drawLine(labelColor, Offset(cx - e, cy + e), Offset(cx + e, cy - e), sw, StrokeCap.Round)
                    return
                }
                if (t == "@dismissall") {
                    // 3 gạch ngang lệch bậc: dismiss toàn bộ thông báo
                    val cx = c.x + qx * big
                    val cy = c.y + qy * big
                    val sw = 2.2.dp.toPx()
                    val len = 12.dp.toPx()
                    val step = 2.5.dp.toPx()
                    val gap = 5.5.dp.toPx()
                    for (k in -1..1) {
                        val x0 = cx - len / 2f + k * step
                        drawLine(labelColor, Offset(x0, cy + k * gap), Offset(x0 + len, cy + k * gap), sw, StrokeCap.Round)
                    }
                    return
                }
                val lay = tm.measure(
                    text = t,
                    style = TextStyle(
                        color = labelColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    constraints = Constraints(maxWidth = 80.dp.roundToPx()),
                    layoutDirection = layoutDirection,
                    density = this
                )
                drawText(
                    lay,
                    topLeft = Offset(
                        c.x + qx * big - lay.size.width / 2f,
                        c.y + qy * big - lay.size.height / 2f
                    )
                )
            }
            label(0, 0f, -0.68f)
            label(1, -0.68f, 0f)
            label(2, 0.68f, 0f)
            label(3, 0f, 0.68f)

            nc.restore()
        }
    }
}
