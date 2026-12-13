package com.ipodlauncher

import android.content.ComponentName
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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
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
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    var fullscreen by remember { mutableStateOf(prefs.fullscreen()) }
    var sysAnim by remember { mutableStateOf(prefs.sysAnim()) }
    var hidden by remember { mutableStateOf(prefs.hidden()) }
    var panelRect by remember { mutableStateOf(Rect.Zero) }
    var anim by remember { mutableStateOf<LaunchAnim?>(null) }
    val progress = remember { Animatable(0f) }
    val visibleApps = remember(apps, hidden) { apps.filter { !hidden.contains(it.key) } }

    LaunchedEffect(dark) {
        val t = android.graphics.Color.TRANSPARENT
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        )
    }

    // Toàn màn hình: ẩn thanh trạng thái, giờ/sóng/pin hiện trên banner
    LaunchedEffect(fullscreen, dark) {
        val w = activity?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fullscreen) c.hide(WindowInsetsCompat.Type.statusBars())
            else c.show(WindowInsetsCompat.Type.statusBars())
        }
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
        if (sysAnim) {
            launchApp(ctx, view, app, r)
            return
        }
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
    BackHandler(enabled = showSettings) { showSettings = false }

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
                    .displayCutoutPadding()
            ) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    when (page) {
                        0 -> WidgetPage(pal, env, prefs, wstyle) { showSettings = true }
                        1 -> HomePage(
                            apps = apps,
                            searchApps = visibleApps,
                            layout = homeLayout,
                            onLayout = { n ->
                                homeLayout = n
                                prefs.saveLayout("home", n)
                            },
                            pal = pal,
                            buttons = buttons,
                            fullscreen = fullscreen,
                            searching = searching,
                            onSearching = { searching = it },
                            onAction = { runAction(it) },
                            onSettings = { showSettings = true },
                            onPanelRect = { panelRect = it }
                        )
                        else -> AllAppsPage(
                            apps = visibleApps,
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
                            onHide = { app ->
                                hidden = hidden + app.key
                                prefs.saveHidden(hidden)
                            },
                            onSettings = { showSettings = true }
                        )
                    }
                }
            }
        }

        if (showSettings) {
            Box(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .displayCutoutPadding()
            ) {
                SettingsPage(
                    pal = pal,
                    env = env,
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
                    hidden = hidden,
                    onHidden = { n ->
                        hidden = n
                        prefs.saveHidden(n)
                    },
                    fullscreen = fullscreen,
                    onFullscreen = { b ->
                        fullscreen = b
                        prefs.saveFullscreen(b)
                    },
                    sysAnim = sysAnim,
                    onSysAnim = { b ->
                        sysAnim = b
                        prefs.saveSysAnim(b)
                    },
                    buttons = buttons,
                    onSetButton = { i, a ->
                        prefs.setButton(i, a)
                        buttons = buttons.toMutableList().also { l -> l[i] = a }
                    },
                    onClose = { showSettings = false }
                )
            }
        }

        // lớp hiệu ứng mở / thu app: bung từ dòng app ra toàn màn hình và thu ngược về
        val la = anim
        if (la != null) {
            Canvas(Modifier.fillMaxSize()) {
                val f = progress.value
                val l = lerpF(la.rect.left, 0f, f)
                val t = lerpF(la.rect.top, 0f, f)
                val r = lerpF(la.rect.right, size.width, f)
                val b = lerpF(la.rect.bottom, size.height, f)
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
                    image = la.app.icon,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = IntSize(la.app.icon.width, la.app.icon.height),
                    dstOffset = IntOffset(cx - s / 2, cy - s / 2),
                    dstSize = IntSize(s, s),
                    alpha = (0.35f + f * 0.65f).coerceAtMost(1f)
                )
            }
        }
    }
}

@Composable
fun HomePage(
    apps: List<AppInfo>,
    searchApps: List<AppInfo>,
    layout: Layout?,
    onLayout: (Layout?) -> Unit,
    pal: Palette,
    buttons: List<BtnAction>,
    fullscreen: Boolean,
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
    val drag = remember { DragCtl() }
    var selected by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var menuTarget by remember { mutableStateOf<DItem?>(null) }
    val notifs = NotifStore.byPkg

    val searchEntries: List<ListEntry> = remember(searchApps, query, searching) {
        if (!searching) emptyList()
        else if (query.isBlank()) searchApps.sortedByDescending { Stats.count(it.key) }.take(10).map { AppEntry(it) }
        else searchApps.filter { it.label.contains(query, ignoreCase = true) }.map { AppEntry(it) }
    }
    val baseEntries = remember(apps, searchApps, layout) {
        entriesHome(if (layout == null) searchApps else apps, layout)
    }
    val entries: List<ListEntry> = if (searching) searchEntries else floatNotified(baseEntries, notifs)
    val display = buildDisplay(entries, expanded, notifs)
    val selectable = display.filter { it is DApp || it is DFolder || it is DNotif }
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
    // Vạch xanh đứng yên ở mép; nội dung trôi mượt từng chút một (không nhảy / không nháy)
    LaunchedEffect(selected, display.size) {
        val li = lazyIndexOfSelected()
        if (li < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == li }
        if (item == null) {
            val lastIdx = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            val target = if (li > lastIdx) maxOf(0, li - info.visibleItemsInfo.size + 2) else li
            state.animateScrollToItem(target)
        } else {
            val top = item.offset
            val bottom = item.offset + item.size
            if (bottom > info.viewportEndOffset) {
                state.animateScrollBy((bottom - info.viewportEndOffset).toFloat())
            } else if (top < info.viewportStartOffset) {
                state.animateScrollBy((top - info.viewportStartOffset).toFloat())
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

    fun openNotif(n: NotifItem) {
        sendPending(ctx, n.intent)
        if (searching) onSearching(false)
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
                val l = notifs[item.app.nkey]
                if (!l.isNullOrEmpty()) toggle(item.expandKey) else launchShown(item.app, selectedRect())
            }
            is DNotif -> openNotif(item.n)
        }
    }

    // Menu "check it all": mở / đóng mọi dòng có badge thông báo
    fun checkAll() {
        val keys = HashSet<String>()
        for (e in entries) {
            when (e) {
                is AppEntry -> {
                    if (notifs[e.app.nkey]?.isNotEmpty() == true) keys.add("a:" + e.app.key + "|")
                }
                is FolderEntry -> {
                    var any = false
                    for (a in e.apps) {
                        if (notifs[a.nkey]?.isNotEmpty() == true) {
                            any = true
                            keys.add("a:" + a.key + "|" + e.id)
                        }
                    }
                    if (any) keys.add("f:" + e.id)
                }
            }
        }
        if (keys.isEmpty()) return
        expanded = if (expanded.containsAll(keys)) expanded - keys else expanded + keys
    }

    fun handleButton(i: Int) {
        val a = buttons.getOrNull(i) ?: return
        when (a.type) {
            "pgup" -> move(-7)
            "pgdn" -> move(7)
            "checkall" -> checkAll()
            else -> onAction(a)
        }
    }

    fun onDropItem(dragged: DItem, hoverKey: String?) {
        if (dragged !is DApp || hoverKey == null) return
        val h = display.firstOrNull { it.key == hoverKey } ?: return
        val lay = layout ?: defaultLayout(searchApps)
        when (h) {
            is DApp -> onLayout(lay.mergeIntoFolder(h.app.key, dragged.app.key, "Thư mục"))
            is DFolder -> onLayout(lay.addToFolder(h.id, dragged.app.key))
            else -> {}
        }
    }

    val statusLead: @Composable () -> Unit = { StatusTime(pal.screenFg) }
    val statusTrail: @Composable () -> Unit = { StatusIcons(pal.screenFg) }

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
                    focus = focus,
                    leading = if (fullscreen) statusLead else null,
                    trailing = if (fullscreen) statusTrail else null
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
                expanded = expanded,
                modifier = Modifier.onGloballyPositioned {
                    listBounds = it.boundsInWindow()
                    onPanelRect(listBounds)
                },
                footer = footer,
                onFooter = { doGoogle() },
                drag = if (searching) null else drag,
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
                onMenuCancel = { menuTarget = null },
                onDrop = { dragged, hk -> onDropItem(dragged, hk) },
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
            labels = buttons.mapIndexed { i, b ->
                if ((i == 1 || i == 2) && b.type == "page") (if (i == 1) "◀◀" else "▶▶") else b.label
            },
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
            onHide = {},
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
    onHide: (AppInfo) -> Unit,
    onSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val launcher = LocalLauncher.current
    val state = rememberLazyListState()
    val drag = remember { DragCtl() }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var menuTarget by remember { mutableStateOf<DItem?>(null) }
    var selectMode by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(emptySet<String>()) }
    var naming by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    val notifs = NotifStore.byPkg
    val entries = remember(apps, allLayout) { entriesAll(apps, allLayout) }
    val display = buildDisplay(entries, expanded, notifs)

    fun toggle(k: String) {
        expanded = if (expanded.contains(k)) expanded - k else expanded + k
    }

    fun onDropItem(dragged: DItem, hoverKey: String?) {
        if (dragged !is DApp || hoverKey == null) return
        val h = display.firstOrNull { it.key == hoverKey } ?: return
        val lay = allLayout ?: defaultLayout(apps)
        when (h) {
            is DApp -> onAllLayout(lay.mergeIntoFolder(h.app.key, dragged.app.key, "Thư mục"))
            is DFolder -> onAllLayout(lay.addToFolder(h.id, dragged.app.key))
            else -> {}
        }
    }

    ScreenFrame(
        pal = pal,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        header = {
            ScreenHeader(
                title = "All Apps",
                pal = pal,
                onLongPress = onSettings,
                leading = {
                    if (selectMode) {
                        Text(
                            "✕",
                            color = pal.screenFg,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .clickable {
                                    selectMode = false
                                    checked = emptySet()
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                },
                trailing = {
                    if (selectMode) {
                        Text(
                            "Tạo (" + checked.size + ")",
                            color = pal.screenFg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    if (checked.isNotEmpty()) {
                                        folderName = ""
                                        naming = true
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    } else {
                        Text(
                            "+",
                            color = pal.screenFg,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clickable { selectMode = true }
                                .padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                    }
                }
            )
        }
    ) {
        AppList(
            display = display,
            selectedKey = null,
            footerSelected = false,
            state = state,
            pal = pal,
            notifs = notifs,
            expanded = expanded,
            drag = drag,
            selectMode = selectMode,
            checked = checked,
            onTap = { item, r ->
                when (item) {
                    is DApp -> {
                        if (selectMode) {
                            val k = item.app.key
                            checked = if (checked.contains(k)) checked - k else checked + k
                        } else {
                            launcher(item.app, r)
                        }
                    }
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
            onMenuCancel = { menuTarget = null },
            onDrop = { dragged, hk -> onDropItem(dragged, hk) },
            onNotifClick = { n -> sendPending(ctx, n.intent) },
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
            onHide = onHide,
            onDismiss = { menuTarget = null }
        )
    }

    if (naming) {
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Tạo thư mục") },
            text = {
                TextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    placeholder = { Text("Tên thư mục") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = if (folderName.isBlank()) "Thư mục" else folderName.trim()
                    val lay = allLayout ?: defaultLayout(apps)
                    onAllLayout(lay.createFolderWith(checked.toList(), n))
                    naming = false
                    selectMode = false
                    checked = emptySet()
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Huỷ") } }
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
    expanded: Set<String>,
    modifier: Modifier = Modifier,
    footer: String? = null,
    onFooter: () -> Unit = {},
    drag: DragCtl? = null,
    selectMode: Boolean = false,
    checked: Set<String> = emptySet(),
    onTap: (DItem, Rect) -> Unit,
    onBadge: (DItem) -> Unit,
    onLong: (DItem) -> Unit,
    onMenuCancel: () -> Unit = {},
    onDrop: (DItem, String?) -> Unit = { _, _ -> },
    onNotifClick: (NotifItem) -> Unit,
    onNotifDismiss: (NotifItem) -> Unit
) {
    val hlBrush = Brush.verticalGradient(listOf(lerp(pal.highlight, Color.White, 0.18f), pal.highlight))
    val band1 = lerp(pal.bg, Color.White, if (pal.dark) 0.10f else 0.35f)
    val band2 = lerp(pal.bg, Color.White, if (pal.dark) 0.20f else 0.55f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
    ) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(display, key = { _, d -> d.key }) { idx, d ->
                val prevDepth = if (idx > 0) display[idx - 1].depth else 0
                val nextDepth = if (idx < display.lastIndex) display[idx + 1].depth else 0
                val bg = when (d.depth) {
                    0 -> Color.Transparent
                    1 -> band1
                    else -> band2
                }
                val hover = drag?.hover == d.key
                // ranh giới sắc mảnh giữa lớp ngoài và lớp "cửa" bên trong
                val frame = Modifier
                    .animateItem(fadeInSpec = null, fadeOutSpec = null)
                    .fillMaxWidth()
                    .background(bg)
                    .then(if (hover) Modifier.background(pal.highlight.copy(alpha = 0.35f)) else Modifier)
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
                val canDrag = drag != null && d is DApp && !selectMode
                val cb = RowCb(
                    onTap = { r -> onTap(d, r) },
                    onHold = { if (!selectMode) onLong(d) },
                    onDragStart = {
                        if (canDrag) {
                            onMenuCancel()
                            drag?.item = d
                        }
                    },
                    onMove = { p ->
                        if (canDrag) {
                            drag?.let { dc ->
                                dc.pos = p
                                dc.hover = findHover(dc, display, d.key, p)
                            }
                        }
                    },
                    onEnd = { moved ->
                        if (moved && canDrag) {
                            drag?.let { dc ->
                                val h = dc.hover
                                dc.item = null
                                dc.hover = null
                                onDrop(d, h)
                            }
                        }
                    }
                )
                when (d) {
                    is DApp -> AppRow(
                        d = d,
                        selected = d.key == selectedKey,
                        count = notifs[d.app.nkey]?.size ?: 0,
                        pal = pal,
                        hlBrush = hlBrush,
                        rowMod = frame,
                        cb = cb,
                        drag = drag,
                        selectMode = selectMode,
                        isChecked = checked.contains(d.app.key),
                        onBadge = { onBadge(d) }
                    )
                    is DFolder -> FolderRow(
                        d = d,
                        selected = d.key == selectedKey,
                        open = expanded.contains(d.expandKey),
                        count = folderNotifCount(d, notifs),
                        pal = pal,
                        hlBrush = hlBrush,
                        rowMod = frame,
                        cb = cb,
                        drag = drag,
                        onBadge = { onBadge(d) }
                    )
                    is DNotif -> NotifRow(
                        d = d,
                        selected = d.key == selectedKey,
                        pal = pal,
                        hlBrush = hlBrush,
                        rowMod = frame,
                        onClick = onNotifClick,
                        onDismiss = onNotifDismiss
                    )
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

        // app đang được kéo: bám theo ngón tay
        val di = drag?.item
        if (drag != null && di is DApp) {
            Row(
                Modifier
                    .offset {
                        IntOffset(
                            (drag.pos.x - origin.x).toInt() - 70,
                            (drag.pos.y - origin.y).toInt() - 28
                        )
                    }
                    .shadow(6.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(pal.highlight)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    bitmap = di.app.icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(di.app.label, color = pal.highlightFg, fontSize = 15.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CheckDot(checked: Boolean, pal: Palette) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(if (checked) pal.highlight else Color.Transparent)
            .border(2.dp, if (checked) pal.highlight else pal.screenFg.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
    cb: RowCb,
    drag: DragCtl?,
    selectMode: Boolean,
    isChecked: Boolean,
    onBadge: () -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val cbs = rememberUpdatedState(cb)
    Row(
        rowMod
            .height(44.dp)
            .then(if (selected) Modifier.background(hlBrush) else Modifier)
            .onGloballyPositioned {
                bounds = it.boundsInWindow()
                drag?.bounds?.put(d.key, bounds)
            }
            .pointerInput(Unit) {
                rowGestures(
                    onTap = { cbs.value.onTap(bounds) },
                    onHold = { cbs.value.onHold() },
                    onDragStart = { cbs.value.onDragStart() },
                    onMove = { p -> cbs.value.onMove(Offset(bounds.left + p.x, bounds.top + p.y)) },
                    onEnd = { m -> cbs.value.onEnd(m) }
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
        if (selectMode) {
            CheckDot(isChecked, pal)
        } else if (count > 0) {
            NotifBadge(count, pal) { onBadge() }
        }
    }
}

/** Icon thư mục kiểu Pixel: vòng tròn xám đều màu chứa 4 icon app đầu; khi mở thì icon biến mất. */
@Composable
private fun FolderIcon(d: DFolder, open: Boolean, dark: Boolean) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (dark) Color(0xFF55565D) else Color(0xFFC4C6CC)),
        contentAlignment = Alignment.Center
    ) {
        if (!open) {
            val ic = d.apps.take(4)
            Column(
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    ic.getOrNull(0)?.let { MiniIcon(it) }
                    ic.getOrNull(1)?.let { MiniIcon(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    ic.getOrNull(2)?.let { MiniIcon(it) }
                    ic.getOrNull(3)?.let { MiniIcon(it) }
                }
            }
        }
    }
}

/** Mũi tên ">" kiểu iPod ở cuối dòng thư mục; xoay xuống khi đang mở. */
@Composable
private fun Chevron(color: Color, open: Boolean) {
    Canvas(
        Modifier
            .padding(start = 4.dp, end = 12.dp)
            .size(width = 8.dp, height = 13.dp)
            .rotate(if (open) 90f else 0f)
    ) {
        val sw = 2.dp.toPx()
        drawLine(
            color = color,
            start = Offset(1.dp.toPx(), 1.dp.toPx()),
            end = Offset(size.width - 1.dp.toPx(), size.height / 2f),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(size.width - 1.dp.toPx(), size.height / 2f),
            end = Offset(1.dp.toPx(), size.height - 1.dp.toPx()),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun MiniIcon(a: AppInfo) {
    Image(
        bitmap = a.icon,
        contentDescription = null,
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
    )
}

@Composable
private fun FolderRow(
    d: DFolder,
    selected: Boolean,
    open: Boolean,
    count: Int,
    pal: Palette,
    hlBrush: Brush,
    rowMod: Modifier,
    cb: RowCb,
    drag: DragCtl?,
    onBadge: () -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val cbs = rememberUpdatedState(cb)
    val fg = if (selected) pal.highlightFg else pal.screenFg
    Row(
        rowMod
            .height(44.dp)
            .then(if (selected) Modifier.background(hlBrush) else Modifier)
            .onGloballyPositioned {
                bounds = it.boundsInWindow()
                drag?.bounds?.put(d.key, bounds)
            }
            .pointerInput(Unit) {
                rowGestures(
                    onTap = { cbs.value.onTap(bounds) },
                    onHold = { cbs.value.onHold() },
                    onDragStart = { cbs.value.onDragStart() },
                    onMove = { p -> cbs.value.onMove(Offset(bounds.left + p.x, bounds.top + p.y)) },
                    onEnd = { m -> cbs.value.onEnd(m) }
                )
            }
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FolderIcon(d, open, pal.dark)
        Spacer(Modifier.width(11.dp))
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
        }
        Chevron(fg.copy(alpha = 0.6f), open)
    }
}

@Composable
private fun NotifRow(
    d: DNotif,
    selected: Boolean,
    pal: Palette,
    hlBrush: Brush,
    rowMod: Modifier,
    onClick: (NotifItem) -> Unit,
    onDismiss: (NotifItem) -> Unit
) {
    val ctx = LocalContext.current
    val fg = if (selected) pal.highlightFg else pal.screenFg
    val startPad = if (d.depth > 1) 38.dp else 24.dp
    var replyFor by remember { mutableIntStateOf(-1) }
    var replyText by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(replyFor) {
        if (replyFor >= 0) {
            try {
                fr.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    Column(rowMod) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(if (selected) Modifier.background(hlBrush) else Modifier)
                .clickable { onClick(d.n) }
                .padding(start = startPad, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                if (d.n.title.isNotBlank()) {
                    Text(
                        d.n.title,
                        color = fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (d.n.text.isNotBlank()) {
                    Text(
                        d.n.text,
                        color = fg.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (d.n.clearable) {
                Text(
                    "✕",
                    color = fg.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clickable { onDismiss(d.n) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
        // nút hành động của thông báo: Trả lời, Đánh dấu đã đọc...
        if (d.n.actions.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = startPad - 8.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                d.n.actions.forEachIndexed { i, a ->
                    if (i > 0) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(pal.screenFg.copy(alpha = 0.25f))
                        )
                    }
                    Text(
                        a.title,
                        color = pal.screenFg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable {
                                if (a.remote != null) {
                                    replyFor = if (replyFor == i) -1 else i
                                } else {
                                    sendPending(ctx, a.pi)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (replyFor >= 0 && replyFor < d.n.actions.size) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = startPad, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(pal.screenFg.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (replyText.isEmpty()) {
                        Text("Nhập trả lời…", color = pal.screenFg.copy(alpha = 0.45f), fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = pal.screenFg, fontSize = 14.sp),
                        cursorBrush = SolidColor(pal.screenFg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fr)
                    )
                }
                Text(
                    "Gửi",
                    color = pal.highlight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            sendReply(ctx, d.n.actions[replyFor], replyText)
                            replyText = ""
                            replyFor = -1
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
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

fun describe(a: BtnAction?): String {
    if (a == null) return "Không"
    return when (a.type) {
        "settings" -> "Cài đặt"
        "pgup" -> "Cuộn lên 1 trang"
        "pgdn" -> "Cuộn xuống 1 trang"
        "page" -> "Trang: " + a.label
        "search" -> "Tìm kiếm"
        "checkall" -> "Mở tất cả thông báo"
        "app" -> "App: " + a.label
        "shortcut" -> "Shortcut: " + a.label
        else -> "Không"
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
            PickItem("Mở tất cả thông báo (nhãn vẫn là MENU)") { onPick(BtnAction("checkall", "", "MENU")) },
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
