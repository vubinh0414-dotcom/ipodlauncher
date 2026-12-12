package com.ipodlauncher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val Highlight = Color(0xFF1B58C8)

@Composable
fun LauncherRoot(apps: List<AppInfo>, prefs: Prefs) {
    var themeInt by remember { mutableIntStateOf(prefs.theme) }
    val theme = Color(themeInt)
    val pager = rememberPagerState(initialPage = 1) { 3 }
    val scope = rememberCoroutineScope()
    var showTheme by remember { mutableStateOf(false) }

    BackHandler(enabled = pager.currentPage != 1) {
        scope.launch { pager.animateScrollToPage(1) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(theme)
            .systemBarsPadding()
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> PlaceholderPage("Widget panel\n(đợt 3)", theme)
                1 -> HomePage(
                    apps = apps,
                    theme = theme,
                    onMenu = { showTheme = true },
                    onOpenAllApps = { scope.launch { pager.animateScrollToPage(2) } }
                )
                else -> AllAppsPage(apps, theme)
            }
        }
    }

    if (showTheme) {
        ThemeDialog(
            current = themeInt,
            onChange = {
                themeInt = it
                prefs.theme = it
            },
            onDismiss = { showTheme = false }
        )
    }
}

@Composable
fun PlaceholderPage(text: String, theme: Color) {
    val fg = if (theme.luminance() > 0.5f) Color(0xFF222222) else Color.White
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 18.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun HomePage(
    apps: List<AppInfo>,
    theme: Color,
    onMenu: () -> Unit,
    onOpenAllApps: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state = rememberLazyListState()
    var selected by remember { mutableIntStateOf(0) }

    val screenBg = lerp(theme, Color.White, 0.6f)
    val screenFg = Color(0xFF1A1A1A)
    val wheelColor = lerp(theme, Color.Black, 0.82f)
    val centerColor = theme
    val symbol = Color.White

    LaunchedEffect(selected) {
        val vis = state.layoutInfo.visibleItemsInfo
        if (vis.isNotEmpty()) {
            val first = vis.first().index
            val last = vis.last().index
            if (selected <= first) {
                state.scrollToItem(selected)
            } else if (selected >= last) {
                state.scrollToItem((selected - vis.size + 2).coerceAtLeast(0))
            }
        }
    }

    fun move(delta: Int) {
        if (apps.isEmpty()) return
        selected = (selected + delta).coerceIn(0, apps.lastIndex)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(screenBg)
        ) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader("Apps", screenFg)
                AppList(
                    apps = apps,
                    selected = selected,
                    state = state,
                    textColor = screenFg,
                    highlight = Highlight,
                    onLaunch = { app, r -> launchApp(ctx, view, app, r) }
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ClickWheel(
            modifier = Modifier.fillMaxWidth(0.85f),
            wheel = wheelColor,
            centerColor = centerColor,
            symbol = symbol,
            onStep = { move(it) },
            onMenu = onMenu,
            onPrev = { move(-7) },
            onNext = { move(7) },
            onPlay = onOpenAllApps,
            onCenter = {
                apps.getOrNull(selected)?.let { app ->
                    val w = view.width.toFloat()
                    val h = view.height.toFloat()
                    launchApp(ctx, view, app, Rect(w / 2 - 40f, h / 3, w / 2 + 40f, h / 3 + 80f))
                }
            }
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun AllAppsPage(apps: List<AppInfo>, theme: Color) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state = rememberLazyListState()
    val screenBg = lerp(theme, Color.White, 0.6f)
    val screenFg = Color(0xFF1A1A1A)
    Box(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(screenBg)
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("All Apps", screenFg)
            AppList(
                apps = apps,
                selected = -1,
                state = state,
                textColor = screenFg,
                highlight = Highlight,
                onLaunch = { app, r -> launchApp(ctx, view, app, r) }
            )
        }
    }
}

@Composable
fun ScreenHeader(title: String, fg: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(fg.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center
    ) {
        Text(title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppList(
    apps: List<AppInfo>,
    selected: Int,
    state: LazyListState,
    textColor: Color,
    highlight: Color,
    onLaunch: (AppInfo, Rect) -> Unit
) {
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(apps, key = { _, a -> a.component.flattenToString() }) { i, app ->
            var bounds by remember { mutableStateOf(Rect.Zero) }
            val sel = i == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(if (sel) highlight else Color.Transparent)
                    .onGloballyPositioned { bounds = it.boundsInWindow() }
                    .clickable { onLaunch(app, bounds) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    bitmap = app.icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    app.label,
                    color = if (sel) Color.White else textColor,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ThemeDialog(current: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = Color(current)
    val presets = listOf(
        0xFFD9CCD6, 0xFFE8E8EC, 0xFF1C1C24, 0xFFC62828,
        0xFF2E5CB8, 0xFF2E7D32, 0xFF6A4FA3
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Xong") } },
        title = { Text("Màu theme") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { p ->
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(p))
                                .clickable { onChange(Color(p).toArgb()) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Slider(value = c.red, onValueChange = { onChange(Color(it, c.green, c.blue).toArgb()) })
                Slider(value = c.green, onValueChange = { onChange(Color(c.red, it, c.blue).toArgb()) })
                Slider(value = c.blue, onValueChange = { onChange(Color(c.red, c.green, it).toArgb()) })
            }
        }
    )
}
