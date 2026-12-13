package com.ipodlauncher

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpF
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalLauncher = staticCompositionLocalOf<(AppInfo, Rect) -> Unit> { { _, _ -> } }

class LaunchAnim(val app: AppInfo, val rect: Rect, val launched: Boolean)

@Composable
fun LauncherRoot(apps: List<AppInfo>, prefs: Prefs, env: MainActivity) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val activity = ctx as? ComponentActivity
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
    var homeLayout by remember { mutableStateOf(prefs.layout("home")) }
    var allLayout by remember { mutableStateOf(prefs.layout("all")) }
    var panelRect by remember { mutableStateOf(Rect.Zero) }
    var anim by remember { mutableStateOf<LaunchAnim?>(null) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(dark) {
        val t = android.graphics.Color.TRANSPARENT
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
    }

    // Nhấn Home / vuốt Home: luôn về trang Home có vòng tròn nút
    LaunchedEffect(env.homeTick) {
        if (env.homeTick > 0) {
            searching = false
            showSettings = false
            if (pager.currentPage != 1) pager.animateScrollToPage(1)
        }
    }

    // Hiệu ứng thu về khi quay lại launcher sau khi mở app
    DisposableEffect(activity) {
        val lc = activity?.lifecycle
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && anim?.launched == true) {
                scope.launch {
                    progress.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
                    anim = null
                }
            }
        }
        lc?.addObserver(obs)
        onDispose { lc?.removeObserver(obs) }
    }
    val launchedFlag = anim?.launched == true
    LaunchedEffect(launchedFlag) {
        if (launchedFlag) {
            delay(1600)
            val lc = activity?.lifecycle
            if (anim?.launched == true && lc != null && lc.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                progress.animateTo(0f, tween(260))
                anim = null
            }
        }
    }

    fun startLaunch(app: AppInfo, r: Rect) {
        if (anim != null) return
        val rect = if (r.width > 4f && r.height > 4f) r else panelRect
        anim = LaunchAnim(app, rect, false)
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            anim = anim?.let { LaunchAnim(it.app, it.rect, true) }
            launchApp(ctx, view, app, rect, noAnim = true)
        }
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
            "app" -> {
                val target = apps.firstOrNull { it.key == a.arg }
                if (target != null) {
                    startLaunch(target, panelRect)
                } else {
                    ComponentName.unflattenFromString(a.arg)?.let {
                        launchComponent(ctx, view, it, centerRect(view))
                    }
                }
            }
            "shortcut" -> launchShortcut(ctx, a.arg)
            else -> {}
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pal.bgTop, pal.bg)))
            .pointerInput(Unit) {
                // kéo xuống ở chỗ trống: thông báo; kéo lên ở chỗ trống: tìm kiếm
                var total = 0f
                val th = 90.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total > th) openNotificationShade(ctx)
                        else if (total < -th) runAction(BtnAction("search"))
                    },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy }
                )
            }
    ) {
        CompositionLocalProvider(LocalLauncher provides { a, r -> startLaunch(a, r) }) {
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
                            layout = homeLayout,
                            onLayout = { n ->
                                homeLayout = n
                                prefs.saveLayout("home", n)
                            },
                            pal = pal,
                            buttons = buttons,
                            searching = searching,
                            onSearching = { searching = it },
                            onAction = { runAction(it) },
                            onSettings = { showSettings = true },
                            onPanelRect = { panelRect = it }
                        )
                        else -> AllAppsPage(
                            apps = apps,
                            pal = pal,
                            homeLayout = homeLayout,
                            onHomeLayout = { n ->
                                homeLayout = n
                                prefs.saveLayout("home", n)
                            },
                            allLayout = allLayout,
                            onAllLayout = { n ->
                                allLayout = n
                                prefs.saveLayout("all", n)
                            },
                            onSettings = { showSettings = true }
                        )
                    }
                }
            }
        }

        // lớp hiệu ứng mở / thu app: bung từ dòng app ra toàn màn hình và thu ngược về
        val a = anim
        if (a != null) {
            Canvas(Modifier.fillMaxSize()) {
                val f = progress.value
                val l = lerpF(a.rect.left, 0f, f)
                val t = lerpF(a.rect.top, 0f, f)
                val r = lerpF(a.rect.right, size.width, f)
                val b = lerpF(a.rect.bottom, size.height, f)
                val alpha = (f * 4f).coerceAtMost(1f)
                drawRoundRect(
                    color = lerp(pal.screenTop, pal.bg, f).copy(alpha = alpha),
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                    cornerRadius = CornerRadius(lerpF(10.dp.toPx(), 0f, f))
                )
                val s = lerpF(26.dp.toPx(), 96.dp.toPx(), f).toInt()
                val cx = ((l + r) / 2f).toInt()
                val cy = ((t + b) / 2f).toInt()
                drawImage(
                    image = a.app.icon,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(a.app.icon.width, a.app.icon.height),
                    dstOffset = IntOffset(cx - s / 2, cy - s / 2),
                    dstSize = IntSize(s, s),
                    alpha = (0.35f + f * 0.65f).coerceAtMost(1f)
                )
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
            apps = apps,
            homeLayout = homeLayout,
            onHomeLayout = { n ->
                homeLayout = n
                prefs.saveLayout("home", n)
            },
            buttons = buttons,
            onSetButton = { i, a ->
                prefs.setButton(i, a)
                buttons = buttons.toMutableList().also { l -> l[i] = a }
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
fun HomePage(
    apps: List<AppInfo>,
    layout: Layout?,
    onLayout: (Layout?) -> Unit,
    pal: Palette,
    buttons: List<BtnAction>,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    onAction: (BtnAction) -> Unit,
    onSettings: () -> Unit,
    onPanelRect: (Rect) -> Unit
) {
    val ctx = LocalContext.current
    val launcher = LocalLauncher.current
    val focusManager = LocalFocusManager.current
    val haptics = remember { Haptics(ctx) }
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    var selected by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var menuTarget by remember { mutableStateOf<DItem?>(null) }
    val notifs = NotifStore.byPkg

    val searchEntries: List<ListEntry> = remember(apps, query, searching) {
        if (!searching) emptyList()
        else if (query.isBlank()) apps.sortedByDescending { Stats.count(it.key) }.take(10).map { AppEntry(it) }
        else apps.filter { it.label.contains(query, ignoreCase = true) }.map { AppEntry(it) }
    }
    val baseEntries = remember(apps, layout) { entriesHome(apps, layout) }
    val entries: List<ListEntry> = if (searching) searchEntries else floatNotified(baseEntries, notifs)
    val display = buildDisplay(entries, expanded, notifs)
    val selectable = display.filter { it is DApp || it is DFolder }
    val footer: String? =
        if (searching && query.isNotBlank()) "Tìm \"" + query + "\" trên Google" else null
    val maxIndex = selectable.size - 1 + (if (footer != null) 1 else 0)
    val selectedKey: String? = selectable.getOrNull(selected)?.key
    val footerSelected = footer != null && selected == selectable.size

    fun toggle(k: String) {
        expanded = if (expanded.contains(k)) expanded - k else expanded + k
    }

    fun lazyIndexOfSelected(): Int =
        if (selectedKey == null) display.size else display.indexOfFirst { it.key == selectedKey }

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
    LaunchedEffect(selected, display.size) {
        val li = lazyIndexOfSelected()
        val vis = state.layoutInfo.visibleItemsInfo
        if (li >= 0 && vis.isNotEmpty()) {
            val first = vis.first().index
            val last = vis.last().index
            if (li <= first) {
                state.scrollToItem(li)
            } else if (li >= last) {
                state.scrollToItem((li - vis.size + 2).coerceAtLeast(0))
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
        launcher(app, r)
        if (searching) onSearching(false)
    }

    fun selectedRect(): Rect {
        val li = lazyIndexOfSelected()
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { x -> x.index == li }
            ?: return Rect.Zero
        val top = listBounds.top + info.offset
        return Rect(listBounds.left, top, listBounds.right, top + info.size)
    }

    // Nút giữa: app có thông báo => bấm vào biểu tượng thông báo; còn lại => mở app
    fun center() {
        val item = selectable.getOrNull(selected)
        if (item == null) {
            if (footer != null) doGoogle()
            return
        }
        when (item) {
            is DFolder -> toggle(item.expandKey)
            is DApp -> {
                val l = notifs[item.app.component.packageName]
                if (!l.isNullOrEmpty()) toggle(item.expandKey) else launchShown(item.app, selectedRect())
            }
            else -> {}
        }
    }

    fun openNotif(n: NotifItem) {
        try {
            n.intent?.send()
        } catch (_: Exception) {
        }
        if (searching) onSearching(false)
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
                display = display,
                selectedKey = selectedKey,
                footerSelected = footerSelected,
                state = state,
                pal = pal,
                notifs = notifs,
                modifier = Modifier.onGloballyPositioned {
                    listBounds = it.boundsInWindow()
                    onPanelRect(listBounds)
                },
                footer = footer,
                onFooter = { doGoogle() },
                onTap = { item, r ->
                    when (item) {
                        is DApp -> launchShown(item.app, r)
                        is DFolder -> toggle(item.expandKey)
                        else -> {}
                    }
                },
                onBadge = { item ->
                    when (item) {
                        is DApp -> toggle(item.expandKey)
                        is DFolder -> toggle(item.expandKey)
                        else -> {}
                    }
                },
                onLong = { item -> menuTarget = item },
                onNotifClick = { n -> openNotif(n) },
                onNotifDismiss = { n -> NotifService.cancel(n.key) }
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

    menuTarget?.let { t ->
        ItemMenu(
            target = t,
            kind = if (searching) 2 else 0,
            apps = apps,
            homeLayout = layout,
            onHomeLayout = onLayout,
            allLayout = null,
            onAllLayout = {},
            onDismiss = { menuTarget = null }
        )
    }
}

@Composable
fun AllAppsPage(
    apps: List<AppInfo>,
    pal: Palette,
    homeLayout: Layout?,
    onHomeLayout: (Layout?) -> Unit,
    allLayout: Layout?,
    onAllLayout: (Layout?) -> Unit,
    onSettings: () -> Unit
) {
    val launcher = LocalLauncher.current
    val state = rememberLazyListState()
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var menuTarget by remember { mutableStateOf<DItem?>(null) }
    val notifs = NotifStore.byPkg
    val entries = remember(apps, allLayout) { entriesAll(apps, allLayout) }
    val display = buildDisplay(entries, expanded, notifs)

    fun toggle(k: String) {
        expanded = if (expanded.contains(k)) expanded - k else expanded + k
    }

    ScreenFrame(
        pal = pal,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        header = { ScreenHeader(title = "All Apps", pal = pal, onLongPress = onSettings) }
    ) {
        AppList(
            display = display,
            selectedKey = null,
            footerSelected = false,
            state = state,
            pal = pal,
            notifs = notifs,
            onTap = { item, r ->
                when (item) {
                    is DApp -> launcher(item.app, r)
                    is DFolder -> toggle(item.expandKey)
                    else -> {}
                }
            },
            onBadge = { item ->
                when (item) {
                    is DApp -> toggle(item.expandKey)
                    is DFolder -> toggle(item.expandKey)
                    else -> {}
                }
            },
            onLong = { item -> menuTarget = item },
            onNotifClick = { n ->
                try {
                    n.intent?.send()
                } catch (_: Exception) {
                }
            },
            onNotifDismiss = { n -> NotifService.cancel(n.key) }
        )
    }

    menuTarget?.let { t ->
        ItemMenu(
            target = t,
            kind = 1,
            apps = apps,
            homeLayout = homeLayout,
            onHomeLayout = onHomeLayout,
            allLayout = allLayout,
            onAllLayout = onAllLayout,
            onDismiss = { menuTarget = null }
        )
    }
}

/** Khung màn hình: nổi lên nhẹ so với nền, thanh tiêu đề nổi lên nhẹ so với list. */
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
    leading: (@Composable () -> Unit)? = null,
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
            if (leading != null) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 2.dp)
                ) { leading() }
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
}

@Composable
fun AppList(
    display: List<DItem>,
    selectedKey: String?,
    footerSelected: Boolean,
    state: LazyListState,
    pal: Palette,
    notifs: Map<String, List<NotifItem>>,
    modifier: Modifier = Modifier,
    footer: String? = null,
    onFooter: () -> Unit = {},
    onTap: (DItem, Rect) -> Unit,
    onBadge: (DItem) -> Unit,
    onLong: (DItem) -> Unit,
    onNotifClick: (NotifItem) -> Unit,
    onNotifDismiss: (NotifItem) -> Unit
) {
    val hlBrush = Brush.verticalGradient(listOf(lerp(pal.highlight, Color.White, 0.18f), pal.highlight))
    val band1 = lerp(pal.bg, Color.White, if (pal.dark) 0.10f else 0.35f)
    val band2 = lerp(pal.bg, Color.White, if (pal.dark) 0.20f else 0.55f)
    LazyColumn(state = state, modifier = modifier.fillMaxSize()) {
        itemsIndexed(display, key = { _, d -> d.key }) { idx, d ->
            val prevDepth = if (idx > 0) display[idx - 1].depth else 0
            val nextDepth = if (idx < display.lastIndex) display[idx + 1].depth else 0
            val bg = when (d.depth) {
                0 -> Color.Transparent
                1 -> band1
                else -> band2
            }
            // ranh giới sắc mảnh giữa lớp ngoài và lớp "cửa" bên trong
            val frame = Modifier
                .animateItem()
                .fillMaxWidth()
                .background(bg)
                .drawBehind {
                    val h1 = 1.dp.toPx()
                    val soft = 3.dp.toPx()
                    if (d.depth > prevDepth) {
                        drawRect(Color.Black.copy(alpha = 0.30f), Offset.Zero, Size(size.width, h1))
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.14f), Color.Transparent),
                                startY = h1,
                                endY = h1 + soft
                            ),
                            Offset(0f, h1),
                            Size(size.width, soft)
                        )
                    }
                    if (d.depth > nextDepth) {
                        drawRect(
                            Color.Black.copy(alpha = 0.30f),
                            Offset(0f, size.height - h1),
                            Size(size.width, h1)
                        )
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f)),
                                startY = size.height - h1 - soft,
                                endY = size.height - h1
                            ),
                            Offset(0f, size.height - h1 - soft),
                            Size(size.width, soft)
                        )
                    }
                }
            when (d) {
                is DApp -> AppRow(
                    d = d,
                    selected = d.key == selectedKey,
                    count = notifs[d.app.component.packageName]?.size ?: 0,
                    pal = pal,
                    hlBrush = hlBrush,
                    rowMod = frame,
                    onTap = { r -> onTap(d, r) },
                    onBadge = { onBadge(d) },
                    onLong = { onLong(d) }
                )
                is DFolder -> FolderRow(
                    d = d,
                    selected = d.key == selectedKey,
                    count = folderNotifCount(d, notifs),
                    pal = pal,
                    hlBrush = hlBrush,
                    rowMod = frame,
                    onTap = { r -> onTap(d, r) },
                    onBadge = { onBadge(d) },
                    onLong = { onLong(d) }
                )
                is DBand -> NotifRows(d, pal, frame, onNotifClick, onNotifDismiss)
            }
        }
        if (footer != null) {
            item(key = "footer") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .then(if (footerSelected) Modifier.background(hlBrush) else Modifier)
                        .clickable { onFooter() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val fg = if (footerSelected) pal.highlightFg else pal.screenFg
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(fg.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("G", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        footer,
                        color = fg,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AppRow(
    d: DApp,
    selected: Boolean,
    count: Int,
    pal: Palette,
    hlBrush: Brush,
    rowMod: Modifier,
    onTap: (Rect) -> Unit,
    onBadge: () -> Unit,
    onLong: () -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val tap = rememberUpdatedState(onTap)
    val lp = rememberUpdatedState(onLong)
    Row(
        rowMod
            .height(44.dp)
            .then(if (selected) Modifier.background(hlBrush) else Modifier)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap.value(bounds) },
                    onLongPress = { lp.value() }
                )
            }
            .padding(start = if (d.depth > 0) 26.dp else 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            bitmap = d.app.icon,
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            d.app.label,
            color = if (selected) pal.highlightFg else pal.screenFg,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            NotifBadge(count, pal) { onBadge() }
        }
    }
}

@Composable
private fun FolderRow(
    d: DFolder,
    selected: Boolean,
    count: Int,
    pal: Palette,
    hlBrush: Brush,
    rowMod: Modifier,
    onTap: (Rect) -> Unit,
    onBadge: () -> Unit,
    onLong: () -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val tap = rememberUpdatedState(onTap)
    val lp = rememberUpdatedState(onLong)
    val fg = if (selected) pal.highlightFg else pal.screenFg
    Row(
        rowMod
            .height(44.dp)
            .then(if (selected) Modifier.background(hlBrush) else Modifier)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap.value(bounds) },
                    onLongPress = { lp.value() }
                )
            }
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(26.dp)) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = fg.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.06f, h * 0.22f),
                size = Size(w * 0.88f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
            drawRoundRect(
                color = fg.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.06f, h * 0.14f),
                size = Size(w * 0.4f, h * 0.2f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            d.name,
            color = fg,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            NotifBadge(count, pal) { onBadge() }
        } else {
            Text(
                d.apps.size.toString(),
                color = fg.copy(alpha = 0.55f),
                fontSize = 14.sp,
                modifier = Modifier.padding(end = 10.dp)
            )
        }
    }
}

@Composable
private fun NotifRows(
    d: DBand,
    pal: Palette,
    frame: Modifier,
    onClick: (NotifItem) -> Unit,
    onDismiss: (NotifItem) -> Unit
) {
    Column(frame) {
        d.list.forEach { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable { onClick(n) }
                    .padding(
                        start = if (d.depth > 1) 38.dp else 24.dp,
                        end = 4.dp,
                        top = 10.dp,
                        bottom = 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    if (n.title.isNotBlank()) {
                        Text(
                            n.title,
                            color = pal.screenFg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (n.text.isNotBlank()) {
                        Text(
                            n.text,
                            color = pal.screenFg.copy(alpha = 0.75f),
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (n.clearable) {
                    Text(
                        "✕",
                        color = pal.screenFg.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clickable { onDismiss(n) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/** Badge tròn nổi lên nhẹ, cùng màu thanh banner, ở bên phải mỗi dòng app. */
@Composable
private fun NotifBadge(count: Int, pal: Palette, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(26.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))
                    ),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (count > 99) "99+" else count.toString(),
                color = pal.screenFg,
                fontSize = if (count > 99) 9.sp else 12.sp,
                fontWeight = FontWeight.Bold
            )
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
    apps: List<AppInfo>,
    homeLayout: Layout?,
    onHomeLayout: (Layout?) -> Unit,
    buttons: List<BtnAction>,
    onSetButton: (Int, BtnAction) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    var pick by remember { mutableIntStateOf(-1) }
    var showHome by remember { mutableStateOf(false) }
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
                Text("Màn hình Home", fontWeight = FontWeight.Bold)
                Text(
                    "Ứng dụng hiện trên Home: " +
                        (if (homeLayout == null) "tất cả" else homeLayout.homeKeys().size.toString() + " app"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showHome = true }
                        .padding(vertical = 12.dp)
                )

                Spacer(Modifier.height(8.dp))
                Text("Thông báo", fontWeight = FontWeight.Bold)
                Text(
                    if (isNotifAccessEnabled(ctx)) "Đã cấp quyền đọc thông báo (bấm để xem lại)"
                    else "Bấm để cấp quyền đọc thông báo (hiện số thông báo ở mỗi app)",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openSystemSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                        .padding(vertical = 12.dp)
                )
                Text(
                    "Trợ năng: bật nếu kéo xuống chưa mở được thông báo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openSystemSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                        .padding(vertical = 12.dp)
                )

                Spacer(Modifier.height(8.dp))
                Text("Widget", fontWeight = FontWeight.Bold)
                Text("Bo góc: " + ws.radius + "dp", fontSize = 13.sp)
                Slider(
                    value = ws.radius / 40f,
                    onValueChange = { onWidgetStyle(ws.copy(radius = (it * 40f).toInt())) }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ẩn tên app/widget hiện trong widget", modifier = Modifier.weight(1f))
                    Switch(
                        checked = ws.hideLabel,
                        onCheckedChange = { onWidgetStyle(ws.copy(hideLabel = it)) }
                    )
                }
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
    if (showHome) {
        HomeAppsPicker(
            apps = apps,
            layout = homeLayout,
            onLayout = onHomeLayout,
            onDismiss = { showHome = false }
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
            PickItem(a.label) { onPick(BtnAction("app", a.key, a.label)) }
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
