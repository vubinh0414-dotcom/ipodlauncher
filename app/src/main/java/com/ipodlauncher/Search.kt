package com.ipodlauncher

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun webSearch(ctx: Context, q: String) {
    val i = Intent(Intent.ACTION_WEB_SEARCH)
        .putExtra(SearchManager.QUERY, q)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(i)
    } catch (e: Exception) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

fun openSettingsAction(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try {
            ctx.startActivity(
                Intent("android.settings.SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

@Composable
fun SearchOverlay(
    apps: List<AppInfo>,
    pal: Palette,
    onLaunch: (AppInfo, Rect) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val fg = if (pal.dark) Color.White else Color(0xFF1A1A1A)
    val cardBg = if (pal.dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val cardBorder = if (pal.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val bgTop = if (pal.dark) lerp(pal.bg, Color(0xFF4A4A5E), 0.35f) else lerp(pal.bg, Color.White, 0.35f)

    val suggested = remember(apps) {
        apps.sortedByDescending { Stats.count(it.component.flattenToString()) }.take(8)
    }
    val results = remember(q, apps) {
        if (q.isBlank()) emptyList() else apps.filter { it.label.contains(q, ignoreCase = true) }
    }

    BackHandler { onClose() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, pal.bg)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            if (q.isBlank()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    GlassCard(cardBg, cardBorder, Modifier.fillMaxWidth()) {
                        Text(
                            "Ứng dụng đề xuất",
                            color = fg,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp)
                        )
                        suggested.chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { app ->
                                    SuggestedItem(app, fg, Modifier.weight(1f)) { a, r ->
                                        onLaunch(a, r)
                                        onClose()
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    GlassCard(cardBg, cardBorder, Modifier.fillMaxWidth()) {
                        Text(
                            "Chủ đề cài đặt",
                            color = fg,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 10.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingChip("Pin", fg) { openSettingsAction(ctx, "android.settings.BATTERY_SAVER_SETTINGS") }
                            SettingChip("Phổ biến", fg) { openSettingsAction(ctx, "android.settings.SETTINGS") }
                            SettingChip("Ban đêm", fg) { openSettingsAction(ctx, "android.settings.DISPLAY_SETTINGS") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingChip("Chống thất lạc", fg) { openSettingsAction(ctx, "android.settings.SETTINGS") }
                            SettingChip("Quyền riêng tư", fg) { openSettingsAction(ctx, "android.settings.PRIVACY_SETTINGS") }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            } else {
                GlassCard(
                    cardBg, cardBorder,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    pad = 0.dp
                ) {
                    Text(
                        "Tìm \"" + q + "\" trên Google",
                        color = fg,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                webSearch(ctx, q)
                                onClose()
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                    AppList(
                        apps = results,
                        selected = -1,
                        state = androidx.compose.foundation.lazy.rememberLazyListState(),
                        textColor = fg,
                        highlight = Color.Transparent,
                        highlightFg = fg,
                        onLaunch = { app, r ->
                            onLaunch(app, r)
                            onClose()
                        }
                    )
                }
            }

            // thanh tìm kiếm dạng viên thuốc ở dưới
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFFF7F7FF), Color(0xFFE3F4F7)))
                    )
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    BasicTextField(
                        value = q,
                        onValueChange = { q = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFF111111), fontSize = 17.sp),
                        cursorBrush = SolidColor(Color(0xFF3A6BE0)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (q.isNotBlank()) {
                                webSearch(ctx, q)
                                onClose()
                            }
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                    )
                    if (q.isEmpty()) {
                        Text(
                            "Bạn đang tìm kiếm gì?",
                            style = TextStyle(
                                brush = Brush.horizontalGradient(
                                    listOf(Color(0xFF3A6BE0), Color(0xFF8A5BD6))
                                ),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
                MicIcon(Color(0xFF111111))
                Spacer(Modifier.width(16.dp))
                DotsIcon(Color(0xFF111111))
            }
        }
    }
}

@Composable
private fun GlassCard(
    bg: Color,
    border: Color,
    modifier: Modifier,
    pad: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(28.dp))
            .padding(pad)
    ) {
        content()
    }
}

@Composable
private fun SuggestedItem(
    app: AppInfo,
    fg: Color,
    modifier: Modifier,
    onClick: (AppInfo, Rect) -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Column(
        modifier
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .clickable { onClick(app, bounds) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = null,
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            color = fg,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun SettingChip(text: String, fg: Color, onClick: () -> Unit) {
    Text(
        text,
        color = fg,
        fontSize = 15.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fg.copy(alpha = 0.10f))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun MicIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.36f, h * 0.06f),
            size = Size(w * 0.28f, h * 0.5f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.2f, h * 0.24f),
            size = Size(w * 0.6f, h * 0.5f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.74f),
            end = Offset(w * 0.5f, h * 0.92f),
            strokeWidth = w * 0.08f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun DotsIcon(color: Color) {
    Canvas(Modifier.size(width = 6.dp, height = 22.dp)) {
        val r = size.width / 2f
        drawCircle(color, r, Offset(r, r))
        drawCircle(color, r, Offset(r, size.height / 2f))
        drawCircle(color, r, Offset(r, size.height - r))
    }
}
