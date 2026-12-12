package com.ipodlauncher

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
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
private const val MAX_TILT = 0.30f // radian ~17 độ khi nhấn sát mép

@Composable
fun ClickWheel(
    modifier: Modifier,
    wheel: Color,
    center: Color,
    labelColor: Color,
    labels: List<String>,
    haptics: Haptics,
    onStep: (Int) -> Unit,
    onButton: (Int) -> Unit,
    onCenter: () -> Unit
) {
    val uStep = rememberUpdatedState(onStep)
    val uButton = rememberUpdatedState(onButton)
    val uCenter = rememberUpdatedState(onCenter)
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
                    val n0 = nrm(down.position)
                    tilt(n0.x, n0.y, true)
                    if (dist0 < r * CENTER_FRAC) {
                        scope.launch { depth.animateTo(1f, tween(70)) }
                    }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.first()
                            if (!ch.pressed) break
                            val nn = nrm(ch.position)
                            tilt(nn.x, nn.y, true)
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

                    if (!rotated) {
                        haptics.click()
                        if (dist0 < r * CENTER_FRAC) {
                            uCenter.value()
                        } else if (abs(d0.x) > abs(d0.y)) {
                            if (d0.x < 0) uButton.value(1) else uButton.value(2)
                        } else {
                            if (d0.y < 0) uButton.value(0) else uButton.value(3)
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

            // thân đĩa
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(wheel, Color.White, 0.10f),
                        wheel,
                        lerp(wheel, Color.Black, 0.35f)
                    ),
                    center = c,
                    radius = big
                ),
                radius = big,
                center = c
            )
            // ánh xám nhẹ phía trên
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(c.x, c.y - big * 0.55f),
                    radius = big * 0.8f
                ),
                radius = big,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = big - 0.75.dp.toPx(),
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )
            // chỗ bị nhấn lõm tối đi
            if (m > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.34f * m), Color.Transparent),
                        center = Offset(c.x + tx * big * 0.85f, c.y + ty * big * 0.85f),
                        radius = big * 0.8f
                    ),
                    radius = big,
                    center = c
                )
                // phía đối diện kênh lên thì sáng hơn
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.26f * m),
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
            // nút giữa (lõm xuống khi bấm)
            val dep = depth.value
            val cr2 = cr * (1f - 0.05f * dep)
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = cr2 + 1.5.dp.toPx(),
                center = c
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lerp(center, Color.White, 0.12f), center),
                    center = Offset(c.x - cr2 * 0.3f, c.y - cr2 * 0.4f),
                    radius = cr2 * 1.5f
                ),
                radius = cr2,
                center = c
            )
            if (dep > 0.01f) {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.28f * dep),
                    radius = cr2,
                    center = c
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = cr2,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )

            // nhãn chữ, vẽ cùng phép biến đổi nên nghiêng theo đĩa
            fun label(i: Int, qx: Float, qy: Float) {
                val t = labels.getOrElse(i) { "" }
                if (t.isBlank()) return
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
