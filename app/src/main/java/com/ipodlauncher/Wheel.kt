package com.ipodlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2

private const val STEP_DEG = 18f
private const val CENTER_FRAC = 0.36f

@Composable
fun ClickWheel(
    modifier: Modifier,
    wheel: Color,
    centerColor: Color,
    symbol: Color,
    glow: Color,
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
    val pulse = remember { Animatable(0f) }

    var touching by remember { mutableStateOf(false) }
    var fp by remember { mutableStateOf(Offset.Zero) }
    var fa by remember { mutableFloatStateOf(0f) }
    var rot by remember { mutableFloatStateOf(0f) }
    val glowA by animateFloatAsState(
        targetValue = if (touching) 1f else 0f,
        animationSpec = tween(220),
        label = "glow"
    )

    fun firePulse() {
        scope.launch {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(340))
        }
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

                    var last = ang(down.position)
                    var acc = 0f
                    var rotated = false
                    touching = true
                    fp = down.position
                    fa = last
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.first()
                            if (!ch.pressed) break
                            fp = ch.position
                            if ((ch.position - c).getDistance() < r * CENTER_FRAC * 0.6f) continue
                            val a = ang(ch.position)
                            var d = a - last
                            if (d > 180f) d -= 360f
                            if (d < -180f) d += 360f
                            last = a
                            fa = a
                            rot += d
                            acc += d
                            if (abs(acc) >= STEP_DEG) {
                                val steps = (acc / STEP_DEG).toInt()
                                acc -= steps * STEP_DEG
                                rotated = true
                                uStep.value(steps)
                                haptics.tick()
                                firePulse()
                            }
                            ch.consume()
                        }
                    } finally {
                        touching = false
                    }

                    if (!rotated) {
                        haptics.click()
                        firePulse()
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

            // thân kính tối
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(wheel, Color.White, 0.16f),
                        wheel,
                        lerp(wheel, Color.Black, 0.4f)
                    ),
                    center = c,
                    radius = big
                ),
                radius = big,
                center = c
            )
            // vệt sáng phía trên
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(c.x, c.y - big * 0.55f),
                    radius = big * 0.75f
                ),
                radius = big,
                center = c
            )
            // viền kính xoay theo ngón tay
            rotate(rot, c) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.6f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.2f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.6f)
                        ),
                        center = c
                    ),
                    radius = big - 1.5.dp.toPx(),
                    center = c,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
            // vòng sáng bám theo ngón tay
            if (glowA > 0.01f) {
                val gr = big - 16.dp.toPx()
                val tl = Offset(c.x - gr, c.y - gr)
                val sz = Size(gr * 2f, gr * 2f)
                drawArc(
                    color = glow.copy(alpha = 0.28f * glowA),
                    startAngle = fa - 50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = 30.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.8f * glowA),
                    startAngle = fa - 26f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
                // bubble kiểu liquid glass
                val br = 38.dp.toPx() * (0.8f + 0.2f * glowA)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.5f * glowA),
                            Color.White.copy(alpha = 0.12f * glowA),
                            Color.Transparent
                        ),
                        center = fp,
                        radius = br
                    ),
                    radius = br,
                    center = fp
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.6f * glowA),
                    radius = br * 0.78f,
                    center = fp,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * glowA),
                    radius = br * 0.11f,
                    center = fp + Offset(-br * 0.32f, -br * 0.32f)
                )
            }
            // gợn sóng mỗi nấc
            val p = pulse.value
            if (p > 0.01f) {
                val rr = cr + (big - cr) * (1f - p)
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f * p),
                    radius = rr,
                    center = c,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            // nút giữa kính
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lerp(centerColor, Color.White, 0.4f), centerColor),
                    center = Offset(c.x - cr * 0.3f, c.y - cr * 0.4f),
                    radius = cr * 1.4f
                ),
                radius = cr,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = cr,
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        WheelLabel(
            labels.getOrElse(0) { "" }, symbol,
            Modifier.align(Alignment.TopCenter).padding(top = 24.dp)
        )
        WheelLabel(
            labels.getOrElse(1) { "" }, symbol,
            Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
        )
        WheelLabel(
            labels.getOrElse(2) { "" }, symbol,
            Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
        )
        WheelLabel(
            labels.getOrElse(3) { "" }, symbol,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
        )
    }
}

@Composable
private fun WheelLabel(text: String, color: Color, modifier: Modifier) {
    if (text.isBlank()) return
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier.widthIn(max = 84.dp)
    )
}
