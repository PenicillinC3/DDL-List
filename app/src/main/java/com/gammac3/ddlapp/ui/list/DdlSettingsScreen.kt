package com.gammac3.ddlapp.ui.list

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gammac3.ddlapp.DdlApplication
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.data.DdlBackup
import com.gammac3.ddlapp.ui.theme.AppPrefs
import com.gammac3.ddlapp.ui.theme.FontMode
import com.gammac3.ddlapp.ui.theme.LocalThemeSweep
import com.gammac3.ddlapp.ui.theme.ThemeMode
import com.gammac3.ddlapp.ui.theme.PaperChevron
import com.gammac3.ddlapp.ui.theme.SansFont
import com.gammac3.ddlapp.ui.theme.homeListCanvasColor
import com.gammac3.ddlapp.ui.theme.homeListCardColor
import com.gammac3.ddlapp.ui.theme.paperCardColor
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页：单开一页，与首页之间整页水平平移（240ms，与筛选切换同一条缓动）。
 * 纸张版式与统计页一致：居中宋体标题 + 返回 + 1dp 细线；内容分组用纸卡 + 行间细线。
 */
@Composable
fun DdlSettingsScreen(
    viewModel: DdlListViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    // 复数计数（「N 条」/"N items"）：资源按系统语言出正确单复数
    val qty: (Int) -> String = { n -> context.resources.getQuantityString(R.plurals.items_plain, n, n) }

    // ---- 备份导入导出（SAF 选文件 → 追加/覆盖二级弹窗）----
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    var pendingImportCount by remember { mutableIntStateOf(0) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.exportJson()
                    val count = DdlBackup.fromJson(json).size
                    withContext(Dispatchers.IO) {
                        (context.contentResolver.openOutputStream(uri)
                            ?: error(context.getString(R.string.stream_open_failed)))
                            .use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                    toast(context.getString(R.string.toast_export_done, qty(count)))
                } catch (t: Throwable) {
                    toast(context.getString(R.string.toast_export_failed, t.message))
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        (context.contentResolver.openInputStream(uri)
                            ?: error(context.getString(R.string.stream_read_failed)))
                            .bufferedReader().use { it.readText() }
                    }
                    // 无效文件在此整体拒绝，弹窗根本不出
                    pendingImportCount = DdlBackup.fromJson(text).size
                    pendingImportText = text
                } catch (t: Throwable) {
                    toast(context.getString(R.string.toast_import_failed, t.message))
                }
            }
        }
    }
    if (pendingImportText != null) {
        val text = pendingImportText // 定格快照：确认回调里用
        AlertDialog(
            onDismissRequest = { pendingImportText = null },
            title = { Text(stringResource(R.string.dialog_import_title, qty(pendingImportCount)), fontFamily = SansFont) },
            text = { Text(stringResource(R.string.dialog_import_body), fontFamily = SansFont) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        if (text == null) return@TextButton
                        pendingImportText = null
                        scope.launch {
                            try {
                                val r = viewModel.importJson(text, replace = false)
                                ensureActive()
                                toast(
                                    if (r.skipped == 0) {
                                        context.getString(R.string.toast_import_done, qty(r.affected))
                                    } else {
                                        context.getString(
                                            R.string.toast_import_done_dupes,
                                            qty(r.affected), qty(r.skipped),
                                        )
                                    },
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Exception) {
                                toast(context.getString(R.string.toast_import_failed, t.message))
                            }
                        }
                    }) { Text(stringResource(R.string.btn_append), fontFamily = SansFont) }
                    TextButton(onClick = {
                        if (text == null) return@TextButton
                        pendingImportText = null
                        scope.launch {
                            try {
                                val r = viewModel.importJson(text, replace = true)
                                ensureActive()
                                toast(
                                    context.getString(
                                        R.string.toast_restore_done,
                                        qty(r.affected), qty(r.discarded),
                                    )
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Exception) {
                                toast(context.getString(R.string.toast_import_failed, t.message))
                            }
                        }
                    }) { Text(stringResource(R.string.btn_restore), color = MaterialTheme.colorScheme.error, fontFamily = SansFont) }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportText = null }) { Text(stringResource(R.string.btn_cancel), fontFamily = SansFont) }
            },
        )
    }

    // ---- 提醒权限状态：回前台按系统真源刷新（从系统设置返回即可看到变化）----
    var notifGranted by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var exactOk by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notifGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        exactOk = (context.applicationContext as DdlApplication)
            .container.scheduler.canScheduleExact()
        onPauseOrDispose { }
    }

    val versionName = remember {
        @Suppress("DEPRECATION")
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }

    val density = LocalDensity.current
    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val headerHeight = with(density) { statusTopPx.toDp() } + SettingsBarHeight
    Box(
        Modifier
            .fillMaxSize()
            .background(homeListCanvasColor())
            .navigationBarsPadding(),
    ) {
        val scrollState = rememberScrollState()
        val contentLayer = rememberGraphicsLayer()
        Column(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    // 录制滚动中的整页内容，顶栏磨砂层从这里取像素重绘
                    contentLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(contentLayer)
                }
                .verticalScroll(scrollState)
                .padding(top = headerHeight)
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
        ) {
            // ═════ 数据 ═════
            SectionTitle(stringResource(R.string.settings_section_data), first = true)
            SettingsGroup {
                SettingsRow(
                    first = true,
                    last = false,
                    title = stringResource(R.string.menu_export_json),
                    icon = R.drawable.ic_export,
                    onClick = {
                        exportLauncher.launch(
                            context.getString(R.string.export_file_prefix) + LocalDate.now() + ".json",
                        )
                    },
                )
                SettingsRow(
                    first = false,
                    last = true,
                    title = stringResource(R.string.menu_import_json),
                    icon = R.drawable.ic_import,
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                        )
                    },
                )
            }

            // ═════ 提醒 ═════
            SectionTitle(stringResource(R.string.settings_section_reminder))
            SettingsGroup {
                SettingsRow(
                    first = true,
                    last = false,
                    title = stringResource(R.string.settings_notifications),
                    icon = R.drawable.ic_bell,
                    status = stringResource(
                        if (notifGranted) R.string.settings_status_on else R.string.settings_status_off,
                    ),
                    statusGood = notifGranted,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        )
                    },
                )
                SettingsRow(
                    first = false,
                    last = true,
                    title = stringResource(R.string.settings_exact_alarm),
                    icon = R.drawable.ic_bell_active,
                    status = stringResource(
                        if (exactOk) R.string.settings_status_on else R.string.settings_status_off,
                    ),
                    statusGood = exactOk,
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

            // ═════ 外观 ═════
            SectionTitle(stringResource(R.string.settings_section_appearance))
            SettingsGroup {
                SettingsItem(first = true, last = false) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = SettingsRowHeight).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_theme_half),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.settings_dark_mode),
                                fontFamily = SansFont,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                darkModeSubtitle(),
                                fontFamily = SansFont,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        DarkModeSegmented()
                    }
                }
                FontStyleRow(first = false, last = true)
            }

            // ═════ 关于 ═════
            SectionTitle(stringResource(R.string.settings_section_about))
            SettingsGroup {
                StaticRow(
                    first = true,
                    last = false,
                    title = stringResource(R.string.settings_version),
                    value = versionName,
                    icon = R.drawable.ic_info,
                )
                StaticRow(
                    first = false,
                    last = false,
                    title = stringResource(R.string.settings_repo),
                    value = stringResource(R.string.settings_repo_value),
                    icon = R.drawable.ic_store,
                )
                StaticRow(
                    first = false,
                    last = true,
                    title = stringResource(R.string.settings_license),
                    value = stringResource(R.string.settings_license_value),
                    icon = R.drawable.ic_license,
                )
            }
        }
        FrostedHeader(
            modifier = Modifier.align(Alignment.TopCenter),
            contentLayer = contentLayer,
            headerHeight = headerHeight,
            invalidate = { scrollState.value },
        ) {
            SettingsTopBar(onBack = onBack)
        }
    }
}

/** 顶栏条高（不含状态栏）：6+4 垂直留白 + 48 触控高度。 */
private val SettingsBarHeight = 58.dp

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Text(
                    "‹",
                    fontSize = 30.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Text(
                stringResource(R.string.settings_title),
                modifier = Modifier.align(Alignment.Center),
                fontFamily = SansFont,
                fontSize = 20.sp,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 分组标题：与列表分组头同一套语汇（字距拉开的章节标签）。
 *  首组贴着顶栏（4dp），其余组之间保持 18dp 的呼吸。 */
@Composable
private fun SectionTitle(text: String, first: Boolean = false) {
    Text(
        text = text,
        fontFamily = SansFont,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = if (first) 4.dp else 18.dp, bottom = 8.dp),
    )
}

/** 设置分组：同组选项之间留 4dp 缝（首页列表是 6dp，设置项更紧凑）。 */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** 组内首尾 18dp、相接边角 6dp（与首页卡片同一规则）。 */
private fun settingsItemShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val top = if (first) 18.dp else 6.dp
    val bottom = if (last) 18.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** 单行纸卡：白纸、无投影；点击涟漪按卡片圆角裁剪（修复矩形涟漪）。 */
@Composable
private fun SettingsItem(
    first: Boolean,
    last: Boolean,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(settingsItemShape(first, last))
            .background(homeListCardColor())
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        content()
    }
}

/** 双行设置行：标题 + 说明，右侧 chevron，整行可点。 */
@Composable
private fun SettingsRow(
    first: Boolean,
    last: Boolean,
    title: String,
    status: String? = null,
    statusGood: Boolean = true,
    @DrawableRes icon: Int? = null,
    onClick: () -> Unit,
) {
    SettingsItem(first = first, last = last, onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = SettingsRowHeight)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                title,
                fontFamily = SansFont,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (status != null) {
                Text(
                    status,
                    fontFamily = SansFont,
                    fontSize = 12.5.sp,
                    color = if (statusGood) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                )
            }
            Chevron()
        }
    }
}

/** 静态行：只读信息，右侧是值而非 chevron。 */
@Composable
private fun StaticRow(
    first: Boolean,
    last: Boolean,
    title: String,
    value: String,
    @DrawableRes icon: Int? = null,
) {
    SettingsItem(first = first, last = last) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = SettingsRowHeight)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                title,
                fontFamily = SansFont,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                value,
                fontFamily = SansFont,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 行尾箭头：路径绘制，盒内居中，不依赖字体度量。 */
@Composable
private fun Chevron() {
    PaperChevron(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        size = 16.dp,
    )
}

// ---------------------------------------------------------------------------
// 外观：深色模式三档（图标分段）+ 字体两档（文字分段）+ 字样
// ---------------------------------------------------------------------------

/** 深色模式副标题：跟随系统 / 始终浅色 / 始终深色。 */
@Composable
private fun darkModeSubtitle(): String {
    val mode by AppPrefs.themeMode.collectAsState()
    return stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.settings_dark_sub_system
            ThemeMode.LIGHT -> R.string.settings_dark_sub_light
            ThemeMode.DARK -> R.string.settings_dark_sub_dark
        }
    )
}

@Composable
private fun fontModeLabel(): String {
    val mode by AppPrefs.fontMode.collectAsState()
    return stringResource(
        if (mode == FontMode.SERIF) R.string.settings_font_default
        else R.string.settings_font_system
    )
}

/** 设置行统一高度：单行/双行/带分段控件的行都占同一高度，列表呈等距网格。 */
private val SettingsRowHeight = 48.dp

private val SegTrackShape = RoundedCornerShape(12.dp)
private val SegThumbShape = RoundedCornerShape(9.dp)
private val SegItemW = 34.dp
private val SegItemH = 31.dp
private val SegGap = 1.dp
private val SegPad = 3.dp

/** 三段图标与选中块共用同一主题状态，连点时也立即落在当前选项。 */
@Composable
private fun DarkModeSegmented() {
    val current by AppPrefs.themeMode.collectAsState()
    val requestTheme = LocalThemeSweep.current
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    val idx = modes.indexOf(current).coerceAtLeast(0)
    val offset = (SegItemW + SegGap) * idx
    Box(
        Modifier
            .clip(SegTrackShape)
            .background(homeListCanvasColor())
            .padding(SegPad),
    ) {
        // 指示块在下，图标在上
        Box(
            Modifier
                .offset(x = offset)
                .size(SegItemW, SegItemH)
                .clip(SegThumbShape)
                .background(paperCardColor())
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SegThumbShape),
        )
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(SegGap)) {
            modes.forEach { mode ->
                val on = mode == current
                val icon = when (mode) {
                    ThemeMode.SYSTEM -> R.drawable.ic_theme_phone
                    ThemeMode.LIGHT -> R.drawable.ic_theme_sun
                    ThemeMode.DARK -> R.drawable.ic_theme_moon
                }
                val label = stringResource(
                    when (mode) {
                        ThemeMode.SYSTEM -> R.string.settings_theme_system
                        ThemeMode.LIGHT -> R.string.settings_theme_light
                        ThemeMode.DARK -> R.string.settings_theme_dark
                    }
                )
                ThemeOption(label, selected = on, onSelect = { origin ->
                    if (requestTheme != null && origin != null) requestTheme(mode, origin)
                    else AppPrefs.setThemeMode(mode)
                }) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = if (on) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/** Pointer taps use their own local coordinates. Keyboard and TalkBack use the option center. */
@Composable
private fun ThemeOption(
    label: String,
    selected: Boolean,
    onSelect: (Offset?) -> Unit,
    content: @Composable () -> Unit,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestSelect by rememberUpdatedState(onSelect)
    val select: (Offset?) -> Unit = { point ->
        val layout = coordinates?.takeIf { it.isAttached }
        latestSelect(layout?.localToRoot(point ?: Offset(layout.size.width / 2f, layout.size.height / 2f)))
    }
    Box(
        Modifier
            .size(SegItemW, SegItemH)
            .clip(SegThumbShape)
            .onGloballyPositioned { coordinates = it }
            .pointerInput(Unit) { detectTapGestures(onTap = select) }
            .semantics {
                contentDescription = label
                role = Role.RadioButton
                this.selected = selected
                onClick { select(null); true }
            }
            .onKeyEvent {
                when (it.key) {
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar -> {
                        if (it.type == KeyEventType.KeyUp) select(null)
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 字体样式行：Tt 图标 + 当前档位，整行可点；点开浮层菜单二选一（默认 / 系统）。 */
@Composable
private fun FontStyleRow(first: Boolean, last: Boolean) {
    val current by AppPrefs.fontMode.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        SettingsItem(first = first, last = last, onClick = { open = true }) {
            // 与其它设置行同一套行高与内边距：高度取 48dp 下限、无额外纵向内边距，
            // 两张卡的高度与文字位置才对齐（此前的 12dp 纵向内边距让它高出约 11dp）。
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SettingsRowHeight)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_font),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_font_style),
                        fontFamily = SansFont,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        fontModeLabel(),
                        fontFamily = SansFont,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        val accent = MaterialTheme.colorScheme.primary
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = paperCardColor(),
        ) {
            FontMenuItem(
                label = stringResource(R.string.settings_font_default),
                selected = current == FontMode.SERIF,
                onClick = {
                    AppPrefs.setFontMode(FontMode.SERIF)
                    open = false
                },
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_font_app),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                },
            )
            FontMenuItem(
                label = stringResource(R.string.settings_font_system),
                selected = current == FontMode.SANS,
                onClick = {
                    AppPrefs.setFontMode(FontMode.SANS)
                    open = false
                },
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_theme_phone),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                },
            )
        }
    }
}

/** 字体菜单项：图标 + 名称，选中项染主色并在行尾打勾。 */
@Composable
private fun FontMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    DropdownMenuItem(
        onClick = onClick,
        modifier = Modifier.width(220.dp),
        leadingIcon = leading,
        text = {
            Text(
                label,
                fontFamily = SansFont,
                fontSize = 15.sp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            )
        },
        trailingIcon = {
            if (selected) {
                Text("✓", fontSize = 16.sp, color = accent)
            }
        },
    )
}


