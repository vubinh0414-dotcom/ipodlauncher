package com.ipodlauncher

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Sec(pal: Palette, text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(pal.screenFg.copy(alpha = 0.07f))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text,
            color = pal.screenFg.copy(alpha = 0.6f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun Divider(pal: Palette) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(pal.screenFg.copy(alpha = 0.07f))
    )
}

@Composable
private fun SRow(
    pal: Palette,
    label: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = pal.screenFg,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                value,
                color = pal.screenFg.copy(alpha = 0.6f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        if (trailing != null) trailing()
    }
    Divider(pal)
}

@Composable
private fun PillSwitch(pal: Palette, on: Boolean) {
    Box(
        Modifier
            .width(46.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (on) pal.highlight else pal.screenFg.copy(alpha = 0.25f))
            .padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun SToggle(pal: Palette, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SRow(pal, label, onClick = { onChange(!checked) }) { PillSwitch(pal, checked) }
}

@Composable
private fun SSlider(pal: Palette, label: String, value: Float, onChange: (Float) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
    ) {
        Text(label, color = pal.screenFg.copy(alpha = 0.75f), fontSize = 13.sp)
        Slider(
            value = value,
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                thumbColor = pal.highlight,
                activeTrackColor = pal.highlight,
                inactiveTrackColor = pal.screenFg.copy(alpha = 0.2f)
            )
        )
    }
    Divider(pal)
}

@Composable
private fun Swatches(
    pal: Palette,
    colors: List<Color>,
    isOn: (Color) -> Boolean,
    onPick: (Color) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        for (c in colors) {
            val on = isOn(c)
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(
                        if (on) 3.dp else 1.dp,
                        if (on) pal.highlight else pal.screenFg.copy(alpha = 0.4f),
                        CircleShape
                    )
                    .clickable { onPick(c) }
            )
        }
    }
    Divider(pal)
}

/** Trang cài đặt, cùng phong cách với All Apps. */
@Composable
fun SettingsPage(
    pal: Palette,
    env: MainActivity,
    ts: ThemeState,
    dark: Boolean,
    onTheme: (ThemeState) -> Unit,
    ws: WidgetStyle,
    onWidgetStyle: (WidgetStyle) -> Unit,
    apps: List<AppInfo>,
    homeLayout: Layout?,
    onHomeLayout: (Layout?) -> Unit,
    hidden: Set<String>,
    onHidden: (Set<String>) -> Unit,
    fullscreen: Boolean,
    onFullscreen: (Boolean) -> Unit,
    sysAnim: Boolean,
    onSysAnim: (Boolean) -> Unit,
    buttons: List<BtnAction>,
    onSetButton: (Int, BtnAction) -> Unit,
    longButtons: List<BtnAction>,
    popupButtons: List<BtnAction>,
    onSetLong: (Int, BtnAction) -> Unit,
    onSetPopup: (Int, BtnAction) -> Unit,
    histDays: Int,
    onHistDays: (Int) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    var pick by remember { mutableIntStateOf(-1) }
    var showHome by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    var showHist by remember { mutableStateOf(false) }
    var sumNoti by remember { mutableStateOf(Summarizer.notiOn(ctx)) }
    var sumApps by remember { mutableStateOf(Summarizer.appsOn(ctx)) }
    var gemKey by remember { mutableStateOf(Summarizer.apiKey(ctx)) }
    var gemModel by remember { mutableStateOf(Summarizer.model(ctx)) }
    var editKey by remember { mutableStateOf(false) }
    var editModel by remember { mutableStateOf(false) }
    val baseInt = if (dark) ts.darkBase else ts.lightBase
    val c = Color(baseInt)
    val slots = listOf("Trên", "Trái", "Phải", "Dưới")

    fun setBase(v: Int) {
        onTheme(if (dark) ts.copy(darkBase = v) else ts.copy(lightBase = v))
    }

    ScreenFrame(
        pal = pal,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        header = {
            ScreenHeader(
                title = "Cài đặt",
                pal = pal,
                onLongPress = {},
                leading = {
                    Text(
                        "‹",
                        color = pal.screenFg,
                        fontSize = 28.sp,
                        modifier = Modifier
                            .clickable { onClose() }
                            .padding(horizontal = 16.dp, vertical = 0.dp)
                    )
                }
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Sec(pal, "GIAO DIỆN")
            Swatches(
                pal,
                ThemePresets.map { it.base },
                isOn = { col ->
                    ThemePresets.any { p ->
                        p.base == col && p.dark == dark &&
                            p.base.toArgb() == (if (p.dark) ts.darkBase else ts.lightBase)
                    }
                },
                onPick = { col ->
                    val p = ThemePresets.first { it.base == col }
                    val n = if (p.dark) ts.copy(darkBase = col.toArgb()) else ts.copy(lightBase = col.toArgb())
                    onTheme(if (ts.auto) n else n.copy(forceDark = p.dark))
                }
            )
            SToggle(pal, "Tự động theo hệ thống", ts.auto) {
                onTheme(ts.copy(auto = it, forceDark = dark))
            }
            if (!ts.auto) {
                SToggle(pal, "Nền tối", ts.forceDark) { onTheme(ts.copy(forceDark = it)) }
            }
            SSlider(pal, "Màu chủ đạo (" + (if (dark) "nền tối" else "nền sáng") + "): đỏ", c.red) {
                setBase(Color(it, c.green, c.blue).toArgb())
            }
            SSlider(pal, "xanh lá", c.green) { setBase(Color(c.red, it, c.blue).toArgb()) }
            SSlider(pal, "xanh dương", c.blue) { setBase(Color(c.red, c.green, it).toArgb()) }

            Sec(pal, "MÀN HÌNH HOME")
            SRow(
                pal, "Ứng dụng hiện trên Home",
                value = if (homeLayout == null) "tất cả" else homeLayout.homeKeys().size.toString() + " app",
                onClick = { showHome = true }
            )
            SRow(
                pal, "Ứng dụng đã ẩn",
                value = apps.count { hidden.contains(it.key) }.toString(),
                onClick = { showHidden = true }
            )
            SToggle(pal, "Toàn màn hình (giờ, sóng, pin hiện trên banner)", fullscreen, onFullscreen)
            SToggle(pal, "Dùng hiệu ứng mở app của hệ thống", sysAnim, onSysAnim)

            Sec(pal, "THÔNG BÁO")
            SRow(
                pal, "Quyền đọc thông báo (số trên badge)",
                value = if (isNotifAccessEnabled(ctx)) "đã bật" else "chưa bật",
                onClick = { openSystemSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
            )
            SRow(
                pal, "Trợ năng (dự phòng kéo xuống mở thông báo)",
                onClick = { openSystemSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS) }
            )
            SRow(
                pal, "Cấp quyền trạng thái điện thoại (hiện sóng 2 SIM)",
                onClick = { env.requestPhonePermission() }
            )

            Sec(pal, "WIDGET")
            SSlider(pal, "Bo góc: " + ws.radius + "dp", ws.radius / 40f) {
                onWidgetStyle(ws.copy(radius = (it * 40f).toInt()))
            }
            SToggle(pal, "Ẩn tên app/widget hiện trong widget", ws.hideLabel) {
                onWidgetStyle(ws.copy(hideLabel = it))
            }
            SToggle(pal, "Nền trong suốt (chỉ giữ chữ)", ws.transparent) {
                onWidgetStyle(ws.copy(transparent = it))
            }
            if (ws.transparent) {
                SToggle(pal, "Chữ tự động ngược màu nền", ws.autoText) {
                    onWidgetStyle(ws.copy(autoText = it))
                }
            }
            if (ws.transparent && !ws.autoText) {
                Swatches(
                    pal,
                    listOf(0xFFFFFFFF, 0xFF000000, 0xFFD0D0D8, 0xFF2F7FE8, 0xFFFFA726, 0xFF66BB6A).map { Color(it) },
                    isOn = { it.toArgb() == ws.textColor },
                    onPick = { onWidgetStyle(ws.copy(textColor = it.toArgb())) }
                )
                val wc = Color(ws.textColor)
                SSlider(pal, "Màu chữ: đỏ", wc.red) {
                    onWidgetStyle(ws.copy(textColor = Color(it, wc.green, wc.blue).toArgb()))
                }
                SSlider(pal, "xanh lá", wc.green) {
                    onWidgetStyle(ws.copy(textColor = Color(wc.red, it, wc.blue).toArgb()))
                }
                SSlider(pal, "xanh dương", wc.blue) {
                    onWidgetStyle(ws.copy(textColor = Color(wc.red, wc.green, it).toArgb()))
                }
            }

            Sec(pal, "4 NÚT VÒNG TRÒN")
            slots.forEachIndexed { i, s ->
                SRow(pal, s + " · nhấn", value = describe(buttons.getOrNull(i)), onClick = { pick = i * 3 })
                SRow(pal, s + " · nhấn giữ", value = describe(longButtons.getOrNull(i)), onClick = { pick = i * 3 + 1 })
                SRow(
                    pal, s + " · nhấn giữ khi có popup",
                    value = describe(popupButtons.getOrNull(i)),
                    onClick = { pick = i * 3 + 2 }
                )
            }

            Sec(pal, "LỊCH SỬ THÔNG BÁO")
            SRow(
                pal, "Lưu lịch sử trong",
                value = when (histDays) {
                    7 -> "7 ngày"
                    30 -> "30 ngày"
                    90 -> "3 tháng"
                    0 -> "Vĩnh viễn"
                    else -> histDays.toString() + " ngày"
                },
                onClick = { showHist = true }
            )

            Sec(pal, "TÓM TẮT THÔNG BÁO (GEMINI)")
            SToggle(pal, "Tóm tắt ở bảng Notifications", sumNoti) {
                sumNoti = it
                Summarizer.setNotiOn(ctx, it)
            }
            SToggle(pal, "Tóm tắt ở bảng Apps", sumApps) {
                sumApps = it
                Summarizer.setAppsOn(ctx, it)
            }
            SRow(
                pal, "Gemini API key",
                value = if (gemKey.isEmpty()) "chưa nhập" else "••••" + gemKey.takeLast(4),
                onClick = { editKey = true }
            )
            SRow(pal, "Model", value = gemModel, onClick = { editModel = true })
            Text(
                "Thông báo chứa OTP / mã xác thực bị lọc, không gửi đi. Các thông báo còn lại được gửi tới Google Gemini để tóm tắt. " +
                    "Bảng Notifications tóm tắt các thông báo có chấm xanh; bảng Apps tóm tắt thông báo đang hiện (trừ thông báo đã ghim).",
                color = pal.screenFg.copy(alpha = 0.55f),
                fontSize = 12.sp,
                modifier = Modifier.padding(14.dp)
            )

            Sec(pal, "SAO LƯU")
            SRow(pal, "Sao lưu cài đặt ra file", onClick = { env.startBackup() })
            SRow(pal, "Khôi phục cài đặt từ file", onClick = { env.startRestore() })
            Text(
                "Nên sao lưu trước khi gỡ hoặc cài lại app. Mẹo: nhấn giữ thanh tiêu đề (Apps / All Apps) để mở lại cài đặt.",
                color = pal.screenFg.copy(alpha = 0.55f),
                fontSize = 12.sp,
                modifier = Modifier.padding(14.dp)
            )
        }
    }

    if (pick >= 0) {
        val pSlot = pick / 3
        val pKind = pick % 3
        ActionPicker(
            slot = slots[pSlot] + when (pKind) {
                0 -> " · nhấn"
                1 -> " · nhấn giữ"
                else -> " · nhấn giữ khi có popup"
            },
            kind = pKind,
            apps = apps,
            onPick = { a ->
                when (pKind) {
                    0 -> onSetButton(pSlot, a)
                    1 -> onSetLong(pSlot, a)
                    else -> onSetPopup(pSlot, a)
                }
                pick = -1
            },
            onDismiss = { pick = -1 }
        )
    }
    if (editKey) {
        var tmp by remember { mutableStateOf(gemKey) }
        AlertDialog(
            onDismissRequest = { editKey = false },
            title = { Text("Gemini API key") },
            confirmButton = {
                TextButton(onClick = {
                    gemKey = tmp.trim()
                    Summarizer.setApiKey(ctx, gemKey)
                    editKey = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editKey = false }) { Text("Huỷ") } },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = tmp,
                    onValueChange = { tmp = it },
                    singleLine = true,
                    placeholder = { Text("AIza…") }
                )
            }
        )
    }
    if (editModel) {
        var tmp by remember { mutableStateOf(gemModel) }
        AlertDialog(
            onDismissRequest = { editModel = false },
            title = { Text("Model Gemini") },
            confirmButton = {
                TextButton(onClick = {
                    Summarizer.setModel(ctx, tmp)
                    gemModel = Summarizer.model(ctx)
                    editModel = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editModel = false }) { Text("Huỷ") } },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = tmp,
                    onValueChange = { tmp = it },
                    singleLine = true,
                    placeholder = { Text("gemini-2.5-flash") }
                )
            }
        )
    }
    if (showHist) {
        AlertDialog(
            onDismissRequest = { showHist = false },
            title = { Text("Lưu lịch sử thông báo") },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showHist = false }) { Text("Huỷ") } },
            text = {
                Column {
                    for ((d, label) in listOf(7 to "7 ngày", 30 to "30 ngày", 90 to "3 tháng", 0 to "Vĩnh viễn")) {
                        Text(
                            (if (histDays == d) "✓  " else "      ") + label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onHistDays(d)
                                    showHist = false
                                }
                                .padding(vertical = 13.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        )
    }
    if (showHome) {
        HomeAppsPicker(
            apps = apps,
            layout = homeLayout,
            onLayout = onHomeLayout,
            onDismiss = { showHome = false }
        )
    }
    if (showHidden) {
        HiddenAppsPicker(
            apps = apps,
            hidden = hidden,
            onHidden = onHidden,
            onDismiss = { showHidden = false }
        )
    }
}
