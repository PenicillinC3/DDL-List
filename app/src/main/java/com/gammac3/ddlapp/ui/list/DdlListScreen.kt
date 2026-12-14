package com.gammac3.ddlapp.ui.list

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gammac3.ddlapp.DdlApplication
import com.gammac3.ddlapp.capture.CaptureEntryCapsule
import com.gammac3.ddlapp.capture.CaptureSettingsSheet
import com.gammac3.ddlapp.logic.DdlGrouper
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.model.DdlGroup
import com.gammac3.ddlapp.model.DdlRow
import com.gammac3.ddlapp.ui.Format
import com.gammac3.ddlapp.ui.SlideEase
import com.gammac3.ddlapp.ui.SlideMs
import com.gammac3.ddlapp.ui.theme.Clay
import com.gammac3.ddlapp.ui.theme.FigureFont
import com.gammac3.ddlapp.ui.theme.HomeCanvas
import com.gammac3.ddlapp.ui.theme.SansFont
import com.gammac3.ddlapp.ui.theme.UiFont
import com.gammac3.ddlapp.ui.theme.homeListCanvasColor
import com.gammac3.ddlapp.ui.theme.SerifFont
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val groupOrder = listOf(
    DdlGroup.OVERDUE, DdlGroup.TODAY, DdlGroup.TOMORROW,
    DdlGroup.THIS_WEEK, DdlGroup.LATER, DdlGroup.DONE,
)

private const val FilterHeaderSpaceKey = "filter_header_space"

internal fun filterHeaderTop(
    topPaddingPx: Int,
    blockHeightPx: Int,
    anchorOffsetPx: Int?,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
): Int {
    // Anchor offsets are relative to content padding, including while the anchor is inside it.
    val top = topPaddingPx + when {
        anchorOffsetPx != null -> anchorOffsetPx
        firstVisibleItemIndex == 0 -> -firstVisibleItemScrollOffset
        else -> return -blockHeightPx
    }
    return top.coerceIn(-blockHeightPx, topPaddingPx)
}

/** 组名（资源化：系统切英文后自动映射 Overdue/Today/…）。 */
@Composable
private fun groupName(g: DdlGroup): String = when (g) {
    DdlGroup.OVERDUE -> stringResource(R.string.group_overdue)
    DdlGroup.TODAY -> stringResource(R.string.group_today)
    DdlGroup.TOMORROW -> stringResource(R.string.group_tomorrow)
    DdlGroup.THIS_WEEK -> stringResource(R.string.group_next_week)
    DdlGroup.LATER -> stringResource(R.string.group_later)
    DdlGroup.DONE -> stringResource(R.string.group_done)
}

/** 三个档位的滚动位置：[(index, offset) × 3] 存成一个 Int 列表，进出设置页后原样还原。 */
private val ListStatesSaver = listSaver<Map<DdlFilter, LazyListState>, Int>(
    save = { states ->
        DdlFilter.entries.flatMap { f ->
            val s = states.getValue(f)
            listOf(s.firstVisibleItemIndex, s.firstVisibleItemScrollOffset)
        }
    },
    restore = { flat ->
        DdlFilter.entries.mapIndexed { i, f ->
            f to LazyListState(flat[i * 2], flat[i * 2 + 1])
        }.toMap()
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DdlListScreen(
    viewModel: DdlListViewModel,
    onEdit: (DdlRow?) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showStatistics by rememberSaveable { mutableStateOf(false) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            viewModel.gcTombstones(now) // 墓碑槽窗口走完即从 UI 收场
            viewModel.gcPostponements(now) // 顺延撤销槽与墓碑同拍收场
            delay(1_000)
        }
    }
    val zone = remember { ZoneId.systemDefault() }
    var doneExpanded by rememberSaveable { mutableStateOf(false) }
    var captureSettingsOpen by rememberSaveable { mutableStateOf(false) }

    // 通知权限（Android 13+）：以系统通知开关为真源，每次回前台刷新
    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var notifDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notifGranted && !notifDenied
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 精确闹钟（Android 12+，canScheduleExact 内部处理低版本）
    var exactOk by remember { mutableStateOf(true) }
    // 电池白名单（准点保障）：回前台按系统真源刷新；「先不」仅本次会话收起
    var batteryWhitelisted by remember { mutableStateOf(true) }
    var batteryCardDismissed by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notifGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (notifGranted) notifDenied = false
        exactOk = (context.applicationContext as DdlApplication)
            .container.scheduler.canScheduleExact()
        batteryWhitelisted = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }

    // 顺延完成 → Snackbar「已顺延到 … · 撤销」（v1.15.0）；动作回写原截止走同一管线
    val postponeSnacks = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.postponeEvents.collect { p ->
            val result = postponeSnacks.showSnackbar(
                message = context.getString(
                    R.string.snack_postponed,
                    Format.absolute(context, p.newDeadlineMillis),
                ),
                actionLabel = context.getString(R.string.btn_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoPostpone(p.rowId)
        }
    }

    val filterSwipe = remember { FilterSwipeArea() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // 首页与完成统计叠放：统计页从右侧平移推入、向右滑出，首页保持在场（滚动位置与状态都不丢）
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = if (showStatistics || captureSettingsOpen) Modifier
        else filterSwipe.detect(state.filter, rtl, viewModel::setFilter),
        snackbarHost = { SnackbarHost(postponeSnacks) },
        // 画布色铺底：磨砂层取不到像素时也只会看到画布色，不会露出主题底色
        containerColor = homeListCanvasColor(),
        // 头部改为悬浮磨砂层（见下方 FrostedHeader），顶部不再占位；底部与横向仍避让系统栏
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
        ),
        floatingActionButton = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    NewDdlButton(onClick = { onEdit(null) })
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val margins = if (showStatistics || captureSettingsOpen) Modifier
            else Modifier.filterSwipeMargins(LocalDensity.current)
            Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight().then(margins)) {
            val density = LocalDensity.current
            val contentLayer = rememberGraphicsLayer()
            val statusBarPx = WindowInsets.statusBars.getTop(density)
            var headerPx by rememberSaveable(density.density, density.fontScale, statusBarPx) {
                mutableIntStateOf(statusBarPx + with(density) { 56.dp.roundToPx() })
            }
            val headerHeight = with(density) { headerPx.toDp() }
            var filterHeaderPx by rememberSaveable(density.density, density.fontScale) {
                mutableIntStateOf(with(density) { 40.dp.roundToPx() })
            }
            val filterHeaderHeight = with(density) { filterHeaderPx.toDp() }
            // 列表整页水平平移：跟着页签顺序决定方向（往右切从右推入，往左切从左推入）。
            // 两页同时在场、都是不透明纸面，滑到中途首尾相接——不重影、不闪空。
            // 每个档位各留一个 LazyListState：切档、进出设置页都保住滚动位置
            // （rememberSaveable + 下面的 Saver：主页被设置页顶掉后回来不会跳回顶部、页签不会重播一遍）
            val listStates = rememberSaveable(saver = ListStatesSaver) {
                DdlFilter.entries.associateWith { LazyListState() }
            }
            // 印章「已盖」记录也按档位提到页面外：整页平移会重建页面组合，
            // 不提出去的话每次切换印章都会重新盖一遍。
            val stampedByFilter = remember { mutableStateMapOf<DdlFilter, Int>() }
            // 页签切换期间逐帧唤醒头部磨砂层（水平滑动不改变列表滚动状态）
            var frameTick by remember { mutableIntStateOf(0) }
            LaunchedEffect(state.filter) {
                val start = withFrameMillis { it }
                while (withFrameMillis { it } - start < SlideMs + 150) frameTick++
            }
            Box(
                Modifier.fillMaxSize().clipToBounds().drawWithContent {
                    // 录制列表内容与悬浮头部块，磨砂层从这里取像素重绘
                    contentLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(contentLayer)
                },
            ) {
            Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.filter,
                modifier = Modifier.fillMaxSize().clipToBounds(),
                transitionSpec = {
                    val forward = if (rtl) targetState.ordinal < initialState.ordinal
                    else targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (
                        slideInHorizontally(tween(SlideMs, easing = SlideEase)) { full -> dir * full } togetherWith
                            slideOutHorizontally(tween(SlideMs, easing = SlideEase)) { full -> -dir * full }
                        )
                },
                label = "filterSlide",
            ) { pageFilter ->
                // 本页只取自己这一档的行；新旧两页各自算各自的，互不串
                val pageRows = remember(state.rows, pageFilter) {
                    state.rows.filter { pageFilter.accepts(it) }
                }
                // 墓碑槽按组归位（与 DdlGrouper.groupOf 同规则）；不属于本页的槽静默（窗口仍由 gc 清）
                val pageTombs = remember(state.tombstones, pageFilter) {
                    state.tombstones.filter { pageFilter.accepts(it.row) }
                }
                val grouped = remember(pageRows, now) {
                    DdlGrouper.group(pageRows, now, zone)
                }
                val tombsByGroup = remember(pageTombs, now) {
                    pageTombs.groupBy { DdlGrouper.groupOf(it.row, now, zone) }
                }
                val pageList = listStates.getValue(pageFilter)
                val empty = pageRows.isEmpty() && pageTombs.isEmpty()
                LazyColumn(
                    Modifier.fillMaxSize().background(homeListCanvasColor()),
                    state = pageList,
                    contentPadding = PaddingValues(start = CardMargin, end = CardMargin, top = headerHeight, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = FilterHeaderSpaceKey) {
                        Spacer(Modifier.height(filterHeaderHeight))
                    }
                    if (empty) {
                        item(key = "empty") {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (pageFilter == DdlFilter.ALL) {
                                        stringResource(R.string.empty_all)
                                    } else {
                                        stringResource(R.string.empty_filtered)
                                    },
                                    fontFamily = SerifFont,
                                    fontSize = 19.sp,
                                    lineHeight = 30.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(14.dp))
                                Box(
                                    Modifier
                                        .width(30.dp)
                                        .height(1.dp)
                                        .background(Clay),
                                )
                            }
                        }
                    } else {
                        // 首个分组头贴着页签块（2dp），其余分组头与上一组拉开距离（12dp）
                        val firstGroup = groupOrder.firstOrNull { g ->
                            grouped[g].orEmpty().isNotEmpty() || tombsByGroup[g].orEmpty().isNotEmpty()
                        }
                        groupOrder.forEach { group ->
                            val rows = grouped[group].orEmpty()
                            val tombs = tombsByGroup[group].orEmpty()
                            if (rows.isEmpty() && tombs.isEmpty()) return@forEach
                            item(key = "header_$group") {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable(enabled = group == DdlGroup.DONE) {
                                            doneExpanded = !doneExpanded
                                        }
                                        .padding(
                                            top = if (group == firstGroup) 2.dp else 12.dp,
                                            bottom = 6.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (group == DdlGroup.OVERDUE) {
                                        OverdueSeal(
                                            count = rows.size,
                                            stampedSize = stampedByFilter[pageFilter] ?: -1,
                                            onStamped = { stampedByFilter[pageFilter] = it },
                                        )
                                    } else {
                                        Text(
                                            text = groupName(group),
                                            fontFamily = SansFont,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 1.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${rows.size}",
                                            fontFamily = SansFont,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (group == DdlGroup.DONE) {
                                        Text(
                                            text = if (doneExpanded) "▾" else "▸",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                }
                            }
                            if (group == DdlGroup.DONE && !doneExpanded) return@forEach
                            // 组内展示序 = 真行 + 墓碑槽（按截止时刻回插原位）
                            val display = mergeTombs(rows, tombs)
                            items(display, key = { item ->
                                when (item) {
                                    is ListItem.RowV -> item.row.id
                                    is ListItem.TombV -> -(item.tomb.row.id + 1L)
                                }
                            }, contentType = { item ->
                                when (item) {
                                    is ListItem.RowV -> "row"
                                    is ListItem.TombV -> "tomb"
                                }
                            }) { item ->
                                when (item) {
                                    is ListItem.RowV -> SwipeRow(
                                        row = item.row,
                                        nowMillis = now,
                                        overdue = group == DdlGroup.OVERDUE,
                                        onPostpone = { target ->
                                            if (target == null) onEdit(item.row)
                                            else viewModel.postpone(item.row.id, target)
                                        },
                                        shape = listItemShape(display, display.indexOf(item)),
                                        onClick = { onEdit(item.row) },
                                        onDelete = { viewModel.delete(item.row) },
                                        onToggleDone = { viewModel.toggleDone(item.row) },
                                        modifier = Modifier.animateItem().then(filterSwipe.exclude),
                                    )
                                    is ListItem.TombV -> TombCard(
                                        tomb = item.tomb,
                                        nowMillis = now,
                                        onUndo = { viewModel.undoTombstone(item.tomb.row.id) },
                                        modifier = Modifier.animateItem().then(filterSwipe.exclude),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
                    // 页签和卡片一起录入磨砂取样层，且在横向切档时只保留这一个实例。
                    val activeList = listStates.getValue(state.filter)
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .offset {
                                val layout = activeList.layoutInfo
                                val anchor = layout.visibleItemsInfo.firstOrNull { it.key == FilterHeaderSpaceKey }
                                IntOffset(
                                    0,
                                    filterHeaderTop(
                                        topPaddingPx = if (anchor == null) headerPx else layout.beforeContentPadding,
                                        blockHeightPx = filterHeaderPx,
                                        anchorOffsetPx = anchor?.offset,
                                        firstVisibleItemIndex = activeList.firstVisibleItemIndex,
                                        firstVisibleItemScrollOffset = activeList.firstVisibleItemScrollOffset,
                                    ),
                                )
                            }
                            .onSizeChanged { filterHeaderPx = it.height }
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // 精确闹钟引导（Android 12+ 未授权）
                        if (!exactOk) {
                            Notice(
                                text = stringResource(R.string.banner_exact_alarm),
                                onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                    )
                                },
                            )
                        }
                        // 通知权限被拒绝提示（Android 13+）
                        if (notifDenied) {
                            Notice(
                                text = stringResource(R.string.banner_notifications),
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    )
                                },
                            )
                        }
                        // 电池优化豁免引导（准点保障）：厂商省电策略会压后台闹钟，加白名单显著减小延迟
                        if (!batteryWhitelisted && !batteryCardDismissed) {
                            Notice(
                                text = stringResource(R.string.banner_battery),
                                onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                    )
                                },
                                trailing = {
                                    TextButton(onClick = { batteryCardDismissed = true }) {
                                        Text(
                                            stringResource(R.string.banner_not_now),
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )
                        }
                        // 筛选：印刷式的文字页签 + 墨线下划线，不用胶囊
                        FilterTabs(
                            selected = state.filter,
                            onSelect = { viewModel.setFilter(it) },
                        )
                    }
            }
            FrostedHeader(
                contentLayer = contentLayer,
                headerHeight = headerHeight,
                modifier = Modifier.align(Alignment.TopCenter),
                invalidate = {
                    frameTick
                    listStates.getValue(state.filter).layoutInfo
                    headerPx
                    filterHeaderPx
                    state.rows
                    state.tombstones
                },
            ) {
                Masthead(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().then(filterSwipe.exclude)
                        .onSizeChanged { headerPx = it.height },
                    statistics = { StatisticsEntry(onClick = { showStatistics = true }) },
                    actions = {
                        CaptureEntryCapsule(onClick = { captureSettingsOpen = true })
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = stringResource(R.string.menu_settings),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                    },
                )
            }
            }
        }
    }
    // 统计页：从右侧推入 / 向右滑出，节奏与页签的整页平移一致
    AnimatedVisibility(
        visible = showStatistics,
        enter = slideInHorizontally(tween(SlideMs, easing = SlideEase)) { it },
        exit = slideOutHorizontally(tween(SlideMs, easing = SlideEase)) { it },
    ) {
        DdlStatisticsScreen(
            viewModel = viewModel,
            onBack = { showStatistics = false },
        )
    }
    } // 首页与统计页的叠放容器

    CaptureSettingsSheet(
        open = captureSettingsOpen,
        onDismiss = { captureSettingsOpen = false },
    )
}

/**
 * 报头：宋体字标 + 一枚陶土句点，下面一条 1dp 细线。
 * 没有底栏阴影、没有大色块——像一页纸的页眉。
 */
@Composable
private fun Masthead(
    modifier: Modifier = Modifier,
    statistics: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.app_name),
                fontFamily = SerifFont,
                fontWeight = FontWeight.Medium,
                fontSize = 25.sp,
                lineHeight = 32.sp,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .padding(start = 5.dp, top = 3.dp)
                    .size(5.dp)
                    .background(Clay, CircleShape),
            )
            statistics()
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

/**
 * 完成统计入口：标题右侧的日历热力格图标，落在「DDL 清单」陶土句点之后。
 */
@Composable
private fun StatisticsEntry(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_statistics),
            contentDescription = stringResource(R.string.menu_statistics),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(25.dp),
        )
    }
}

/** 筛选：印刷目录式的文字页签，选中项在字下压一条墨线（不是胶囊）。
 *  墨线是一条会滑动的线：换档时从旧页签滑到新页签，长度随字宽伸缩，与列表平移同一节奏。 */
@Composable
private fun FilterTabs(selected: DdlFilter, onSelect: (DdlFilter) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    // 页签与容器都量在根坐标系里再相减，得到 Box 内的绘制坐标：
    // 不依赖 Row 的 padding/横向滚动在 boundsInParent 里的口径（两者口径不同线会偏）。
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val tabRects = remember { mutableStateMapOf<DdlFilter, Rect>() }
    val target = tabRects[selected]?.translate(-boxOrigin)
    val lineLeft = remember { Animatable(0f) }
    val lineWidth = remember { Animatable(0f) }
    var lineBottom by remember { mutableFloatStateOf(0f) }
    var placed by remember { mutableStateOf(false) }

    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        val l = target.left
        val w = target.width
        lineBottom = target.bottom
        if (!placed) {
            lineLeft.snapTo(l)
            lineWidth.snapTo(w)
            placed = true
        } else {
            launch {
                lineLeft.animateTo(l, tween(SlideMs, easing = SlideEase))
            }
            launch {
                lineWidth.animateTo(w, tween(SlideMs, easing = SlideEase))
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clipToBounds()
            .onGloballyPositioned { coords ->
                val o = coords.findRootCoordinates().localBoundingBoxOf(coords, clipBounds = false).topLeft
                if (boxOrigin != o) boxOrigin = o
            }
            .drawBehind {
                if (!placed) return@drawBehind
                val h = 1.5.dp.toPx()
                drawRect(
                    color = ink,
                    topLeft = Offset(lineLeft.value, lineBottom - h),
                    size = Size(lineWidth.value, h),
                )
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .horizontalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            DdlFilter.entries.forEach { f ->
                val on = f == selected
                Text(
                    text = when (f) {
                        DdlFilter.ALL -> stringResource(R.string.chip_all)
                        DdlFilter.ACTIVE -> stringResource(R.string.chip_active)
                        DdlFilter.DONE -> stringResource(R.string.chip_done)
                    },
                    fontFamily = SansFont,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = 0.4.sp,
                    color = if (on) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            // 只在真正变化时写状态：避免每次布局都触发重组
                            val r = coords.findRootCoordinates().localBoundingBoxOf(coords, clipBounds = false)
                            if (tabRects[f] != r) tabRects[f] = r
                        }
                        .selectable(
                            selected = on,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(f) },
                        )
                        .padding(top = 9.dp, bottom = 10.dp),
                )
            }
        }
    }
}

/** 系统权限提示：一个陶土小方点 + 一行赭红小字，克制、可点。 */
@Composable
private fun Notice(
    text: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(4.dp)
                .background(MaterialTheme.colorScheme.error, CircleShape),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            fontFamily = UiFont,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** 列表右下的墨色圆角新建按钮。 */
@Composable
private fun NewDdlButton(onClick: () -> Unit) {
    val desc = stringResource(R.string.add_ddl)
    Row(
        Modifier
            .semantics { contentDescription = desc }
            .clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.inverseSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_plus),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.fab_new),
            fontFamily = SansFont,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.inverseOnSurface,
        )
    }
}

@Composable
private fun SwipeRow(
    row: DdlRow,
    nowMillis: Long,
    overdue: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleDone: () -> Unit,
    onPostpone: (Long?) -> Unit,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    modifier: Modifier = Modifier,
) {
    // 手势自绘（R44 立骨架，R46 重做映射）：左划最多拖到恰好露出「删除」即停靠；悬停中
    // 右划标记完成；已完成条目右划则恢复为未完成。位移映射 = 工作区线性 1:1 跟手，越过 92dp/64dp
    // 边界才上橡皮筋（渐近 24dp 并硬夹），停靠位在数学上不可能再漂到阻尼渐近线；
    // 另设 10 秒看门狗：结算若丢失强制归位，杜绝「停在深水区」复现。
    val openPx = with(LocalDensity.current) { 92.dp.toPx() }
    val donePx = with(LocalDensity.current) { 64.dp.toPx() }
    val rubberPx = with(LocalDensity.current) { 24.dp.toPx() }   // 越界橡皮筋渐近上限
    val labelBias = with(LocalDensity.current) { 40.dp.toPx() } // 标签内收补偿（padding 24 + 半字宽 16）
    val revealBias = with(LocalDensity.current) { 50.dp.toPx() } // 揭出区补偿（padding 24 + 半内容宽 26：图标15+缝4+删除32）

    var raw by remember { mutableFloatStateOf(0f) }     // 线性等价行程（工作区内 = 视觉位移）
    var anchor by remember { mutableFloatStateOf(0f) }  // 松手落点：0 或 -openPx
    var dragging by remember { mutableStateOf(false) }
    var fromOpen by remember { mutableStateOf(false) }
    var dragStartRaw by remember { mutableFloatStateOf(0f) } // 本次手势起点的 raw

    // 位移映射：工作区（0..-openPx、0..+donePx）线性 1:1；越界才像拉橡皮筋（渐近上限），
    // 末端再 coerce 硬夹一道保险
    fun visualFor(r: Float): Float = when {
        r < -openPx -> -(openPx + rubberPx * (1f - exp((r + openPx) / rubberPx)))
        r > donePx -> donePx + rubberPx * (1f - exp(-(r - donePx) / rubberPx))
        else -> r
    }.coerceIn(-(openPx + rubberPx), donePx + rubberPx)

    fun settle() {
        dragging = false
        if (fromOpen) {
            // 划回来（R45）：从悬停向右累计行进 0.75×露出位即收拢——代价与划出对称，
            // 不再被阻尼曲线的深水区吞掉行程；收回途中永不触发「标为已完成」
            anchor = if (raw - dragStartRaw >= openPx * 0.75f) 0f else -openPx
        } else when {
            raw <= -openPx * 0.75f -> anchor = -openPx
            raw >= donePx -> { onToggleDone(); anchor = 0f }
            else -> anchor = 0f
        }
        raw = anchor
    }

    val visualState = animateFloatAsState(
        targetValue = if (dragging) visualFor(raw) else anchor,
        animationSpec = if (dragging) snap() else spring(),
        label = "swipeOffset",
    )

    val docked = !dragging && anchor <= -openPx * 0.95f
    val latestOnClick by rememberUpdatedState(onClick)
    // 悬停安全带：3.5 秒不点删除自动收回
    LaunchedEffect(docked) {
        if (docked) {
            delay(3_500)
            anchor = 0f
            raw = 0f
        }
    }
    // 看门狗（R46）：任何路径若让 dragging 悬而不决（结算丢失），10 秒强制归位，
    // 彻底杜绝「停靠位停在深水区」的病例；正常手势远短于此，永不触发
    LaunchedEffect(dragging) {
        if (dragging) {
            delay(10_000)
            if (dragging) settle()
        }
    }

    val errBg = MaterialTheme.colorScheme.errorContainer
    val onErr = MaterialTheme.colorScheme.onErrorContainer
    val doneBg = MaterialTheme.colorScheme.primaryContainer
    val onDone = MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier
            .fillMaxWidth()
            // 不在外层裁剪：卡片阴影要溢出到这一层之外才看得见。
            // 手势挂整行（R45）：从卡片或露出的底衬任意位置起划都能拖；松手必经 settle
            .pointerInput(row.id) {
                detectHorizontalDragGestures(
                    onDragStart = { _ ->
                        dragStartRaw = raw
                        dragging = true
                        fromOpen = anchor <= -openPx * 0.95f
                    },
                    onDragEnd = { settle() },
                    onDragCancel = { settle() },
                ) { change, dragAmount ->
                    change.consume()
                    raw += dragAmount
                }
            },
    ) {
        // 衬底：drawBehind 延迟读位移（拖动中零重组）；静置透明，右显「删除」红底、左显「完成」靛底
        // 外层不再裁剪，这里自己裁圆角，否则揭出的色块会露出直角。
        Box(
            Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(18.dp))
                .drawBehind {
                    when {
                        visualState.value <= -8f -> drawRect(errBg)
                        visualState.value >= donePx * 0.35f -> drawRect(doneBg)
                    }
                }
                // 未停靠时让底板退出触摸命中，禁用的 clickable 也会消费触摸。
                .then(if (docked) Modifier.clickable(onClick = onDelete) else Modifier),
        )
        // 揭出区「垃圾桶＋删除」（R47，I1 定款）：亮暗随主题 error/onError 自动适配
        val deleteLabel = stringResource(R.string.btn_delete)
        val swipeLabel = stringResource(
            if (swipeActionFor(row.isDone) == SwipeAction.RESTORE) {
                R.string.swipe_restore
            } else {
                R.string.swipe_done
            },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .graphicsLayer { alpha = ((-visualState.value) / (openPx * 0.6f)).coerceIn(0f, 1f) }
                // 居中补偿承 R46：CenterEnd 锚定右缘 + 半程位移会让内容心偏出中点，
                // 内收 revealBias 后恰落揭示区中点
                .offset { IntOffset((visualState.value * 0.5f + revealBias).roundToInt(), 0) }
                .padding(end = 24.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_del),
                contentDescription = null,
                tint = onErr,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = deleteLabel,
                color = onErr,
                fontFamily = UiFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = swipeLabel,
            color = onDone,
            fontFamily = UiFont,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { alpha = (visualState.value / donePx).coerceIn(0f, 1f) }
                // 同上（R46）：右向揭出区 64dp 更窄，半程+40dp 内收让「完成」字心落中点
                .offset { IntOffset((visualState.value * 0.5f - labelBias).roundToInt(), 0) }
                .padding(start = 20.dp),
        )
        Box(
            Modifier
                .offset { IntOffset(visualState.value.roundToInt(), 0) }
                // 点按跟随卡片，露出的底衬和卡内顺延控件各自接收点击。
                .pointerInput(row.id) {
                    detectTapGestures {
                        if (anchor <= -openPx * 0.95f) {
                            anchor = 0f
                            raw = 0f
                        } else latestOnClick()
                    }
                },
        ) {
            DdlItemCard(
                row = row,
                nowMillis = nowMillis,
                overdue = overdue,
                onPostpone = onPostpone,
                shape = shape,
            )
        }
    }
}

private fun listItemShape(items: List<ListItem>, index: Int): RoundedCornerShape {
    val first = index == 0
    val last = index == items.lastIndex
    val top = if (first) 18.dp else 6.dp
    val bottom = if (last) 18.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

private sealed interface ListItem {
    data class RowV(val row: DdlRow) : ListItem
    data class TombV(val tomb: Tombstone) : ListItem
}

private fun mergeTombs(rows: List<DdlRow>, tombs: List<Tombstone>): List<ListItem> {
    val out: MutableList<ListItem> = rows.map { ListItem.RowV(it) }.toMutableList()
    for (t in tombs.sortedBy { it.row.deadlineMillis }) {
        val idx = out.indexOfFirst {
            it is ListItem.RowV && it.row.deadlineMillis > t.row.deadlineMillis
        }
        out.add(if (idx < 0) out.size else idx, ListItem.TombV(t))
    }
    return out
}

/** CallChip ease-out（0.23, 1, 0.32, 1）：墓碑槽内滚入、按压等小动效统一用这条缓出曲线。 */
private val EaseOutChip = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** 墓碑槽（R48 重做成「实底呼叫条」定款，U2 虚线擦除框退役）：实底圆角小框 =
 *  「垃圾桶图标槽 + 已删名 + 秒表 + 撤销符」，倒计时本体改成进度读条——一条
 *  onSurfaceVariant 半透明洗色自左向右读满（等价 transform: scaleX、origin left），
 *  读满即窗口关闭、整槽被 GC 摘除（列表 animateItem 出场淡出）；点槽即以原 id 复活。
 *  滚入/按压走 240ms/160ms 缓出（blur 滚依赖 API 31+，位移+淡入已足型）。 */
@Composable
private fun TombCard(tomb: Tombstone, nowMillis: Long, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val initial = ((tomb.expiresAtMillis - nowMillis) / DdlListViewModel.WINDOW_MILLIS.toFloat())
        .coerceIn(0f, 1f)
    // 读条进度 = 已度过占比：首帧从当前钟面折算的百分位起步（0 → 1 自左向右线性读满），
    // 读满的瞬间 GC 恰好摘除，两相衔接；中途重组/滚回视口不重放（起点随时钟校正）
    val progress = remember(tomb.row.id) { Animatable((1f - initial).coerceIn(0f, 1f)) }
    LaunchedEffect(tomb.row.id) {
        if (initial > 0f) {
            progress.animateTo(
                1f,
                tween(
                    durationMillis = (initial * DdlListViewModel.WINDOW_MILLIS).toInt().coerceAtLeast(1),
                    easing = LinearEasing,
                ),
            )
        }
    }
    // 图标与撤销符滚入（glyph 'in' 定款）：自下 70% 归位 + 淡入，240ms 缓出
    val glyphIn = remember(tomb.row.id) { Animatable(if (initial > 0f) 0f else 1f) }
    LaunchedEffect(tomb.row.id) {
        if (initial > 0f) glyphIn.animateTo(1f, tween(240, easing = EaseOutChip))
    }
    // 按压微缩（data-pressed 定款）：0.97，160ms——全槽点击写在这层，微缩就是唯一的按压反馈
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(160, easing = EaseOutChip),
        label = "tombPress",
    )
    val remainSec = (((tomb.expiresAtMillis - nowMillis) + 999) / 1_000).toInt().coerceIn(0, 5)
    val ink = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(13.dp))
            // 一张麦色便条：比纸卡低一档的纸，1dp 细边，没有阴影
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(13.dp),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onUndo),
    ) {
        // 读秒条：陶土色一层薄墨自左向右读满，读满即被 GC 摘除
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val f = progress.value.coerceIn(0f, 1f)
                    if (f > 0.002f) {
                        drawRect(
                            Clay.copy(alpha = 0.16f),
                            size = Size(size.width * f, size.height),
                        )
                    }
                },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 15.dp, end = 16.dp, top = 13.dp, bottom = 13.dp),
        ) {
            Box(
                Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        alpha = glyphIn.value
                        translationY = (1f - glyphIn.value) * size.height * 0.7f
                    },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_del),
                    contentDescription = null,
                    tint = soft,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(R.string.tomb_deleted, tomb.row.title),
                fontSize = 12.sp,
                fontFamily = UiFont,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$remainSec″",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FigureFont,
                    fontSize = 10.5.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = soft,
            )
            Spacer(Modifier.width(12.dp))
            // 撤销是这里唯一的行动点：常驻下划线，像纸上被划出来的一句
            Text(
                text = stringResource(R.string.tomb_tap_undo),
                fontSize = 12.sp,
                fontFamily = UiFont,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.graphicsLayer {
                    alpha = glyphIn.value
                    translationY = (1f - glyphIn.value) * size.height * 0.7f
                },
            )
        }
    }
}

/** 逾期组头小印章：朱文阳刻（纸底红框红字），斜盖 3°；首次出现或新增逾期项时「盖章」落下。
 *  「已盖」记录由调用方按档位持有——整页平移会重建页面组合，状态留在页面里会每次重盖。 */
@Composable
private fun OverdueSeal(count: Int, stampedSize: Int, onStamped: (Int) -> Unit) {
    // press: 0 = 起手（略大更斜未蘸墨），1 = 盖定；spring 回弹让缩放/角度越过终点形成「回压」手感
    val press = remember { Animatable(1f) }
    // The stamped-size write must not restart its own entrance animation.
    LaunchedEffect(count) {
        if (count != stampedSize) {
            onStamped(count)
            press.snapTo(0f)
            press.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }
    val sealText = stringResource(R.string.seal_overdue)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = sealText,
            fontFamily = SansFont,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.graphicsLayer {
                val p = press.value
                scaleX = 1.55f - 0.55f * p
                scaleY = 1.55f - 0.55f * p
                rotationZ = -9f + 7f * p
                alpha = (p * 4f).coerceIn(0f, 1f)
            }
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.error,
                    shape = RoundedCornerShape(2.dp),
                )
                .padding(start = 8.dp, end = 7.dp, top = 3.5.dp, bottom = 3.5.dp),
        )
        Text(
            text = "$count",
            fontFamily = SansFont,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
