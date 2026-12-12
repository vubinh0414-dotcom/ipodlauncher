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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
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

@Composable
fun LauncherRoot(apps: List<AppInfo>, prefs: Prefs) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var baseInt by remember { mutableIntStateOf(prefs.base) }
    var dark by remember { mutableStateOf(prefs.dark) }
    var buttons by remember { mutableStateOf(List(4) { prefs.button(it) }) }
    val pal = remember(baseInt, dark) { makePalette(Color(baseInt), dark) }
    val pager = rememberPagerState(initialPage = 1) { 3 }
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }

    LaunchedEffect(dark) {
        val t = android.graphics.Color.TRANSPARENT
        (ctx as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
    }

    BackHandler(enabled = pager.currentPage != 1 && !showSearch) {
        scope.launch { pager.animateScrollToPage(1) }
    }

    fun runAction(a: BtnAction) {
        when (a.type) {
            "settings" -> showSettings = true
            "search" -> showSearch = true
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
            .background(pal.bg)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> PlaceholderPage("Widget panel\n(đợt 3)", pal)
                    1 -> HomePage(
                        apps = apps,
                        pal = pal,
                        buttons = buttons,
                        onAction = { runAction(it) },
                        onSettings = { showSettings = true }
                    )
                    else -> AllAppsPage(apps, pal) { showSettings = true }
                }
            }
        }
        if (showSearch) {
            SearchOverlay(
                apps = apps,
                pal = pal,
                onLaunch = { app, r -> launchApp(ctx, view, app, r) },
                onClose = { showSearch = false }
            )
        }
    }

    if (showSettings) {
        SettingsDialog(
            baseInt = baseInt,
            dark = dark,
            onTheme = { b, d ->
                baseInt = b
                dark = d
                prefs.base = b
                prefs.dark = d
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
    onAction: (BtnAction) -> Unit,
    onSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val haptics = remember { Haptics(ctx) }
    val state = rememberLazyListState()
    var selected by remember { mutableIntStateOf(0) }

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
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(pal.screen)
                .border(1.dp, pal.screenFg.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
        ) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader("Apps", pal, onSettings)
                AppList(
                    apps = apps,
                    selected = selected,
                    state = state,
                    textColor = pal.screenFg,
                    highlight = pal.highlight,
                    highlightFg = pal.highlightFg,
                    onLaunch = { app, r -> launchApp(ctx, view, app, r) }
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ClickWheel(
            modifier = Modifier.fillMaxWidth(0.85f),
            wheel = pal.wheel,
            center = pal.center,
            labelColor = pal.label,
            labels = buttons.map { it.label },
            haptics = haptics,
            onStep = { move(it) },
            onButton = { handleButton(it) },
            onCenter = {
                apps.getOrNull(selected)?.let { app ->
                    launchApp(ctx, view, app, centerRect(view))
                }
            }
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun AllAppsPage(apps: List<AppInfo>, pal: Palette, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state = rememberLazyListState()
    Box(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(pal.screen)
            .border(1.dp, pal.screenFg.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("All Apps", pal, onSettings)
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
}

@Composable
fun ScreenHeader(title: String, pal: Palette, onLongPress: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(pal.screenFg.copy(alpha = 0.08f))
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { onLongPress() })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(title, color = pal.screenFg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                    color = if (sel) highlightFg else textColor,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    baseInt: Int,
    dark: Boolean,
    onTheme: (Int, Boolean) -> Unit,
    buttons: List<BtnAction>,
    apps: List<AppInfo>,
    onSetButton: (Int, BtnAction) -> Unit,
    onDismiss: () -> Unit
) {
    var pick by remember { mutableIntStateOf(-1) }
    val c = Color(baseInt)
    val slots = listOf("Trên", "Trái", "Phải", "Dưới")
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
                        val on = p.base.toArgb() == baseInt && p.dark == dark
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(p.base)
                                .border(
                                    if (on) 3.dp else 1.dp,
                                    if (on) Color(0xFF1B58C8) else Color.Gray,
                                    CircleShape
                                )
                                .clickable { onTheme(p.base.toArgb(), p.dark) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nền tối", modifier = Modifier.weight(1f))
                    Switch(checked = dark, onCheckedChange = { onTheme(baseInt, it) })
                }
                Text("Màu chủ đạo", fontWeight = FontWeight.Bold)
                Slider(value = c.red, onValueChange = { onTheme(Color(it, c.green, c.blue).toArgb(), dark) })
                Slider(value = c.green, onValueChange = { onTheme(Color(c.red, it, c.blue).toArgb(), dark) })
                Slider(value = c.blue, onValueChange = { onTheme(Color(c.red, c.green, it).toArgb(), dark) })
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
            PickItem("Tìm kiếm") { onPick(BtnAction("search", "", "Search")) },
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
