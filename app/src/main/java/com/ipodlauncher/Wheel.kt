package com.ipodlauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onStep: (Int) -> Unit,
    onMenu: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
    onCenter: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val uStep = rememberUpdatedState(onStep)
    val uMenu = rememberUpdatedState(onMenu)
    val uPrev = rememberUpdatedState(onPrev)
    val uNext = rememberUpdatedState(onNext)
    val uPlay = rememberUpdatedState(onPlay)
    val uCenter = rememberUpdatedState(onCenter)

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
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.first()
                        if (!ch.pressed) break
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
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        ch.consume()
                    }

                    if (!rotated) {
                        if (dist0 < r * CENTER_FRAC) {
                            uCenter.value()
                        } else if (abs(d0.x) > abs(d0.y)) {
                            if (d0.x < 0) uPrev.value() else uNext.value()
                        } else {
                            if (d0.y < 0) uMenu.value() else uPlay.value()
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(wheel)
            drawCircle(centerColor, radius = size.minDimension / 2f * CENTER_FRAC)
        }
        Text(
            "MENU", color = symbol, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 22.dp)
        )
        Text(
            "◀◀", color = symbol, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp)
        )
        Text(
            "▶▶", color = symbol, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 22.dp)
        )
        Text(
            "▶ II", color = symbol, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)
        )
    }
}
