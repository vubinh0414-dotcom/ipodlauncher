package com.ipodlauncher

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LauncherRoot(apps: List<AppInfo>, prefs: Prefs, env: MainActivity) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var ts by remember { mutableStateOf(prefs.themeState()) }
    val sysDark = isSystemInDarkTheme()
    val dark = if (ts.auto) sysDark else ts.forceDark
    val baseInt = if (dark) ts.darkBase else ts.lightBase
    var buttons by remember { mutableStateOf(List(4) { prefs.button(it) }) }
    val pal = remember(baseInt, dark) { makePalette(Color(baseInt), dark) }
    val pager = rememberPagerState(initialPage = 1) { 3 }
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var wstyle by remember { mutableStateOf(prefs.widgetStyle()) }

    LaunchedEffect(dark) {
        val t = android.graphics.Color.TRANSPARENT
        (ctx as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
    }

    BackHandler(enabled = pager.currentPage != 1 && !searching) {
        scope.launch { pager.animateScrollToPage(1) }
    }
    BackHandler(enabled = searching) { searching = false }

    fun runAction(a: BtnAction) {
        when (a.type) {
            "settings" -> showSettings = true
            "search" -> {
                searching = true
                scope.launch { if (pager.currentPage != 1) pager.animateScrollToPage(1) }
            }
            "page" -> scope.launch { pager.animateScrollToPage(a.arg.toIntOrNull() ?: 1) }
            "app" -> ComponentName.unflattenFromString(a.arg)?.let {
                launchComponent(ctx, view, it, centerRect(view))
            }
            "shortcut" -> launchShortcut(ctx, a.arg)
            else -> {}
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pal.bgTop, pal.bg)))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> WidgetPage(pal, env, prefs, wstyle) { showSettings = true }
                    1 -> HomePage(
                        apps = apps,
                        pal = pal,
                        buttons = buttons,
                        searching = searching,
                        onSearching = { searching = it },
                        onAction = { runAction(it) },
                        onSettings = { showSettings = true }
                    )
                    else -> AllAppsPage(apps, pal) { showSettings = true }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            ts = ts,
            dark = dark,
            onTheme = { n ->
                ts = n
                prefs.saveTheme(n)
            },
            ws = wstyle,
            onWidgetStyle = { n ->
                wstyle = n
                prefs.saveWidgetStyle(n)
            },
            buttons = buttons,
            apps = apps,
            onSetButton = { i, a ->
                prefs.setButton(i, a)
                buttons = buttons.toMutableList().also { l -> l[i] = a }
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
fun PlaceholderPage(text: String, pal: Palette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = pal.screenFg, fontSize = 18.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun HomePage(
    apps: List<AppInfo>,
    pal: Palette,
    buttons: List<BtnAction>,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    onAction: (BtnAction) -> Unit,
    onSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val haptics = remember { Haptics(ctx) }
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    var selected by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }

    val shown = remember(apps, query, searching) {
        when {
            !searching -> apps
            query.isBlank() ->
                apps.sortedByDescending { Stats.count(it.component.flattenToString()) }.take(10)
            else -> apps.filter { it.label.contains(query, ignoreCase = true) }
        }
    }
    val footer: String? =
        if (searching && query.isNotBlank()) "Tìm \"" + query + "\" trên Google" else null
    val maxIndex = shown.size - 1 + (if (footer != null) 1 else 0)

    LaunchedEffect(searching) {
        if (searching) {
            try {
                focus.requestFocus()
            } catch (_: Exception) {
            }
        } else {
            query = ""
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(query, searching) {
        selected = 0
        state.scrollToItem(0)
    }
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
        if (maxIndex < 0) return
        selected = (selected + delta).coerceIn(0, maxIndex)
    }

    fun doGoogle() {
        if (query.isNotBlank()) {
            webSearch(ctx, query)
            onSearching(false)
        }
    }

    fun launchShown(app: AppInfo, r: Rect) {
        launchApp(ctx, view, app, r)
        if (searching) onSearching(false)
    }

    fun center() {
        if (selected < shown.size) {
            launchShown(shown[selected], centerRect(view))
        } else if (footer != null) {
            doGoogle()
        }
    }

    fun handleButton(i: Int) {
        val a = buttons.getOrNull(i) ?: return
        when (a.type) {
            "pgup" -> move(-7)
            "pgdn" -> move(7)
            else -> onAction(a)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenFrame(
            pal = pal,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            header = {
                ScreenHeader(
                    title = "Apps",
                    pal = pal,
                    onLongPress = onSettings,
                    searching = searching,
                    query = query,
                    onQuery = { query = it },
                    onSubmit = { doGoogle() },
                    onClose = { onSearching(false) },
                    focus = focus
                )
            }
        ) {
            AppList(
                apps = shown,
                selected = selected,
                state = state,
                textColor = pal.screenFg,
                highlight = pal.highlight,
                highlightFg = pal.highlightFg,
                footer = footer,
                onFooter = { doGoogle() },
                onLaunch = { app, r -> launchShown(app, r) }
            )
        }
        Spacer(Modifier.height(30.dp))
        ClickWheel(
            modifier = Modifier.fillMaxWidth(0.85f),
            wheel = pal.wheel,
            center = pal.center,
            labelColor = pal.label,
            shadow = pal.shadow,
            labels = buttons.map { it.label },
            haptics = haptics,
            onStep = { move(it) },
            onButton = { handleButton(it) },
            onCenter = { center() }
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun AllAppsPage(apps: List<AppInfo>, pal: Palette, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state = rememberLazyListState()
    ScreenFrame(
        pal = pal,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        header = { ScreenHeader(title = "All Apps", pal = pal, onLongPress = onSettings) }
    ) {
        AppList(
            apps = apps,
            selected = -1,
            state = state,
            textColor = pal.screenFg,
            highlight = pal.highlight,
            highlightFg = pal.highlightFg,
            onLaunch = { app, r -> launchApp(ctx, view, app, r) }
        )
    }
}

/** Khung màn hình: nổi lên so với nền, thanh tiêu đề nổi lên so với list. */
@Composable
fun ScreenFrame(
    pal: Palette,
    modifier: Modifier,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .shadow(
                2.dp, shape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(pal.screenTop, pal.screenBottom)))
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.03f))
                ),
                shape
            )
    ) {
        header()
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.Black.copy(alpha = 0.30f))
        )
        Box(Modifier.fillMaxSize()) {
            content()
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent)
                        )
                    )
            )
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    pal: Palette,
    onLongPress: () -> Unit,
    searching: Boolean = false,
    query: String = "",
    onQuery: (String) -> Unit = {},
    onSubmit: () -> Unit = {},
    onClose: () -> Unit = {},
    focus: FocusRequester? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
            .pointerInput(searching) {
                if (!searching) detectTapGestures(onLongPress = { onLongPress() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (searching) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = pal.screenFg, fontSize = 16.sp),
                    cursorBrush = SolidColor(pal.screenFg),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .weight(1f)
                        .then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Tìm app hoặc Google…",
                                    color = pal.screenFg.copy(alpha = 0.5f),
                                    fontSize = 16.sp
                                )
                            }
                            inner()
                        }
                    }
                )
                Text(
                    "✕",
                    color = pal.screenFg.copy(alpha = 0.8f),
                    fontSize = 16.sp,
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        } else {
            Text(title, color = pal.screenFg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (trailing != null) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            ) { trailing() }
        }
    }
}

@Composable
fun AppList(
    apps: List<AppInfo>,
    selected: Int,
    state: LazyListState,
    textColor: Color,
    highlight: Color,
    highlightFg: Color,
    footer: String? = null,
    onFooter: () -> Unit = {},
    onLaunch: (AppInfo, Rect) -> Unit
) {
    val hlBrush = Brush.verticalGradient(listOf(lerp(highlight, Color.White, 0.18f), highlight))
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(apps, key = { _, a -> a.component.flattenToString() }) { i, app ->
            var bounds by remember { mutableStateOf(Rect.Zero) }
            val sel = i == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .then(if (sel) Modifier.background(hlBrush) else Modifier)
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
                    color = if (sel) highlightFg else textColor,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (footer != null) {
            item(key = "footer") {
                val sel = selected == apps.size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .then(if (sel) Modifier.background(hlBrush) else Modifier)
                        .clickable { onFooter() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background((if (sel) highlightFg else textColor).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("G", color = if (sel) highlightFg else textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        footer,
                        color = if (sel) highlightFg else textColor,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun describe(a: BtnAction?): String {
    if (a == null) return "Không"
    return when (a.type) {
        "settings" -> "Cài đặt"
        "pgup" -> "Cuộn lên 1 trang"
        "pgdn" -> "Cuộn xuống 1 trang"
        "page" -> "Trang: " + a.label
        "search" -> "Tìm kiếm"
        "app" -> "App: " + a.label
        "shortcut" -> "Shortcut: " + a.label
        else -> "Không"
    }
}

@Composable
fun SettingsDialog(
    ts: ThemeState,
    dark: Boolean,
    onTheme: (ThemeState) -> Unit,
    ws: WidgetStyle,
    onWidgetStyle: (WidgetStyle) -> Unit,
    buttons: List<BtnAction>,
    apps: List<AppInfo>,
    onSetButton: (Int, BtnAction) -> Unit,
    onDismiss: () -> Unit
) {
    var pick by remember { mutableIntStateOf(-1) }
    val baseInt = if (dark) ts.darkBase else ts.lightBase
    val c = Color(baseInt)
    val slots = listOf("Trên", "Trái", "Phải", "Dưới")

    fun setBase(v: Int) {
        onTheme(if (dark) ts.copy(darkBase = v) else ts.copy(lightBase = v))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Xong") } },
        title = { Text("Cài đặt") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Theme có sẵn", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemePresets.forEach { p ->
                        val cur = if (p.dark) ts.darkBase else ts.lightBase
                        val on = p.base.toArgb() == cur && p.dark == dark
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(p.base)
                                .border(
                                    if (on) 3.dp else 1.dp,
                                    if (on) Color(0xFF2F7FE8) else Color.Gray,
                                    CircleShape
                                )
                                .clickable {
                                    val n = if (p.dark) ts.copy(darkBase = p.base.toArgb())
                                    else ts.copy(lightBase = p.base.toArgb())
                                    onTheme(if (ts.auto) n else n.copy(forceDark = p.dark))
                                }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tự động theo hệ thống", modifier = Modifier.weight(1f))
                    Switch(
                        checked = ts.auto,
                        onCheckedChange = { onTheme(ts.copy(auto = it, forceDark = dark)) }
                    )
                }
                if (!ts.auto) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Nền tối", modifier = Modifier.weight(1f))
                        Switch(
                            checked = ts.forceDark,
                            onCheckedChange = { onTheme(ts.copy(forceDark = it)) }
                        )
                    }
                }
                Text(
                    "Màu chủ đạo (" + (if (dark) "nền tối" else "nền sáng") + ")",
                    fontWeight = FontWeight.Bold
                )
                Slider(value = c.red, onValueChange = { setBase(Color(it, c.green, c.blue).toArgb()) })
                Slider(value = c.green, onValueChange = { setBase(Color(c.red, it, c.blue).toArgb()) })
                Slider(value = c.blue, onValueChange = { setBase(Color(c.red, c.green, it).toArgb()) })
                Spacer(Modifier.height(8.dp))
                Text("Widget", fontWeight = FontWeight.Bold)
                Text("Bo góc: " + ws.radius + "dp", fontSize = 13.sp)
                Slider(
                    value = ws.radius / 40f,
                    onValueChange = { onWidgetStyle(ws.copy(radius = (it * 40f).toInt())) }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nền trong suốt (chỉ giữ chữ)", modifier = Modifier.weight(1f))
                    Switch(
                        checked = ws.transparent,
                        onCheckedChange = { onWidgetStyle(ws.copy(transparent = it)) }
                    )
                }
                if (ws.transparent) {
                    Text("Màu chữ widget", fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0xFFFFFFFF, 0xFF000000, 0xFFD0D0D8, 0xFF2F7FE8, 0xFFFFA726, 0xFF66BB6A).forEach { v ->
                            val col = Color(v)
                            val on = col.toArgb() == ws.textColor
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        if (on) 3.dp else 1.dp,
                                        if (on) Color(0xFF2F7FE8) else Color.Gray,
                                        CircleShape
                                    )
                                    .clickable { onWidgetStyle(ws.copy(textColor = col.toArgb())) }
                            )
                        }
                    }
                    val wc = Color(ws.textColor)
                    Slider(value = wc.red, onValueChange = { onWidgetStyle(ws.copy(textColor = Color(it, wc.green, wc.blue).toArgb())) })
                    Slider(value = wc.green, onValueChange = { onWidgetStyle(ws.copy(textColor = Color(wc.red, it, wc.blue).toArgb())) })
                    Slider(value = wc.blue, onValueChange = { onWidgetStyle(ws.copy(textColor = Color(wc.red, wc.green, it).toArgb())) })
                }
                Spacer(Modifier.height(8.dp))
                Text("4 nút vòng tròn", fontWeight = FontWeight.Bold)
                slots.forEachIndexed { i, s ->
                    Text(
                        s + ": " + describe(buttons.getOrNull(i)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pick = i }
                            .padding(vertical = 12.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "Mẹo: nhấn giữ thanh tiêu đề (Apps / All Apps) để mở lại cài đặt.",
                    fontSize = 12.sp
                )
            }
        }
    )
    if (pick >= 0) {
        ActionPicker(
            slot = slots[pick],
            apps = apps,
            onPick = {
                onSetButton(pick, it)
                pick = -1
            },
            onDismiss = { pick = -1 }
        )
    }
}

private class PickItem(val label: String, val onClick: () -> Unit)

@Composable
fun ActionPicker(
    slot: String,
    apps: List<AppInfo>,
    onPick: (BtnAction) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    var stage by remember { mutableStateOf("root") }
    var pkg by remember { mutableStateOf("") }
    var shortcuts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }

    fun back() {
        if (stage == "root") onDismiss() else stage = "root"
    }

    val items: List<PickItem> = when (stage) {
        "apps" -> apps.map { a ->
            PickItem(a.label) { onPick(BtnAction("app", a.component.flattenToString(), a.label)) }
        }
        "shortcutApps" -> apps.map { a ->
            PickItem(a.label) {
                pkg = a.component.packageName
                shortcuts = loadShortcuts(ctx, pkg)
                stage = "shortcuts"
            }
        }
        "shortcuts" ->
            if (shortcuts.isEmpty()) {
                listOf(PickItem("Không có shortcut (cần đặt làm launcher mặc định)") {})
            } else {
                shortcuts.map { s ->
                    PickItem(s.second) {
                        onPick(BtnAction("shortcut", pkg + "\u001E" + s.first, s.second))
                    }
                }
            }
        else -> listOf(
            PickItem("Mở app…") { stage = "apps" },
            PickItem("Shortcut của app…") { stage = "shortcutApps" },
            PickItem("Chuyển trang: Widget") { onPick(BtnAction("page", "0", "Widgets")) },
            PickItem("Chuyển trang: Home") { onPick(BtnAction("page", "1", "Home")) },
            PickItem("Chuyển trang: All Apps") { onPick(BtnAction("page", "2", "Apps")) },
            PickItem("Tìm kiếm") { onPick(BtnAction("search", "", "@search")) },
            PickItem("Cuộn lên 1 trang") { onPick(BtnAction("pgup", "", "◀◀")) },
            PickItem("Cuộn xuống 1 trang") { onPick(BtnAction("pgdn", "", "▶▶")) },
            PickItem("Cài đặt (MENU)") { onPick(BtnAction("settings", "", "MENU")) },
            PickItem("Không làm gì") { onPick(BtnAction("none", "", "")) }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nút " + slot) },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { back() }) {
                Text(if (stage == "root") "Huỷ" else "‹ Quay lại")
            }
        },
        text = {
            LazyColumn(Modifier.height(380.dp)) {
                itemsIndexed(items) { _, item ->
                    Text(
                        item.label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { item.onClick() }
                            .padding(vertical = 13.dp, horizontal = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    )
}
