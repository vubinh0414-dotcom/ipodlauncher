package com.ipodlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val BatteryGreen = Color(0xFF8BC34A)

class BatteryInfo(val level: Int, val charging: Boolean)

class NetInfo(val wifi: Int, val sim1: Int, val sim2: Int)

private fun parseBattery(i: Intent?): BatteryInfo {
    if (i == null) return BatteryInfo(100, false)
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val pct = if (level < 0 || scale <= 0) 100 else level * 100 / scale
    val ch = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return BatteryInfo(pct, ch)
}

@Composable
fun rememberBattery(): State<BatteryInfo> {
    val ctx = LocalContext.current
    val st = remember {
        mutableStateOf(
            parseBattery(ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        )
    }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                st.value = parseBattery(i)
            }
        }
        ContextCompat.registerReceiver(
            ctx, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            try {
                ctx.unregisterReceiver(r)
            } catch (_: Exception) {
            }
        }
    }
    return st
}

@Suppress("DEPRECATION")
private fun readNet(ctx: Context): NetInfo {
    var wifi = -1
    try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
            val rssi = wm?.connectionInfo?.rssi ?: -60
            wifi = when {
                rssi >= -55 -> 3
                rssi >= -67 -> 2
                rssi >= -78 -> 1
                else -> 0
            }
        }
    } catch (_: Exception) {
    }
    var s1 = 3
    var s2 = -1
    try {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val sm = ctx.getSystemService(SubscriptionManager::class.java)
        val subs = try {
            sm?.activeSubscriptionInfoList
        } catch (e: SecurityException) {
            null
        }
        if (tm != null && subs != null && subs.isNotEmpty()) {
            subs.forEachIndexed { i, si ->
                val lvl = tm.createForSubscriptionId(si.subscriptionId).signalStrength?.level ?: 0
                if (i == 0) s1 = lvl else if (i == 1) s2 = lvl
            }
        } else if (tm != null) {
            s1 = tm.signalStrength?.level ?: 3
        }
    } catch (_: Exception) {
    }
    return NetInfo(wifi, s1, s2)
}

@Composable
fun rememberNet(): State<NetInfo> {
    val ctx = LocalContext.current
    val st = remember { mutableStateOf(NetInfo(-1, 3, -1)) }
    LaunchedEffect(Unit) {
        while (true) {
            st.value = withContext(Dispatchers.Default) { readNet(ctx) }
            delay(4000)
        }
    }
    return st
}

private fun timeNow(): String =
    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

@Composable
fun StatusTime(color: Color) {
    var t by remember { mutableStateOf(timeNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            t = timeNow()
            delay(10_000)
        }
    }
    Text(
        t,
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 10.dp)
    )
}

@Composable
fun StatusIcons(color: Color) {
    val bat by rememberBattery()
    val net by rememberNet()
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(end = 8.dp)
    ) {
        SignalIcon(net.sim1, net.sim2, color)
        if (net.wifi >= 0) WifiIcon(net.wifi, color)
        BatteryIcon(bat, color)
    }
}

/**
 * Sóng di động: hàng trên = SIM 1 (tối đa 4 vạch tăng dần), hàng dưới = SIM 2 (tối đa 4 chấm).
 * Căn lề trái, cùng bước cách cho mọi mức sóng; sóng yếu thì bên phải để trống.
 */
@Composable
private fun SignalIcon(sim1: Int, sim2: Int, color: Color) {
    Canvas(Modifier.size(width = 13.dp, height = 11.dp)) {
        val bw = 2.2.dp.toPx()
        val pitch = 3.4.dp.toPx()
        val two = sim2 >= 0
        val base = if (two) 7.2.dp.toPx() else size.height - 0.5.dp.toPx()
        val k = if (two) 1f else 1.3f
        val hs = floatArrayOf(2.2.dp.toPx() * k, 3.8.dp.toPx() * k, 5.4.dp.toPx() * k, 7.2.dp.toPx() * k)
        val l1 = sim1.coerceIn(0, 4)
        for (i in 0 until 4) {
            val lit = i < l1
            if (!lit && !(l1 == 0 && i == 0)) continue
            drawRoundRect(
                color = color.copy(alpha = if (lit) 1f else 0.35f),
                topLeft = Offset(i * pitch, base - hs[i]),
                size = Size(bw, hs[i]),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
        if (two) {
            val l2 = sim2.coerceIn(0, 4)
            val r = 1.1.dp.toPx()
            for (i in 0 until 4) {
                val lit = i < l2
                if (!lit && !(l2 == 0 && i == 0)) continue
                drawCircle(
                    color = color.copy(alpha = if (lit) 1f else 0.35f),
                    radius = r,
                    center = Offset(bw / 2f + i * pitch, size.height - r)
                )
            }
        }
    }
}

@Composable
private fun WifiIcon(level: Int, color: Color) {
    Canvas(Modifier.size(width = 13.dp, height = 10.dp)) {
        val cx = size.width / 2f
        val by = size.height - 1.1.dp.toPx()
        val sw = 1.8.dp.toPx()
        val radii = floatArrayOf(3.0.dp.toPx(), 5.6.dp.toPx(), 8.2.dp.toPx())
        for (i in 1..3) {
            val r = radii[i - 1]
            drawArc(
                color = color.copy(alpha = if (i <= level + 1) 1f else 0.35f),
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - r, by - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
        drawCircle(color = color, radius = 1.1.dp.toPx(), center = Offset(cx, by))
    }
}

@Composable
private fun BatteryIcon(b: BatteryInfo, color: Color) {
    Canvas(Modifier.size(width = 25.dp, height = 12.dp)) {
        val h = size.height
        val bodyW = size.width - 2.5.dp.toPx()
        val stroke = 1.2.dp.toPx()
        val fill = if (b.level <= 15 && !b.charging) Color(0xFFE53935) else BatteryGreen
        drawRoundRect(
            color = color.copy(alpha = 0.9f),
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(bodyW - stroke, h - stroke),
            cornerRadius = CornerRadius(2.6.dp.toPx(), 2.6.dp.toPx()),
            style = Stroke(width = stroke)
        )
        val inner = stroke + 0.5.dp.toPx()
        val fw = (bodyW - inner * 2f) * (b.level.coerceIn(3, 100) / 100f)
        drawRoundRect(
            color = fill,
            topLeft = Offset(inner, inner),
            size = Size(fw, h - inner * 2f),
            cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx())
        )
        drawRoundRect(
            color = color.copy(alpha = 0.9f),
            topLeft = Offset(bodyW + 0.6.dp.toPx(), h * 0.3f),
            size = Size(1.6.dp.toPx(), h * 0.4f),
            cornerRadius = CornerRadius(0.8.dp.toPx(), 0.8.dp.toPx())
        )
    }
}
