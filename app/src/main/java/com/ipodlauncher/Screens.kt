package com.ipodlauncher

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

val LocalLauncher = staticCompositionLocalOf<(AppInfo, Rect) -> Unit> { { _, _ -> } }

class LaunchAnim(val app: AppInfo, val rect: Rect, val launched: Boolean)

/** Trạng thái con trỏ + cuộn của từng trang (Apps / All Apps) để quay lại đúng chỗ cũ. */
class ModeSnap(val anchor: String?, val sel: Int, val index: Int, val offset: Int)

/** Lỗ camera ở mép trên (toạ độ cửa sổ, px). */
class Hole(val top: Float, val bottom: Float, val cx: Float, val w: Float)

/** Đọc đúng hình dạng lỗ camera (API 31+); null nếu máy không có / không đọc được. */
fun cutoutTopHole(view: android.view.View): Hole? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return null
    return try {
        val cut = view.rootWindowInsets?.displayCutout ?: return null
        val path = cut.cutoutPath ?: return null
        val rf = android.graphics.RectF()
        path.computeBounds(rf, true)
        if (rf.width() <= 0f || rf.height() <= 0f) return null
        if (cut.safeInsetTop <= 0 || rf.bottom > cut.safeInsetTop + 2f) return null
        Hole(rf.top, rf.bottom, rf.centerX(), rf.width())
    } catch (_: Throwable) {
        null
    }
}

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
    var longBtns by remember { mutableStateOf(List(4) { prefs.longButton(it) }) }
    var popupBtns by remember { mutableStateOf(List(4) { prefs.popupButton(it) }) }
    var histDays by remember { mutableIntStateOf(prefs.historyDays()) }
    val pal = remember(baseInt, dark) { makePalette(Color(baseInt), dark) }
    var mode by remember { mutableIntStateOf(0) } // 0 = Apps, 1 = All Apps (trượt ngang trên thanh tiêu đề)
    val wctl = remember { WidgetCtl(env, prefs) }
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var wstyle by remember { mutableStateOf(prefs.widgetStyle()) }
    var homeLayout by remember { mutableStateOf(prefs.layout("home")) }
    var allLayout by remember { mutableStateOf(prefs.layout("all")) }
    var fullscreen by remember { mutableStateOf(prefs.fullscreen()) }
    var sysAnim by remember { mutableStateOf(prefs.sysAnim()) }
    var hidden by remember { mutableStateOf(prefs.hidden()) }
    var pinnedApps by remember { mutableStateOf(prefs.pinnedApps()) }
    var popupMode by remember { mutableStateOf(prefs.popupMode()) }
    var panelRect by remember { mutableStateOf(Rect.Zero) }
    var anim by remember { mutableStateOf<LaunchAnim?>(null) }
    val progress = remember { Animatable(0f) }
    val visibleApps = remember(apps, hidden) { apps.filter { !hidden.contains(it.key) } }

    // Shortcut mới ghim (Chrome, Thư mục bảo mật...) tự được thêm vào danh sách Apps
    LaunchedEffect(apps) {
        val pend = ShortcutStore.pendingHome(ctx)
        if (pend.isNotEmpty() && apps.isNotEmpty()) {
            val have = apps.map { it.key }.toSet()
            val ready = pend.filter { have.contains(it) }
            if (ready.isNotEmpty()) {
                val base = homeLayout
                if (base != null) {
                    var l: Layout = base
                    for (k in ready) if (!l.homeKeys().contains(k)) l = l.addApp(k)
                    homeLayout = l
                    prefs.saveLayout("home", l)
                }
                ShortcutStore.clearPending(ctx, ready)
            }
        }
    }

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
            mode = 0
        }
    }

    DisposableEffect(wctl) {
        env.onWidgetReady = { id -> wctl.onReady(id) }
        onDispose { env.onWidgetReady = null }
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

    // Ở màn hình chính, back / vuốt back không làm gì (trước đây activity bị đóng rồi tạo lại nên icon biến mất)
    BackHandler(enabled = true) { }
    BackHandler(enabled = mode != 0 && !searching) { mode = 0 }
    BackHandler(enabled = searching) { searching = false }
    BackHandler(enabled = showSettings) { showSettings = false }

    fun runAction(a: BtnAction) {
        when (a.type) {
            "settings" -> showSettings = true
            "search" -> {
                searching = true
            }
            "page" -> mode = if ((a.arg.toIntOrNull() ?: 1) == 2) 1 else 0
            // Apps <-> All Apps; đang ở Notification history thì về All Apps
            "swap" -> mode = if (mode == 0) 1 else if (mode == 1) 0 else 1
            // mở Notification history; đang ở đó thì quay về Apps
            "history" -> mode = if (mode == 2) 0 else 2
            // thứ tự tab: Notifications - Apps - All Apps; ở đầu / cuối thì không đi tiếp
            "tabprev" -> {
                val order = intArrayOf(2, 0, 1)
                val i = order.indexOf(mode)
                if (i > 0) mode = order[i - 1]
            }
            "tabnext" -> {
                val order = intArrayOf(2, 0, 1)
                val i = order.indexOf(mode)
                if (i in 0..1) mode = order[i + 1]
            }
            "popupmode" -> {
                popupMode = !popupMode
                prefs.savePopupMode(popupMode)
            }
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

    // Toàn màn hình + lỗ camera: khoảng từ mép trên tới lỗ camera = khoảng từ lỗ camera tới bảng Apps
    val dens = LocalDensity.current
    val cutTopPx = WindowInsets.displayCutout.getTop(dens)
    val hole: Hole? = remember(fullscreen, cutTopPx) {
        if (fullscreen && cutTopPx > 0) cutoutTopHole(view) else null
    }
    val holeTopPad = hole?.let {
        with(dens) { (it.bottom + it.top - 16.dp.toPx()).coerceAtLeast(0f).toDp() }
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
        CompositionLocalProvider(
            LocalLauncher provides { a, r -> startLaunch(a, r) },
            LocalWidgetCtl provides wctl,
            LocalWidgetStyle provides wstyle,
            LocalPalette provides pal
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (hole != null && holeTopPad != null) {
                            Modifier
                                .windowInsetsPadding(
                                    WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                                )
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                                )
                                .padding(top = holeTopPad)
                        } else {
                            Modifier
                                .systemBarsPadding()
                                .displayCutoutPadding()
                        }
                    )
            ) {
                HomePage(
                    apps = apps,
                    searchApps = visibleApps,
                    layout = homeLayout,
                    onLayout = { n ->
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
                    mode = mode,
                    onMode = { mode = it },
                    popupMode = popupMode,
                    onTogglePopup = {
                        popupMode = !popupMode
                        prefs.savePopupMode(popupMode)
                    },
                    pinned = pinnedApps,
                    onTogglePin = { app ->
                        pinnedApps = if (pinnedApps.contains(app.key)) pinnedApps - app.key else listOf(app.key) + pinnedApps
                        prefs.savePinnedApps(pinnedApps)
                    },
                    pal = pal,
                    buttons = buttons,
                    longButtons = longBtns,
                    popupButtons = popupBtns,
                    fullscreen = fullscreen,
                    searching = searching,
                    onSearching = { searching = it },
                    onAction = { runAction(it) },
                    onSettings = { showSettings = true },
                    onPanelRect = { panelRect = it },
                    hole = hole
                )
            }
            wctl.pickerFor?.let { pa ->
                WidgetPicker(
                    providers = wctl.providersFor(pa),
                    onPick = { wctl.start(pa, it) },
                    onDismiss = { wctl.pickerFor = null }
                )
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
                        // nhấn giữ chưa cài riêng thì mặc định phụ thuộc chức năng nhấn thường
                        longBtns = List(4) { prefs.longButton(it) }
                        popupBtns = List(4) { prefs.popupButton(it) }
                    },
                    longButtons = longBtns,
                    popupButtons = popupBtns,
                    onSetLong = { i, a ->
                        prefs.setLongButton(i, a)
                        longBtns = List(4) { prefs.longButton(it) }
                    },
                    onSetPopup = { i, a ->
                        prefs.setPopupButton(i, a)
                        popupBtns = List(4) { prefs.popupButton(it) }
                    },
                    histDays = histDays,
                    onHistDays = { d ->
                        histDays = d
                        prefs.saveHistoryDays(d)
                        HistoryStore.purge(ctx)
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
    allLayout: Layout?,
    onAllLayout: (Layout?) -> Unit,
    onHide: (AppInfo) -> Unit,
    mode: Int,
    onMode: (Int) -> Unit,
    popupMode: Boolean,
    onTogglePopup: () -> Unit,
    pinned: List<String>,
    onTogglePin: (AppInfo) -> Unit,
    pal: Palette,
    buttons: List<BtnAction>,
    longButtons: List<BtnAction>,
    popupButtons: List<BtnAction>,
    fullscreen: Boolean,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    onAction: (BtnAction) -> Unit,
    onSettings: () -> Unit,
    onPanelRect: (Rect) -> Unit,
    hole: Hole? = null
) {
    val ctx = LocalContext.current
    val launcher = LocalLauncher.current
    val focusManager = LocalFocusManager.current
    val haptics = remember { Haptics(ctx) }
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val drag = remember { DragCtl() }
    val hl = remember { HlCtl() }
    val reply = remember { ReplyCtl() }
    var selState by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableStateOf<String?>(null) } // khoá của điểm dừng con trỏ (bền khi danh sách đổi)
    var query by remember { mutableStateOf("") }
    // Mỗi trang nhớ riêng con trỏ + vị trí cuộn: đổi qua lại không nhảy lên đầu
    val modeStore = remember { HashMap<Int, ModeSnap>() }
    val modeTrack = remember { intArrayOf(mode, if (searching) 1 else 0, 0) } // [mode trước, đang tìm, vừa đổi trang]
    val restoreSnap = remember { arrayOfNulls<ModeSnap>(1) }
    if (modeTrack[0] != mode) {
        if (modeTrack[1] == 0) {
            Snapshot.withoutReadObservation {
                modeStore[modeTrack[0]] = ModeSnap(anchor, selState, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
        restoreSnap[0] = modeStore[mode]
        modeTrack[0] = mode
        modeTrack[2] = 1
    }
    modeTrack[1] = if (searching) 1 else 0
    // mỗi trang (Apps / All Apps) giữ riêng danh sách dòng đang mở: lướt qua lại không làm đóng thông báo / widget
    var expandedHome by remember { mutableStateOf(emptySet<String>()) }
    var expandedAll by remember { mutableStateOf(emptySet<String>()) }
    val expanded: Set<String> = if (mode == 1) expandedAll else expandedHome
    fun setExpanded(n: Set<String>) {
        if (mode == 1) expandedAll = n else expandedHome = n
    }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var menuTarget by remember { mutableStateOf<DItem?>(null) }
    var frameRect by remember { mutableStateOf(Rect.Zero) } // toàn khung Apps (cả thanh tiêu đề)
    var selectMode by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(emptySet<String>()) }
    var naming by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    val notifs = NotifStore.sorted()
    val wctl = LocalWidgetCtl.current
    val widgetMap: Map<String, List<WidgetItem>> = wctl?.byApp ?: emptyMap()

    // Notification history (trang bên trái Apps)
    var histLimit by remember { mutableIntStateOf(300) }
    var histEntries by remember { mutableStateOf(emptyList<HistEntry>()) }
    var histTotal by remember { mutableIntStateOf(0) }
    var delTarget by remember { mutableStateOf<DHist?>(null) }
    val histVer = HistoryStore.version
    LaunchedEffect(mode, histVer, histLimit) {
        if (mode == 2) {
            val r = withContext(Dispatchers.IO) {
                Pair(HistoryStore.query(ctx, histLimit), HistoryStore.count(ctx))
            }
            histEntries = r.first
            histTotal = r.second
        }
    }
    val appByNkey = remember(apps) { apps.associateBy { it.nkey } }

    // ----- Chuyển tab (Notifications - Apps - All Apps): hiệu ứng lướt trang như màn hình iPhone + vuốt ngón tay -----
    val tabOrder = intArrayOf(2, 0, 1)
    val ss = remember { SlideCtl(mode) }
    val lastPage = remember { arrayOfNulls<PageSnap>(1) } // trang đang hiển thị ở lần dựng trước = "trang cũ" khi đổi tab
    val slideEndTick = remember { mutableIntStateOf(0) }
    fun titleOf(m: Int): String =
        if (m == 1) "All Apps" else if (m == 2) "Notifications" else if (popupMode) "iPod" else "Apps"
    if (ss.lastMode != mode) {
        if (ss.suppress) {
            // huỷ kéo: quay về trang cũ, không hiệu ứng
            ss.suppress = false
            ss.manual = false
            ss.dir = 0
            ss.prevTitle = ""
            ss.parity = 1 - ss.parity
            ss.lastMode = mode
            ss.active = false
        } else {
            val dd = tabOrder.indexOf(mode) - tabOrder.indexOf(ss.lastMode)
            ss.dir = if (dd > 0) 1 else -1
            ss.prevTitle = titleOf(ss.lastMode)
            ss.parity = 1 - ss.parity // lớp ghi hình trang cũ bị đóng băng, trang mới ghi vào lớp kia
            ss.lastMode = mode
            ss.start = System.nanoTime()
            // chụp lại trang cũ (dữ liệu + vị trí cuộn) để dựng nó thật trượt đi, trang mới trượt vào
            ss.oldPage = lastPage[0]
            Snapshot.withoutReadObservation {
                ss.oldIndex = state.firstVisibleItemIndex
                ss.oldOffset = state.firstVisibleItemScrollOffset
            }
            ss.seq++
            ss.active = ss.oldPage != null
        }
    }
    val slideManual = remember { mutableFloatStateOf(0f) } // tiến độ khi kéo bằng ngón tay (0..1)
    val edgePx = remember { mutableFloatStateOf(0f) }       // kéo căng khi đã ở tab đầu / cuối
    val slideFrame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(mode) {
        val st = ss.start
        if (ss.dir != 0 && st > 0L) {
            while (true) {
                val t = withFrameNanos { it }
                slideFrame.longValue = t
                if (t - st >= SLIDE_NS) break
            }
        }
        if (!ss.manual && ss.active) {
            ss.active = false
            slideEndTick.intValue++
        }
    }
    val slideP: () -> Float = {
        if (ss.manual) {
            slideManual.floatValue
        } else {
            val x = ((slideFrame.longValue - ss.start).toFloat() / SLIDE_NS.toFloat()).coerceIn(0f, 1f)
            1f - (1f - x) * (1f - x) * (1f - x)
        }
    }
    val modeNow by rememberUpdatedState(mode)
    // Chấm xanh: thông báo đến sau lần cuối rời bảng Notifications
    val seenPrev = remember { intArrayOf(-1) }
    LaunchedEffect(mode) {
        HistSeen.init(ctx)
        if (seenPrev[0] == 2 && mode != 2) HistSeen.leave(ctx)
        if (mode == 2) HistSeen.enter()
        seenPrev[0] = mode
    }
    DisposableEffect(ctx) {
        val lc = (ctx as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && modeNow == 2) HistSeen.leave(ctx)
        }
        lc?.addObserver(obs)
        onDispose { lc?.removeObserver(obs) }
    }
    val onModeNow by rememberUpdatedState(onMode)
    val tabSwitch by rememberUpdatedState<(Int) -> Unit> { d ->
        val cur = tabOrder.indexOf(mode).coerceAtLeast(0)
        val nx = (cur + d).coerceIn(0, 2)
        if (nx != cur) onMode(tabOrder[nx])
    }

    val searchEntries: List<ListEntry> = remember(searchApps, query, searching) {
        if (!searching) emptyList()
        else if (query.isBlank()) searchApps.sortedByDescending { Stats.count(it.key) }.take(10).map { AppEntry(it) }
        else searchApps.filter { it.label.contains(query, ignoreCase = true) }.map { AppEntry(it) }
    }
    val baseEntries = remember(apps, searchApps, layout) {
        entriesHome(if (layout == null) searchApps else apps, layout)
    }
    val allEntries = remember(searchApps, allLayout) { entriesAll(searchApps, allLayout) }
    val entries: List<ListEntry> =
        if (searching) searchEntries
        else if (mode == 1) allEntries
        else if (mode == 2) emptyList()
        else floatPinned(floatNotified(baseEntries, notifs), pinned)
    // ----- Tóm tắt thông báo (Gemini) -----
    val sumApps = remember { SummaryBox() }
    val sumNoti = remember { SummaryBox() }
    val appByPkg = remember(apps) { apps.groupBy { it.component.packageName }.mapValues { it.value.first().label } }
    fun labelOfPkg(pkg: String): String = appByPkg[pkg] ?: PkgIcons.get(ctx, pkg).first ?: pkg
    val sumAppsOn = Summarizer.appsOn(ctx) && mode == 0 && !searching
    val sumNotiOn = Summarizer.notiOn(ctx) && mode == 2 && !searching
    val appsLines: List<String> =
        if (!sumAppsOn) emptyList()
        else notifs.values.flatten()
            .filter { !it.isMedia && !NotifStore.isPinned(it.key) }
            .sortedBy { it.time }
            .mapNotNull { Summarizer.lineOf(labelOfPkg(it.pkg), it.title, it.text, it.lines) }
    val notiLines: List<String> =
        if (!sumNotiOn) emptyList()
        else histEntries
            .filter { it.time > HistSeen.ts }
            .sortedBy { it.time }
            .mapNotNull { e ->
                Summarizer.lineOf(appByNkey[e.nkey]?.label ?: labelOfPkg(e.pkg), e.title, e.text)
            }
    val appsSig = appsLines.joinToString("\n")
    val notiSig = notiLines.joinToString("\n")
    LaunchedEffect(appsSig, sumApps.tick, sumAppsOn) {
        if (!sumAppsOn) return@LaunchedEffect
        if (appsLines.isNotEmpty()) delay(1200)
        Summarizer.run(ctx, sumApps, appsLines, "đang hiện trên điện thoại (chưa đọc)")
    }
    LaunchedEffect(notiSig, sumNoti.tick, sumNotiOn) {
        if (!sumNotiOn) return@LaunchedEffect
        if (notiLines.isNotEmpty()) delay(1200)
        Summarizer.run(ctx, sumNoti, notiLines, "mới đến (chưa xem)")
    }
    fun summaryRow(id: String, box: SummaryBox, lines: List<String>): List<DItem> =
        if (lines.isEmpty()) emptyList()
        else listOf(DSummary(id, box.text, box.loading, box.error) { box.tick++ })

    val display: List<DItem> =
        if (mode == 2 && !searching) {
            val live = HashMap<String, NotifItem>()
            for (l in notifs.values) for (n in l) live[n.key] = n
            summaryRow("noti", sumNoti, notiLines) + buildHistDisplay(histEntries, appByNkey, live)
        } else if (mode == 0 && !searching) {
            summaryRow("apps", sumApps, appsLines) + buildDisplay(entries, expanded, notifs, widgetMap)
        } else {
            buildDisplay(entries, expanded, notifs, widgetMap)
        }
    val selectable = display.filter { it is DApp || it is DFolder || it is DNotif || it is DHist }

    // Các điểm dừng của con trỏ: mỗi dòng 1 điểm; thông báo có nút chức năng thì thêm 1 điểm cho mỗi nút (trái -> phải)
    val stops = ArrayList<Stop>()
    val firstStop = ArrayList<Int>()
    for (s in selectable) {
        firstStop.add(stops.size)
        stops.add(Stop(s, -1))
        if (s is DNotif) {
            for (i in s.n.actions.indices) stops.add(Stop(s, i))
        }
        if (s is DHist) {
            for (i in s.actions.indices) stops.add(Stop(s, i))
        }
    }
    val footer: String? =
        if (searching && query.isNotBlank()) "Tìm \"" + query + "\" trên Google"
        else if (mode == 2 && !searching && histTotal > histEntries.size) "Xem thêm lịch sử…"
        else null
    val maxIndex = stops.size - 1 + (if (footer != null) 1 else 0)

    // Con trỏ bám theo dòng (không theo số thứ tự): thêm / bớt dòng phía trên, kéo thả, thông báo mới... không làm nó nhảy
    fun anchorAt(i: Int): String? =
        if (footer != null && i == stops.size) "footer"
        else stops.getOrNull(i)?.let { it.item.key + "#" + it.sub }
    val remapped: Int = anchor?.let { a ->
        if (a == "footer") (if (footer != null) stops.size else -1)
        else stops.indexOfFirst { it.item.key + "#" + it.sub == a }
    } ?: -1
    val selected: Int = if (remapped >= 0) remapped else selState
    SideEffect {
        if (remapped >= 0) {
            if (remapped != selState) selState = remapped
        } else {
            val a = anchorAt(selState)
            if (a != anchor) anchor = a
        }
    }
    fun setSel(i: Int) {
        selState = i
        anchor = anchorAt(i)
    }
    val curStop: Stop? = stops.getOrNull(selected)
    val selectedKey: String? = curStop?.item?.key
    val selectedSub: Int = curStop?.sub ?: -1
    val footerSelected = footer != null && selected == stops.size

    fun toggle(k: String) {
        setExpanded(if (expanded.contains(k)) expanded - k else expanded + k)
    }

    fun lazyIndexOfSelected(): Int =
        if (selectedKey == null) (if (footerSelected) display.size else -1)
        else display.indexOfFirst { it.key == selectedKey }

    val selLazyIdx = lazyIndexOfSelected()
    SideEffect {
        hl.selKey = if (footerSelected) "footer" else selectedKey
        hl.selIdx = selLazyIdx
        hl.sub = selectedSub
    }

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
        setSel(0)
        state.scrollToItem(0)
    }
    LaunchedEffect(mode) {
        selectMode = false
        checked = emptySet()
        if (modeTrack[2] == 1) {
            modeTrack[2] = 0
            val snap = restoreSnap[0]
            restoreSnap[0] = null
            if (!searching) {
                if (snap != null) {
                    selState = snap.sel
                    anchor = snap.anchor
                    state.scrollToItem(snap.index.coerceIn(0, (display.size - 1).coerceAtLeast(0)), snap.offset)
                } else {
                    setSel(0)
                    state.scrollToItem(0)
                }
            }
        }
    }
    LaunchedEffect(maxIndex) {
        if (maxIndex >= 0 && selected > maxIndex) setSel(maxIndex)
    }
    // Vạch xanh đứng yên ở mép trên / mép dưới khi danh sách phải trôi sang trang;
    // chỉ chữ + icon trôi qua vạch (vạch là vị trí, không dính vào dòng).
    LaunchedEffect(selected, display.size) {
        if (drag.item != null) return@LaunchedEffect // đang kéo thả: danh sách tự cuộn theo ngón tay
        val li = lazyIndexOfSelected()
        if (li < 0) return@LaunchedEffect
        val myId = ++hl.runId
        hl.selKey = if (footerSelected) "footer" else selectedKey
        hl.selIdx = li
        hl.sub = selectedSub
        try {
            var guard = 0
            while (guard++ < 4) {
                val info = state.layoutInfo
                val vis = info.visibleItemsInfo
                if (vis.isEmpty()) break
                val vs = info.viewportStartOffset.toFloat()
                val ve = info.viewportEndOffset.toFloat()
                val item = vis.firstOrNull { it.index == li }
                if (item != null) {
                    val r = hl.currentRect(state) ?: break
                    val delta = when {
                        r.bottom > ve -> r.bottom - ve
                        r.top < vs -> r.top - vs
                        else -> 0f
                    }
                    if (delta == 0f) break
                    // vạch đứng yên ở vị trí cuối cùng (sát đáy / sát đỉnh), chỉ chữ + icon trôi
                    hl.fixedTop = r.top - delta
                    hl.fixedH = r.bottom - r.top
                    hl.fixed = true
                    val before = state.firstVisibleItemScrollOffset + state.firstVisibleItemIndex * 100000
                    state.animateScrollBy(delta)
                    val after = state.firstVisibleItemScrollOffset + state.firstVisibleItemIndex * 100000
                    if (before == after) break // đã chạm đầu / cuối danh sách
                } else {
                    // dòng đang ngoài màn hình: ước lượng quãng cần trôi, vạch vẫn đứng yên ở mép
                    val avg = vis.map { it.size }.average().toFloat().coerceAtLeast(1f)
                    val down = li > vis.last().index
                    val delta = if (down) {
                        val l = vis.last()
                        l.offset + l.size + (li - l.index) * avg - ve
                    } else {
                        val f = vis.first()
                        f.offset - (f.index - li) * avg - vs
                    }
                    hl.fixedH = avg
                    hl.fixedTop = if (down) ve - avg else vs
                    hl.fixed = true
                    state.animateScrollBy(delta)
                }
            }
        } finally {
            if (hl.runId == myId) hl.fixed = false
        }
    }

    fun move(delta: Int) {
        if (PopupCtl.active) {
            // đang có cửa sổ nổi: vành tròn cuộn nội dung của nó
            PopupCtl.scroll(delta, ctx.resources.displayMetrics.density)
            return
        }
        if (maxIndex < 0) return
        setSel((selected + delta).coerceIn(0, maxIndex))
    }

    // Nút ◀◀ / ▶▶: nhảy 7 dòng (không tính các nút chức năng của thông báo)
    fun movePage(dir: Int) {
        if (maxIndex < 0) return
        val footerExtra = if (footer != null) 1 else 0
        val cur = if (curStop != null) selectable.indexOf(curStop.item) else selectable.size
        val t = (cur + dir * 7).coerceIn(0, selectable.size - 1 + footerExtra)
        setSel(if (t >= selectable.size) stops.size else firstStop[t])
    }

    fun scrollTop() {
        setSel(0)
        scope.launch { state.animateScrollToItem(0) }
    }

    // Chạm trực tiếp vào bảng: con trỏ vành tròn chuyển theo dòng vừa chạm
    fun selectKeyStop(key: String) {
        val i = stops.indexOfFirst { it.item.key == key && it.sub == -1 }
        if (i >= 0) setSel(i)
    }

    fun selectNotifStop(nk: String) {
        val i = stops.indexOfFirst { (it.item as? DNotif)?.n?.key == nk && it.sub == -1 }
        if (i >= 0) setSel(i)
    }

    // Sau khi cuộn bằng tay: nếu dòng đang trỏ đã trôi ra ngoài màn hình thì kéo con trỏ vào trong màn hình
    fun snapSelectionToViewport() {
        if (hl.fixed || stops.isEmpty() || drag.item != null) return
        val info = state.layoutInfo
        val vis = info.visibleItemsInfo
        if (vis.isEmpty()) return
        val vs = info.viewportStartOffset
        val ve = info.viewportEndOffset
        val curLi = lazyIndexOfSelected()
        val cur = vis.firstOrNull { it.index == curLi }
        if (cur != null && cur.offset >= vs && cur.offset + cur.size <= ve) return
        val fully = vis.filter {
            val d = display.getOrNull(it.index)
            it.offset >= vs && it.offset + it.size <= ve && (d is DApp || d is DFolder || d is DNotif || d is DHist)
        }
        val above = if (cur != null) cur.offset < vs else curLi < vis.first().index
        val pick = (if (above) fully.firstOrNull() else fully.lastOrNull()) ?: return
        selectKeyStop(display[pick.index].key)
    }
    val snapNow by rememberUpdatedState<() -> Unit> { snapSelectionToViewport() }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) snapNow()
        }
    }

    fun doGoogle() {
        if (query.isNotBlank()) {
            webSearch(ctx, query)
            onSearching(false)
        }
    }

    fun launchShown(app: AppInfo, r: Rect) {
        // chế độ iPod: app mở từ bảng Apps thành cửa sổ nổi vừa khung; All Apps vẫn toàn màn hình
        if (popupMode && mode != 1) launchAppWindowed(ctx, app, frameRect) else launcher(app, r)
        if (searching) onSearching(false)
    }

    fun selectedRect(): Rect {
        val li = lazyIndexOfSelected()
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { x -> x.index == li }
            ?: return Rect.Zero
        val top = listBounds.top + info.offset
        return Rect(listBounds.left, top, listBounds.right, top + info.size)
    }

    fun openNotif(n: NotifItem, app: AppInfo? = null) {
        if (popupMode && mode != 1) {
            // chế độ iPod: thông báo cũng mở thành cửa sổ nổi
            val a = app ?: (display.firstOrNull { it is DNotif && it.n.key == n.key } as? DNotif)?.app
            openNotifWindowed(ctx, n, a, frameRect)
        } else {
            openNotifItem(ctx, n)
        }
        if (searching) onSearching(false)
    }

    fun runHistAction(item: DHist, sub: Int) {
        val a = item.actions.getOrNull(sub) ?: return
        if (a.remote != null) reply.toggle(item.key, sub) else sendPending(ctx, a.pi)
    }

    fun openHist(item: DHist) {
        openNotif(item.asNotif(), item.app)
    }

    fun runNotifAction(item: DNotif, sub: Int) {
        val a = item.n.actions.getOrNull(sub) ?: return
        if (a.remote != null) reply.toggle(item.key, sub) else sendPending(ctx, a.pi)
    }

    fun footerAction() {
        if (mode == 2 && !searching) histLimit += 300 else doGoogle()
    }

    // Nhấn 1 lần nút giữa: app / thư mục => mở / đóng thông báo + widget (app không có cả hai => mở app);
    // thông báo => mở thông báo; đang ở nút chức năng của thông báo => bấm nút đó.
    fun centerTap() {
        val st = stops.getOrNull(selected)
        if (st == null) {
            if (footer != null) footerAction()
            return
        }
        when (val item = st.item) {
            is DFolder -> toggle(item.expandKey)
            is DApp -> {
                val l = notifs[item.app.nkey]
                val hasW = !widgetMap[item.app.nkey].isNullOrEmpty()
                if (!l.isNullOrEmpty() || hasW) toggle(item.expandKey) else launchShown(item.app, selectedRect())
            }
            is DNotif -> if (st.sub >= 0) runNotifAction(item, st.sub) else openNotif(item.n, item.app)
            is DHist -> if (st.sub >= 0) runHistAction(item, st.sub) else openHist(item)
            is DWidget -> {}
            is DSummary -> {}
        }
    }

    // Nhấn giữ nút giữa: app => vào app; thông báo (hoặc nút của nó) => ghim / bỏ ghim.
    fun centerLong() {
        val st = stops.getOrNull(selected)
        if (st == null) {
            if (footer != null) footerAction()
            return
        }
        when (val item = st.item) {
            is DApp -> launchShown(item.app, selectedRect())
            is DNotif -> NotifStore.togglePin(item.n.key)
            is DFolder -> {}
            is DHist -> {}
            is DWidget -> {}
            is DSummary -> {}
        }
    }

    // Enter khi đang tìm: mở dòng đang chọn (mặc định là kết quả đầu tiên); chỉ khi không có kết quả mới tìm Google
    fun submitSearch() {
        if (query.isBlank()) return
        val st = stops.getOrNull(selected)
        val item = st?.item
        if (item is DApp) launchShown(item.app, selectedRect())
        else if (st == null) doGoogle()
        else centerTap()
    }

    // Menu "check it all": mở / đóng mọi dòng có badge thông báo. Khi mở thì tự lên đầu để xem luôn.
    fun checkAll() {
        if (mode == 2) return // lịch sử: không có mục để mở rộng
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
        if (expanded.containsAll(keys)) {
            setExpanded(expanded - keys)
        } else {
            setExpanded(expanded + keys)
            scrollTop()
        }
    }

    // Tắt thông báo đang trỏ (như bấm ✕); không có hiệu lực với thông báo đã ghim
    fun dismissCurrent() {
        if (mode == 2 && !searching) {
            // lịch sử: xoá thông báo đang trỏ sau khi xác nhận
            val h = curStop?.item as? DHist ?: return
            delTarget = h
            return
        }
        val item = curStop?.item as? DNotif ?: return
        NotifStore.dismiss(item.n)
    }

    // Tắt toàn bộ thông báo (trừ thông báo đã ghim)
    fun dismissEverything() {
        if (mode == 2 && !searching) return // bảng lịch sử: vô hiệu hoá hoàn toàn "tắt tất cả"
        NotifStore.dismissAll()
        scrollTop()
    }

    // Chạy 1 chức năng gán cho nút (dùng chung cho nhấn / nhấn giữ / nhấn giữ khi có popup)
    fun execAction(a: BtnAction) {
        when (a.type) {
            "pgup" -> movePage(-1)
            "pgdn" -> movePage(1)
            "checkall" -> checkAll()
            "dismiss1" -> dismissCurrent()
            "dismissall" -> dismissEverything()
            "scrolltop" -> scrollTop()
            "popupclose" -> if (PopupCtl.hasPopup) PopupCtl.close()
            "popupfull" -> if (PopupCtl.hasPopup) PopupCtl.fullscreen(ctx)
            "popuptop" -> if (PopupCtl.active) PopupCtl.scrollToTop()
            "none", "inherit" -> {}
            else -> onAction(a)
        }
    }

    fun handleButton(i: Int) {
        val a = buttons.getOrNull(i) ?: return
        execAction(a)
    }

    // Nhấn giữ: chức năng "nhấn giữ khi có popup" nếu đang có cửa sổ popup (và đã cài), không thì "nhấn giữ" thường.
    // Không có chức năng nhấn giữ thì trả false để nút chạy như nhấn thường.
    fun handleButtonLong(i: Int): Boolean {
        val normal = longButtons.getOrNull(i) ?: return false
        val pop = popupButtons.getOrNull(i)
        val a = if (PopupCtl.hasPopup && pop != null && pop.type != "inherit") pop else normal
        if (a.type == "none" || a.type == "inherit") return false
        execAction(a)
        return true
    }

    fun onDropItem(dragged: DItem, hoverKey: String?) {
        if (dragged !is DApp || hoverKey == null) return
        val h = display.firstOrNull { it.key == hoverKey } ?: return
        val all = mode == 1
        val lay = (if (all) allLayout else layout) ?: defaultLayout(searchApps)
        val save: (Layout?) -> Unit = if (all) onAllLayout else onLayout
        when (h) {
            is DApp -> save(lay.mergeIntoFolder(h.app.key, dragged.app.key, "Thư mục"))
            is DFolder -> save(lay.addToFolder(h.id, dragged.app.key))
            else -> {}
        }
    }

    // Theo dõi cửa sổ nổi (chỉ chạy khi đang có)
    LaunchedEffect(PopupCtl.pkg) {
        while (PopupCtl.pkg != null) {
            PopupCtl.poll()
            delay(800)
        }
    }

    // Kéo thả: các dòng khác nhường chỗ (đổi thứ tự trực tiếp), rê vào giữa dòng ~0,35s thì gộp thư mục,
    // kéo sát mép trên / dưới thì danh sách tự cuộn.
    val dens = LocalDensity.current
    val displayNow by rememberUpdatedState(display)
    val layoutNow by rememberUpdatedState(layout)
    val onLayoutNow by rememberUpdatedState(onLayout)
    val searchAppsNow by rememberUpdatedState(searchApps)
    LaunchedEffect(drag.item) {
        val di = drag.item as? DApp ?: return@LaunchedEffect
        var candKey: String? = null
        var since = 0L
        while (true) {
            delay(16)
            val p = drag.pos
            val lb = listBounds
            if (lb.height <= 0f) continue
            val edge = 64f * dens.density
            val maxStep = 12f * dens.density
            val dyTop = lb.top + edge - p.y
            val dyBot = p.y - (lb.bottom - edge)
            val step = when {
                dyTop > 0f -> -maxStep * (dyTop / edge).coerceIn(0f, 1f)
                dyBot > 0f -> maxStep * (dyBot / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) state.scrollBy(step)
            val ly = p.y - lb.top
            val under = state.layoutInfo.visibleItemsInfo.firstOrNull { ly >= it.offset && ly < it.offset + it.size }
            val t = under?.let { displayNow.getOrNull(it.index) }
            var cand: String? = null
            if (under != null && t != null && t.key != di.key && (t is DApp || t is DFolder)) {
                val rel = (ly - under.offset) / under.size.toFloat()
                val canReorder = modeNow == 0 && di.folderId == null && t.depth == 0
                if (!canReorder) {
                    cand = t.key
                } else {
                    val selfIdx = displayNow.indexOfFirst { it.key == di.key }
                    val above = under.index < selfIdx
                    // phía xa của dòng đích (so với app đang kéo) = đổi chỗ; phía gần = chờ để gộp thư mục
                    val reorderZone = if (above) rel < 0.5f else rel > 0.5f
                    if (reorderZone) {
                        val lay = layoutNow ?: defaultLayout(searchAppsNow)
                        val tok = if (t is DApp) "a:" + t.app.key else "f:" + (t as DFolder).id
                        val nl = lay.moveTo("a:" + di.app.key, tok, !above)
                        if (nl != lay) onLayoutNow(nl)
                    } else {
                        cand = t.key
                    }
                }
            }
            val now = System.nanoTime() / 1_000_000L
            if (cand != candKey) {
                candKey = cand
                since = now
                if (drag.hover != null) drag.hover = null
            } else if (cand != null && now - since >= 350L && drag.hover != cand) {
                drag.hover = cand
            }
        }
    }

    val statusLead: @Composable () -> Unit = {
        Box(
            Modifier
                .clickable { openClock(ctx) }
                .padding(vertical = 9.dp)
        ) { StatusTime(pal.screenFg) }
    }
    val statusTrail: @Composable () -> Unit = {
        Box(
            Modifier
                .clickable { openSystemSettings(ctx) }
                .padding(vertical = 9.dp, horizontal = 2.dp)
        ) { StatusIcons(pal.screenFg) }
    }

    val cancelSelect: @Composable () -> Unit = {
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
    val createFolderBtn: @Composable () -> Unit = {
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
    }
    val allTrail: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (fullscreen) statusTrail()
            Text(
                "+",
                color = pal.screenFg,
                fontSize = 24.sp,
                modifier = Modifier
                    .clickable { selectMode = true }
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }
    }
    val hdrLeading: (@Composable () -> Unit)? =
        if (mode == 1 && selectMode) cancelSelect else if (fullscreen) statusLead else null
    val hdrTrailing: (@Composable () -> Unit)? =
        if (mode == 1) (if (selectMode) createFolderBtn else allTrail) else if (fullscreen) statusTrail else null

    var boxTop by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { boxTop = it.positionInWindow().y }) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val endTick = slideEndTick.intValue // đọc để dựng lại khi hiệu ứng kết thúc
        val sliding = ss.active && ss.dir != 0 && endTick >= 0
        lastPage[0] = PageSnap(display, selectedKey, footerSelected, expanded, footer, selectMode && mode == 1, checked)
        ScreenFrame(
            pal = pal,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { frameRect = it.boundsInWindow() }
                .pointerInput(searching, selectMode) {
                    // Vuốt ngang để đổi tab: trang bên cạnh hiện ra ngay và đi theo ngón tay như màn hình iPhone
                    if (!searching && !selectMode) {
                        var tot = 0f
                        var dragging = false
                        var edge = false
                        var dirD = 0
                        var oldMode = 0
                        var vel = 0f
                        var lastT = 0L
                        detectHorizontalDragGestures(
                            onDragStart = {
                                tot = 0f
                                dragging = false
                                edge = false
                                dirD = 0
                                vel = 0f
                                lastT = 0L
                            },
                            onDragEnd = {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                if (dragging) {
                                    val p = slideManual.floatValue
                                    val toward = -dirD * vel // > 0: ngón tay đang đi theo hướng hoàn tất
                                    val complete = if (toward > 0.7f) true else if (toward < -0.7f) false else p > 0.4f
                                    val om = oldMode
                                    val ms = (((if (complete) 1f - p else p) * 240f) + 60f).toInt()
                                    scope.launch {
                                        animate(
                                            p, if (complete) 1f else 0f,
                                            animationSpec = tween(ms, easing = LinearOutSlowInEasing)
                                        ) { v, _ -> slideManual.floatValue = v }
                                        if (complete) {
                                            ss.start = 0L
                                            ss.manual = false
                                            ss.active = false
                                            slideEndTick.intValue++
                                        } else {
                                            ss.suppress = true
                                            onModeNow(om)
                                        }
                                    }
                                } else if (edge) {
                                    scope.launch {
                                        animate(edgePx.floatValue, 0f, animationSpec = tween(200)) { v, _ ->
                                            edgePx.floatValue = v
                                        }
                                    }
                                }
                                dragging = false
                                edge = false
                            },
                            onDragCancel = {
                                if (dragging) {
                                    val om = oldMode
                                    scope.launch {
                                        animate(slideManual.floatValue, 0f, animationSpec = tween(160)) { v, _ ->
                                            slideManual.floatValue = v
                                        }
                                        ss.suppress = true
                                        onModeNow(om)
                                    }
                                } else if (edge) {
                                    edgePx.floatValue = 0f
                                }
                                dragging = false
                                edge = false
                            },
                            onHorizontalDrag = { change, dx ->
                                if (drag.item == null) {
                                    tot += dx
                                    val dt = change.uptimeMillis - lastT
                                    if (lastT != 0L && dt > 0L) vel = 0.7f * vel + 0.3f * (dx / dt.toFloat())
                                    lastT = change.uptimeMillis
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    if (!dragging && !edge) {
                                        val d = if (tot < 0f) 1 else -1
                                        val cur = tabOrder.indexOf(modeNow)
                                        val nx = cur + d
                                        if (cur >= 0 && nx in 0..2) {
                                            dirD = d
                                            oldMode = modeNow
                                            ss.manual = true
                                            slideManual.floatValue = 0f
                                            dragging = true
                                            onModeNow(tabOrder[nx])
                                        } else {
                                            edge = true
                                        }
                                    }
                                    if (dragging) {
                                        slideManual.floatValue = (-dirD * tot / w).coerceIn(0f, 1f)
                                    } else if (edge) {
                                        edgePx.floatValue = (tot * 0.35f).coerceIn(-w * 0.25f, w * 0.25f)
                                    }
                                }
                            }
                        )
                    }
                },
            header = {
                ScreenHeader(
                    title = titleOf(mode),
                    pal = pal,
                    onLongPress = onSettings,
                    onTap = { scrollTop() },
                    searching = searching,
                    query = query,
                    onQuery = { query = it },
                    onSubmit = { submitSearch() },
                    onClose = { onSearching(false) },
                    focus = focus,
                    leading = hdrLeading,
                    trailing = hdrTrailing,
                    prevTitle = ss.prevTitle,
                    slideDir = ss.dir,
                    slideProgress = slideP
                )
            }
        ) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
            val oldPg = ss.oldPage
            if (sliding && oldPg != null) {
                key(ss.seq) {
                    // trang cũ: bản dựng thật, không tương tác, trượt ra khỏi khung
                    val oldState = rememberLazyListState(ss.oldIndex, ss.oldOffset)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = -ss.dir * slideP() * size.width }
                    ) {
                        AppList(
                            display = oldPg.display,
                            selectedKey = oldPg.selectedKey,
                            footerSelected = oldPg.footerSelected,
                            state = oldState,
                            pal = pal,
                            notifs = notifs,
                            expanded = oldPg.expanded,
                            footer = oldPg.footer,
                            widgets = widgetMap,
                            pinnedKeys = pinned.toSet(),
                            drag = null,
                            hl = null,
                            reply = null,
                            selectMode = oldPg.selectMode,
                            checked = oldPg.checked,
                            onTap = { _, _ -> },
                            onBadge = { },
                            onLong = { },
                            onNotifClick = { },
                            onNotifDismiss = { }
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pp = slideP()
                        translationX =
                            if (sliding && pp < 1f) ss.dir * (1f - pp) * size.width else edgePx.floatValue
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
                onFooter = { footerAction() },
                widgets = widgetMap,
                pinnedKeys = pinned.toSet(),
                drag = if (searching) null else drag,
                hl = hl,
                reply = reply,
                selectMode = selectMode && mode == 1,
                checked = checked,
                onTap = { item, r ->
                    selectKeyStop(item.key)
                    when (item) {
                        is DApp -> {
                            if (selectMode && mode == 1) {
                                val k = item.app.key
                                checked = if (checked.contains(k)) checked - k else checked + k
                            } else {
                                launchShown(item.app, r)
                            }
                        }
                        is DFolder -> toggle(item.expandKey)
                        else -> {}
                    }
                },
                onBadge = { item ->
                    selectKeyStop(item.key)
                    when (item) {
                        is DApp -> toggle(item.expandKey)
                        is DFolder -> toggle(item.expandKey)
                        else -> {}
                    }
                },
                onLong = { item ->
                    selectKeyStop(item.key)
                    menuTarget = item
                },
                onMenuCancel = { menuTarget = null },
                onDrop = { dragged, hk -> onDropItem(dragged, hk) },
                onHistClick = { h ->
                    selectKeyStop(h.key)
                    openHist(h)
                },
                onHistLong = { h ->
                    selectKeyStop(h.key)
                    delTarget = h
                },
                onNotifClick = { n ->
                    selectNotifStop(n.key)
                    openNotif(n)
                },
                onNotifDismiss = { n ->
                    selectNotifStop(n.key)
                    NotifStore.remove(n)
                }
            )
            }
            }
        }
        Spacer(Modifier.height(30.dp))
        ClickWheel(
            modifier = Modifier.fillMaxWidth(0.85f),
            wheel = pal.wheel,
            center = pal.center,
            labelColor = pal.label,
            shadow = pal.shadow,
            labels = buttons.mapIndexed { i, b ->
                if ((i == 1 || i == 2) && b.type == "page") (if (i == 1) "◀◀" else "▶▶")
                else if (b.type == "dismiss1" || b.type == "dismissall") "@dismissall"
                else b.label
            },
            haptics = haptics,
            onStep = { move(it) },
            onButton = { handleButton(it) },
            onCenter = { centerTap() },
            onCenterLong = { centerLong() },
            onButtonLong = { handleButtonLong(it) }
        )
        Spacer(Modifier.height(10.dp))
    }
    }

    menuTarget?.let { t ->
        ItemMenu(
            target = t,
            kind = if (searching) 2 else if (mode == 1) 1 else 0,
            apps = apps,
            homeLayout = layout,
            onHomeLayout = onLayout,
            allLayout = allLayout,
            onAllLayout = onAllLayout,
            onHide = onHide,
            onDismiss = { menuTarget = null },
            pinned = (t as? DApp)?.let { pinned.contains(it.app.key) } == true,
            onPin = { app ->
                if (!pinned.contains(app.key) && layout != null && !layout.homeKeys().contains(app.key)) {
                    onLayout(layout.addApp(app.key))
                }
                onTogglePin(app)
            },
            onWindow = { app -> launchAppWindowed(ctx, app, frameRect) }
        )
    }

    delTarget?.let { h ->
        AlertDialog(
            onDismissRequest = { delTarget = null },
            title = { Text("Xoá thông báo khỏi lịch sử?") },
            text = { Text((h.e.title + "\n" + h.e.text).trim().take(200)) },
            confirmButton = {
                TextButton(onClick = {
                    HistoryStore.delete(ctx, h.e.id)
                    delTarget = null
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { delTarget = null }) { Text("Huỷ") } }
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
                    val lay = allLayout ?: defaultLayout(searchApps)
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

private const val SLIDE_NS = 300_000_000L

/** Trạng thái hiệu ứng lướt trang khi đổi tab (lastMode / hướng / lớp đang ghi hình / thời điểm bắt đầu). */
private class SlideCtl(initialMode: Int) {
    var lastMode = initialMode
    var dir = 0
    var parity = 0
    var prevTitle = ""
    var start = 0L
    /** Đang kéo theo ngón tay (hoặc đang chạy nốt sau khi nhả): tiến độ lấy từ ngón tay chứ không theo đồng hồ. */
    var manual = false
    /** Lần đổi trang kế tiếp là quay về trang cũ sau khi huỷ kéo: không chạy hiệu ứng. */
    var suppress = false
    /** Đang dựng song song trang cũ + trang mới để lướt. */
    var active = false
    var seq = 0
    var oldPage: PageSnap? = null
    var oldIndex = 0
    var oldOffset = 0
}

/** Ảnh chụp dữ liệu của 1 trang (để dựng lại trang cũ trong lúc lướt). */
private class PageSnap(
    val display: List<DItem>,
    val selectedKey: String?,
    val footerSelected: Boolean,
    val expanded: Set<String>,
    val footer: String?,
    val selectMode: Boolean,
    val checked: Set<String>
)

/** 2 chấm báo đang ở Apps (trái) hay All Apps (phải): chấm sáng lớn hơn chấm mờ một chút. */
@Composable
fun PageDots(mode: Int, pal: Palette, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..1) {
            val on = i == mode
            val sz by animateDpAsState(if (on) 7.dp else 5.dp)
            Box(
                Modifier
                    .size(sz)
                    .clip(CircleShape)
                    .background(if (on) pal.screenFg else pal.screenFg.copy(alpha = 0.35f))
            )
        }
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
    onTap: () -> Unit = {},
    searching: Boolean = false,
    query: String = "",
    onQuery: (String) -> Unit = {},
    onSubmit: () -> Unit = {},
    onClose: () -> Unit = {},
    focus: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onSwipe: ((Int) -> Unit)? = null,
    prevTitle: String? = null,
    slideDir: Int = 0,
    slideProgress: () -> Float = { 1f }
) {
    val tapNow by rememberUpdatedState(onTap)
    val longNow by rememberUpdatedState(onLongPress)
    val swipeNow by rememberUpdatedState(onSwipe)
    var hdrW by remember { mutableFloatStateOf(1f) }
    val twPx = with(LocalDensity.current) { 24.dp.toPx() } // chữ lướt ~2 chữ cái thì biến mất
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { hdrW = it.width.toFloat() }
            .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
            .pointerInput(searching) {
                if (!searching) detectTapGestures(onTap = { tapNow() }, onLongPress = { longNow() })
            }
            .pointerInput(searching, onSwipe != null) {
                if (!searching && onSwipe != null) {
                    var tot = 0f
                    val th = 36.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { tot = 0f },
                        onDragEnd = {
                            // vuốt sang trái -> All Apps (bên phải), sang phải -> Apps (bên trái)
                            if (tot < -th) swipeNow?.invoke(1) else if (tot > th) swipeNow?.invoke(-1)
                        },
                        onDragCancel = { tot = 0f },
                        onHorizontalDrag = { _, dx -> tot += dx }
                    )
                }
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
            Text(
                title,
                color = pal.screenFg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer {
                    // chữ của trang mới: từ mép lướt vào, chỉ hiện ra ở đoạn cuối (~2 chữ cái)
                    val off = slideDir * (1f - slideProgress()) * hdrW
                    translationX = off
                    alpha = (1f - abs(off) / twPx).coerceIn(0f, 1f)
                }
            )
            if (prevTitle != null && slideDir != 0) {
                Text(
                    prevTitle,
                    color = pal.screenFg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer {
                        // chữ của trang cũ: lướt đi và biến mất sau ~2 chữ cái
                        val off = -slideDir * slideProgress() * hdrW
                        translationX = off
                        alpha = (1f - abs(off) / twPx).coerceIn(0f, 1f)
                    }
                )
            }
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
    widgets: Map<String, List<WidgetItem>> = emptyMap(),
    pinnedKeys: Set<String> = emptySet(),
    footer: String? = null,
    onFooter: () -> Unit = {},
    drag: DragCtl? = null,
    hl: HlCtl? = null,
    reply: ReplyCtl? = null,
    selectMode: Boolean = false,
    checked: Set<String> = emptySet(),
    onTap: (DItem, Rect) -> Unit,
    onBadge: (DItem) -> Unit,
    onLong: (DItem) -> Unit,
    onMenuCancel: () -> Unit = {},
    onDrop: (DItem, String?) -> Unit = { _, _ -> },
    onNotifClick: (NotifItem) -> Unit,
    onNotifDismiss: (NotifItem) -> Unit,
    onHistClick: (DHist) -> Unit = {},
    onHistLong: (DHist) -> Unit = {}
) {
    val hlBrush = Brush.verticalGradient(listOf(lerp(pal.highlight, Color.White, 0.18f), pal.highlight))
    val band1 = lerp(pal.bg, Color.White, if (pal.dark) 0.10f else 0.35f)
    val band2 = lerp(pal.bg, Color.White, if (pal.dark) 0.20f else 0.55f)
    val hlTop = lerp(pal.highlight, Color.White, 0.18f)
    val replyCtl = reply ?: remember { ReplyCtl() }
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
                    .then(if (drag?.item?.key == d.key) Modifier.alpha(0.35f) else Modifier)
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
                    .then(
                        if (hl != null && d !is DWidget && d !is DSummary) Modifier.drawBehind { drawBarSlice(hl, state, idx, hlTop, pal.highlight) }
                        else Modifier
                    )
                // dòng này đang nằm dưới vạch xanh? (vạch là vị trí, nên chữ nào trôi qua vạch thì đổi màu)
                val rowSel by remember(d.key, idx) {
                    derivedStateOf {
                        if (hl != null) hl.covers(state, idx, 0f, 0f) else d.key == selectedKey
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
                            drag?.pos = p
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
                        selected = rowSel,
                        count = (notifs[d.app.nkey]?.count { !it.isMedia } ?: 0),
                        media = notifs[d.app.nkey]?.firstOrNull { it.isMedia },
                        hasWidget = !widgets[d.app.nkey].isNullOrEmpty(),
                        open = expanded.contains(d.expandKey),
                        pinned = d.folderId == null && pinnedKeys.contains(d.app.key),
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
                        selected = rowSel,
                        open = expanded.contains(d.expandKey),
                        count = d.apps.sumOf { a -> notifs[a.nkey]?.count { !it.isMedia } ?: 0 },
                        media = d.apps.firstNotNullOfOrNull { a -> notifs[a.nkey]?.firstOrNull { it.isMedia } },
                        pal = pal,
                        hlBrush = hlBrush,
                        rowMod = frame,
                        cb = cb,
                        drag = drag,
                        onBadge = { onBadge(d) }
                    )
                    is DWidget -> WidgetRow(d, frame)
                    is DSummary -> SummaryRow(d, frame, pal)
                    is DHist -> {
                        val bodySel by remember(d.key, idx) {
                            derivedStateOf {
                                hl != null && hl.covers(state, idx, 0f, (hl.bodyH[d.key] ?: 0).toFloat())
                            }
                        }
                        val actSel by remember(d.key, idx) {
                            derivedStateOf {
                                hl != null && (hl.actH[d.key] ?: 0) > 0 &&
                                    hl.covers(
                                        state, idx,
                                        (hl.bodyH[d.key] ?: 0).toFloat(),
                                        (hl.actH[d.key] ?: 0).toFloat()
                                    )
                            }
                        }
                        HistRow(
                            d = d,
                            bodySel = bodySel,
                            actSel = actSel,
                            curSub = if (hl != null && hl.selKey == d.key) hl.sub else -1,
                            pal = pal,
                            rowMod = frame,
                            hl = hl,
                            reply = replyCtl,
                            onClick = onHistClick,
                            onLong = onHistLong
                        )
                    }
                    is DNotif -> {
                        val bodySel by remember(d.key, idx) {
                            derivedStateOf {
                                hl != null && hl.covers(state, idx, 0f, (hl.bodyH[d.key] ?: 0).toFloat())
                            }
                        }
                        val actSel by remember(d.key, idx) {
                            derivedStateOf {
                                hl != null && (hl.actH[d.key] ?: 0) > 0 &&
                                    hl.covers(
                                        state, idx,
                                        (hl.bodyH[d.key] ?: 0).toFloat(),
                                        (hl.actH[d.key] ?: 0).toFloat()
                                    )
                            }
                        }
                        NotifRow(
                            d = d,
                            bodySel = bodySel,
                            actSel = actSel,
                            curSub = if (hl != null && hl.selKey == d.key) hl.sub else -1,
                            pal = pal,
                            rowMod = frame,
                            hl = hl,
                            reply = replyCtl,
                            onClick = onNotifClick,
                            onDismiss = onNotifDismiss
                        )
                    }
                }
            }
            if (footer != null) {
                item(key = "footer") {
                    val fIdx = display.size
                    val fSel by remember(fIdx) {
                        derivedStateOf {
                            if (hl != null) hl.covers(state, fIdx, 0f, 0f) else footerSelected
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .then(
                                if (hl != null) Modifier.drawBehind { drawBarSlice(hl, state, fIdx, hlTop, pal.highlight) }
                                else if (footerSelected) Modifier.background(hlBrush)
                                else Modifier
                            )
                            .clickable { onFooter() }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fg = if (fSel) pal.highlightFg else pal.screenFg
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

/** Vẽ phần của vạch xanh (vị trí cố định theo danh sách) nằm trong dòng lazy có chỉ số idx. */
private fun DrawScope.drawBarSlice(hl: HlCtl, state: LazyListState, idx: Int, c1: Color, c2: Color) {
    val r = hl.rect(state) ?: return
    val top = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.offset?.toFloat() ?: return
    val y0 = r.top - top
    val y1 = r.bottom - top
    if (y1 <= 0f || y0 >= size.height || y1 <= y0) return
    clipRect(0f, 0f, size.width, size.height) {
        drawRect(
            brush = Brush.verticalGradient(listOf(c1, c2), startY = y0, endY = y1),
            topLeft = Offset(0f, y0),
            size = Size(size.width, y1 - y0)
        )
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
    media: NotifItem?,
    hasWidget: Boolean,
    open: Boolean,
    pinned: Boolean,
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
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val cbs = rememberUpdatedState(cb)
    // dòng đang bị kéo được ghim để không bị huỷ khi danh sách tự cuộn đẩy nó ra khỏi màn hình
    val pinContainer = LocalPinnableContainer.current
    val dragging = drag?.item?.key == d.key
    DisposableEffect(dragging) {
        val handle = if (dragging) pinContainer?.pin() else null
        onDispose { handle?.release() }
    }
    Row(
        rowMod
            .height(44.dp)
            .onGloballyPositioned {
                coordsRef[0] = it
                bounds = it.boundsInWindow()
                drag?.bounds?.put(d.key, bounds)
            }
            .pointerInput(Unit) {
                rowGestures(
                    onTap = { cbs.value.onTap(bounds) },
                    onHold = { cbs.value.onHold() },
                    onDragStart = { cbs.value.onDragStart() },
                    onMove = { p ->
                        val c = coordsRef[0]
                        val w = if (c != null && c.isAttached) c.localToWindow(p) else Offset(bounds.left + p.x, bounds.top + p.y)
                        cbs.value.onMove(w)
                    },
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
        } else {
            if (pinned) PinBadge(pal)
            if (media != null) MediaBubble(mediaTitle(media), pal) { onBadge() }
            if (count > 0) {
                NotifBadge(count, pal, open) { onBadge() }
            } else if (hasWidget && media == null) {
                // app chỉ có widget: nút tròn với mũi tên (bấm để bung / thu widget)
                NotifBadge(0, pal, open) { onBadge() }
            }
        }
    }
}

/** Nút tròn nổi chứa icon ghim (app đã ghim lên đầu), cùng kiểu với nút tròn thông báo. */
@Composable
private fun PinBadge(pal: Palette) {
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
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
            PinIcon(true, pal.screenFg, Modifier)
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
internal fun Chevron(color: Color, open: Boolean) {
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
    media: NotifItem?,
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
        if (media != null) MediaBubble(mediaTitle(media), pal) { onBadge() }
        if (count > 0) {
            NotifBadge(count, pal) { onBadge() }
        }
        Chevron(fg.copy(alpha = 0.6f), open)
    }
}

/** Icon ghim: rỗng = chưa ghim, đặc = đã ghim. */
@Composable
private fun PinIcon(pinned: Boolean, color: Color, modifier: Modifier) {
    Canvas(modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val c = if (pinned) color else color.copy(alpha = 0.6f)
        rotateDraw(40f, Offset(w / 2f, h / 2f)) {
            val bodyTop = h * 0.06f
            val flange = h * 0.52f
            drawRoundRect(
                color = c,
                topLeft = Offset(w * 0.34f, bodyTop),
                size = Size(w * 0.32f, flange - bodyTop),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = if (pinned) Fill else Stroke(width = sw)
            )
            drawLine(c, Offset(w * 0.2f, flange), Offset(w * 0.8f, flange), sw, StrokeCap.Round)
            drawLine(c, Offset(w * 0.5f, flange), Offset(w * 0.5f, h * 0.97f), sw, StrokeCap.Round)
        }
    }
}

private fun formatHistTime(t: Long): String {
    val now = java.util.Calendar.getInstance()
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = t
    val same = now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) &&
        now.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)
    val f = java.text.SimpleDateFormat(if (same) "HH:mm" else "dd/MM HH:mm", java.util.Locale.getDefault())
    return f.format(java.util.Date(t))
}

/**
 * Dòng thông báo trong lịch sử: dòng đầu của mỗi nhóm gộp luôn icon tròn + tên app (+ số lượng) vào cùng 1 dòng
 * được tô khi con trỏ trỏ tới; thông báo còn sống ở hệ thống thì có nút chức năng (con trỏ đi qua từng nút).
 */
@Composable
private fun HistRow(
    d: DHist,
    bodySel: Boolean,
    actSel: Boolean,
    curSub: Int,
    pal: Palette,
    rowMod: Modifier,
    hl: HlCtl?,
    reply: ReplyCtl,
    onClick: (DHist) -> Unit,
    onLong: (DHist) -> Unit
) {
    val ctx = LocalContext.current
    val fg = if (bodySel) pal.highlightFg else pal.screenFg
    val afg = if (actSel) pal.highlightFg else pal.screenFg
    val acts = d.actions
    val replyFor = if (reply.key == d.key) reply.idx else -1
    var replyText by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    fun doSend() {
        if (replyFor < 0 || replyFor >= acts.size) return
        if (replyText.isBlank()) return
        sendReply(ctx, acts[replyFor], replyText)
        replyText = ""
        reply.close()
        try {
            fm.clearFocus()
        } catch (_: Exception) {
        }
    }
    LaunchedEffect(replyFor) {
        if (replyFor >= 0) {
            try {
                fr.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    val app = d.app
    // app không có trong danh sách launcher (vd ảnh chụp màn hình): lấy icon + tên từ PackageManager
    val fb = remember(d.e.pkg) { if (d.app == null) PkgIcons.get(ctx, d.e.pkg) else null }
    val fbIcon = fb?.second
    Column(rowMod) {
        Column(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { hl?.setBody(d.key, it.height) }
                .pointerInput(d.key) {
                    detectTapGestures(onTap = { onClick(d) }, onLongPress = { onLong(d) })
                }
        ) {
            val fresh = d.e.time > HistSeen.ts
            if (d.header) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (fresh) drawCircle(
                                Color(0xFF34C759),
                                radius = 3.5.dp.toPx(),
                                center = Offset(6.dp.toPx(), size.height / 2f + 3.dp.toPx())
                            )
                        }
                        .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (app != null) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                        )
                    } else if (fbIcon != null) {
                        Image(
                            bitmap = fbIcon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(fg.copy(alpha = 0.2f))
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        app?.label ?: fb?.first ?: d.e.pkg,
                        color = fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (d.count > 1) {
                        Text(
                            d.count.toString(),
                            color = fg.copy(alpha = 0.6f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .height(1.dp)
                        .background(fg.copy(alpha = 0.15f))
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (fresh && !d.header) drawCircle(
                            Color(0xFF34C759),
                            radius = 3.5.dp.toPx(),
                            center = Offset(6.dp.toPx(), 6.dp.toPx() + 10.dp.toPx())
                        )
                    }
                    .padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        d.e.title.ifBlank { " " },
                        color = fg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatHistTime(d.e.time),
                        color = fg.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                if (d.e.text.isNotBlank()) {
                    Text(
                        d.e.text,
                        color = fg.copy(alpha = 0.78f),
                        fontSize = 13.5.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // nút chức năng (chỉ có khi thông báo còn đang hiện ở hệ thống)
        if (acts.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { hl?.setAct(d.key, it.height) }
                    .padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                acts.forEachIndexed { i, a ->
                    if (i > 0) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(afg.copy(alpha = 0.25f))
                        )
                    }
                    val bubbled = curSub == i && acts.size >= 2
                    val bubbleShape = RoundedCornerShape(16.dp)
                    val bubbleMod = if (bubbled) {
                        Modifier
                            .shadow(2.dp, bubbleShape)
                            .clip(bubbleShape)
                            .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))
                                ),
                                bubbleShape
                            )
                    } else {
                        Modifier
                    }
                    Text(
                        a.title,
                        color = if (bubbled) pal.screenFg else afg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(bubbleMod)
                            .clickable {
                                if (a.remote != null) reply.toggle(d.key, i) else sendPending(ctx, a.pi)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (replyFor >= 0 && replyFor < acts.size) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, bottom = 8.dp),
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
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { doSend() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fr)
                            .onPreviewKeyEvent { ev ->
                                if ((ev.key == Key.Enter || ev.key == Key.NumPadEnter) && ev.type == KeyEventType.KeyDown) {
                                    doSend()
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
                Text(
                    "Gửi",
                    color = pal.highlight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (replyText.isBlank()) reply.close() else doSend()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun NotifRow(
    d: DNotif,
    bodySel: Boolean,
    actSel: Boolean,
    curSub: Int,
    pal: Palette,
    rowMod: Modifier,
    hl: HlCtl?,
    reply: ReplyCtl,
    onClick: (NotifItem) -> Unit,
    onDismiss: (NotifItem) -> Unit
) {
    val ctx = LocalContext.current
    val fg = if (bodySel) pal.highlightFg else pal.screenFg
    val afg = if (actSel) pal.highlightFg else pal.screenFg
    val startPad = if (d.depth > 1) 38.dp else 24.dp
    val replyFor = if (reply.key == d.key) reply.idx else -1
    var replyText by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val pinned = NotifStore.isPinned(d.n.key)
    // Gửi trả lời: dùng chung cho nút "Gửi", phím Enter của bàn phím ảo (nút Send) và Enter của bàn phím vật lý
    fun doSend() {
        if (replyFor < 0 || replyFor >= d.n.actions.size) return
        if (replyText.isBlank()) return
        sendReply(ctx, d.n.actions[replyFor], replyText)
        replyText = ""
        reply.close()
        try {
            fm.clearFocus()
        } catch (_: Exception) {
        }
    }
    LaunchedEffect(replyFor) {
        if (replyFor >= 0) {
            try {
                fr.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    // rowMod đã vẽ vạch xanh phía sau; các dòng con để trong suốt
    Column(rowMod) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .onSizeChanged { hl?.setBody(d.key, it.height) }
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
                if (d.n.lines.isNotEmpty()) {
                    // chat nhiều tin: hiện đủ từng tin như khi mở rộng trên thanh thông báo hệ thống
                    for (ln in d.n.lines) {
                        Text(
                            ln,
                            color = fg.copy(alpha = 0.75f),
                            fontSize = 13.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (d.n.text.isNotBlank()) {
                    Text(
                        d.n.text,
                        color = fg.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // nút ghim (cạnh nút ✕): nhấn để ghim / bỏ ghim
            PinIcon(
                pinned = pinned,
                color = fg,
                modifier = Modifier
                    .clickable { NotifStore.togglePin(d.n.key) }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            )
            if (d.n.clearable) {
                Text(
                    "✕",
                    color = fg.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clickable { onDismiss(d.n) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
        }
        // nút hành động của thông báo: Trả lời, Đánh dấu đã đọc...
        if (d.n.actions.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { hl?.setAct(d.key, it.height) }
                    .padding(start = startPad - 8.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                d.n.actions.forEachIndexed { i, a ->
                    if (i > 0) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(afg.copy(alpha = 0.25f))
                        )
                    }
                    // bubble nổi (cùng màu / độ nổi với banner "Apps") quanh nút đang trỏ tới;
                    // chỉ hiện khi thông báo có từ 2 nút trở lên
                    val bubbled = curSub == i && d.n.actions.size >= 2
                    val bubbleShape = RoundedCornerShape(16.dp)
                    val bubbleMod = if (bubbled) {
                        Modifier
                            .shadow(2.dp, bubbleShape)
                            .clip(bubbleShape)
                            .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))
                                ),
                                bubbleShape
                            )
                    } else {
                        Modifier
                    }
                    Text(
                        a.title,
                        color = if (bubbled) pal.screenFg else afg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(bubbleMod)
                            .clickable {
                                if (a.remote != null) {
                                    reply.toggle(d.key, i)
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
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { doSend() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fr)
                            .onPreviewKeyEvent { ev ->
                                if ((ev.key == Key.Enter || ev.key == Key.NumPadEnter) && ev.type == KeyEventType.KeyDown) {
                                    doSend()
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
                Text(
                    "Gửi",
                    color = pal.highlight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (replyText.isBlank()) reply.close() else doSend()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun mediaTitle(n: NotifItem): String =
    n.title.ifBlank { n.text }.ifBlank { "Đang phát" }

/** Bubble "đang phát media" (như chip media trên thanh trạng thái): viên thuốc nổi cùng kiểu với badge số, kèm tên bài / chương. */
@Composable
private fun MediaBubble(title: String, pal: Palette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(36.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .widthIn(max = 150.dp)
                .height(26.dp)
                .shadow(2.dp, shape)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(pal.headerTop, pal.headerBottom)))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))
                    ),
                    shape
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 3 vạch equalizer
            Canvas(Modifier.size(width = 11.dp, height = 11.dp)) {
                val bw = 2.2.dp.toPx()
                val gap = (size.width - bw * 3f) / 2f
                val hs = floatArrayOf(0.55f, 1f, 0.75f)
                for (i in 0..2) {
                    val h = size.height * hs[i]
                    drawRoundRect(
                        color = pal.screenFg,
                        topLeft = Offset(i * (bw + gap), size.height - h),
                        size = Size(bw, h),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                color = pal.screenFg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Badge tròn nổi lên nhẹ, cùng màu thanh banner, ở bên phải mỗi dòng app. */
@Composable
private fun NotifBadge(count: Int, pal: Palette, open: Boolean = false, onClick: () -> Unit) {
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
            if (count > 0) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = pal.screenFg,
                    fontSize = if (count > 99) 9.sp else 12.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Canvas(
                    Modifier
                        .size(width = 10.dp, height = 6.dp)
                        .rotate(if (open) 180f else 0f)
                ) {
                    val sw = 1.8.dp.toPx()
                    drawLine(
                        color = pal.screenFg,
                        start = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        end = Offset(size.width / 2f, size.height - 0.5.dp.toPx()),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = pal.screenFg,
                        start = Offset(size.width / 2f, size.height - 0.5.dp.toPx()),
                        end = Offset(size.width - 0.5.dp.toPx(), 0.5.dp.toPx()),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                }
            }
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
        "swap" -> "Đổi qua lại Apps ↔ All Apps"
        "history" -> "Mở Notification history"
        "tabprev" -> "Chuyển sang tab bên trái (Notifications ← Apps ← All Apps)"
        "tabnext" -> "Chuyển sang tab bên phải (Notifications → Apps → All Apps)"
        "popupmode" -> "Bật / tắt chế độ iPod (popup)"
        "scrolltop" -> "Cuộn danh sách về đầu"
        "popupclose" -> "Đóng cửa sổ popup"
        "popupfull" -> "Đưa popup ra toàn màn hình"
        "popuptop" -> "Cuộn popup lên đầu"
        "inherit" -> "Giống nhấn giữ thường"
        "search" -> "Tìm kiếm"
        "checkall" -> "Mở tất cả thông báo"
        "dismiss1" -> "Tắt thông báo đang trỏ"
        "dismissall" -> "Tắt tất cả thông báo (trừ đã ghim)"
        "app" -> "App: " + a.label
        "shortcut" -> "Shortcut: " + a.label
        else -> "Không"
    }
}

private class PickItem(val label: String, val onClick: () -> Unit)

@Composable
fun ActionPicker(
    slot: String,
    kind: Int = 0,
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
        else -> {
            val l = ArrayList<PickItem>()
            if (kind == 2) l.add(PickItem("Giống nhấn giữ thường") { onPick(BtnAction("inherit", "", "")) })
            l.add(PickItem("Mở app…") { stage = "apps" })
            l.add(PickItem("Shortcut của app…") { stage = "shortcutApps" })
            l.add(PickItem("Đổi qua lại Apps ↔ All Apps (icon 2 mũi tên)") { onPick(BtnAction("swap", "", "@swap")) })
            l.add(PickItem("Chuyển sang tab bên trái (icon ⏮)") { onPick(BtnAction("tabprev", "", "@prev")) })
            l.add(PickItem("Chuyển sang tab bên phải (icon ⏭)") { onPick(BtnAction("tabnext", "", "@next")) })
            l.add(PickItem("Mở Notification history (bấm lần nữa để về Apps)") { onPick(BtnAction("history", "", "@history")) })
            l.add(PickItem("Bật / tắt chế độ iPod (popup)") { onPick(BtnAction("popupmode", "", "")) })
            l.add(PickItem("Chuyển sang Apps") { onPick(BtnAction("page", "1", "Home")) })
            l.add(PickItem("Chuyển sang All Apps") { onPick(BtnAction("page", "2", "Apps")) })
            l.add(PickItem("Tìm kiếm") { onPick(BtnAction("search", "", "@search")) })
            l.add(PickItem("Cuộn lên 1 trang") { onPick(BtnAction("pgup", "", "◀◀")) })
            l.add(PickItem("Cuộn xuống 1 trang") { onPick(BtnAction("pgdn", "", "▶▶")) })
            l.add(PickItem("Cuộn danh sách về đầu") { onPick(BtnAction("scrolltop", "", "")) })
            l.add(PickItem("Cài đặt (MENU)") { onPick(BtnAction("settings", "", "MENU")) })
            l.add(PickItem("Mở tất cả thông báo (nhãn vẫn là MENU)") { onPick(BtnAction("checkall", "", "MENU")) })
            l.add(PickItem("Tắt thông báo đang trỏ (xoá khỏi lịch sử có xác nhận)") { onPick(BtnAction("dismiss1", "", "@dismissall")) })
            l.add(PickItem("Tắt tất cả thông báo (trừ đã ghim)") { onPick(BtnAction("dismissall", "", "@dismissall")) })
            l.add(PickItem("Popup: đóng cửa sổ") { onPick(BtnAction("popupclose", "", "")) })
            l.add(PickItem("Popup: đưa ra toàn màn hình") { onPick(BtnAction("popupfull", "", "")) })
            l.add(PickItem("Popup: cuộn lên đầu") { onPick(BtnAction("popuptop", "", "")) })
            l.add(PickItem("Không làm gì") { onPick(BtnAction("none", "", "")) })
            l
        }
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
