package com.gammac3.ddlapp.ui.list

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gammac3.ddlapp.DdlApplication
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.data.DdlBackup
import com.gammac3.ddlapp.ui.SlideEase
import com.gammac3.ddlapp.ui.SlideMs
import com.gammac3.ddlapp.ui.theme.AppPrefs
import com.gammac3.ddlapp.ui.theme.FontMode
import com.gammac3.ddlapp.ui.theme.LocalThemeSweep
import com.gammac3.ddlapp.ui.theme.SerifFont
import com.gammac3.ddlapp.ui.theme.ThemeMode
import com.gammac3.ddlapp.ui.theme.UiFont
import com.gammac3.ddlapp.ui.theme.paperCardColor
import com.gammac3.ddlapp.ui.theme.paperCardShadow
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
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
            title = { Text(stringResource(R.string.dialog_import_title, qty(pendingImportCount))) },
            text = { Text(stringResource(R.string.dialog_import_body)) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        if (text == null) return@TextButton
                        pendingImportText = null
                        scope.launch {
                            try {
                                val r = viewModel.importJson(text, replace = false)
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
                            } catch (t: Throwable) {
                                toast(context.getString(R.string.toast_import_failed, t.message))
                            }
                        }
                    }) { Text(stringResource(R.string.btn_append)) }
                    TextButton(onClick = {
                        if (text == null) return@TextButton
                        pendingImportText = null
                        scope.launch {
                            try {
                                val r = viewModel.importJson(text, replace = true)
                                toast(
                                    context.getString(
                                        R.string.toast_restore_done,
                                        qty(r.affected), qty(r.discarded),
                                    )
                                )
                            } catch (t: Throwable) {
                                toast(context.getString(R.string.toast_import_failed, t.message))
                            }
                        }
                    }) { Text(stringResource(R.string.btn_restore), color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportText = null }) { Text(stringResource(R.string.btn_cancel)) }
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

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(onBack = onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
        ) {
            // ═════ 数据 ═════
            SectionTitle(stringResource(R.string.settings_section_data))
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.menu_export_json),
                    sub = stringResource(R.string.settings_export_sub),
                    onClick = {
                        exportLauncher.launch(
                            context.getString(R.string.export_file_prefix) + LocalDate.now() + ".json",
                        )
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    title = stringResource(R.string.menu_import_json),
                    sub = stringResource(R.string.settings_import_sub),
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                        )
                    },
                )
            }

            // ═════ 提醒 ═════
            SectionTitle(stringResource(R.string.settings_section_reminder))
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.settings_notifications),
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
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    title = stringResource(R.string.settings_exact_alarm),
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
            SettingsCard {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.settings_dark_mode),
                            fontFamily = UiFont,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            darkModeSubtitle(),
                            fontFamily = UiFont,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    DarkModeSegmented()
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp)) {
                    Text(
                        stringResource(R.string.settings_font),
                        fontFamily = UiFont,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        fontModeSubtitle(),
                        fontFamily = UiFont,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    FontSegmented()
                    Spacer(Modifier.height(10.dp))
                    FontSample()
                }
            }

            // ═════ 关于 ═════
            SectionTitle(stringResource(R.string.settings_section_about))
            SettingsCard {
                StaticRow(
                    title = stringResource(R.string.settings_version),
                    value = versionName,
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                StaticRow(
                    title = stringResource(R.string.settings_license),
                    value = stringResource(R.string.settings_license_value),
                )
            }
        }
    }
}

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
                fontFamily = SerifFont,
                fontSize = 20.sp,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/** 分组标题：与列表分组头同一套语汇（字距拉开的章节标签）。 */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontFamily = UiFont,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

/** 分组纸卡：亮一档纸面 + 四边轻阴影，内容自带行距。 */
@Composable
private fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .paperCardShadow()
            .clip(shape)
            .background(paperCardColor())
            .padding(horizontal = 16.dp),
        content = content,
    )
}

/** 双行设置行：标题 + 说明，右侧 chevron，整行可点。 */
@Composable
private fun SettingsRow(
    title: String,
    sub: String? = null,
    status: String? = null,
    statusGood: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontFamily = UiFont,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (sub != null) {
                Text(
                    sub,
                    fontFamily = UiFont,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (status != null) {
            Text(
                status,
                fontFamily = UiFont,
                fontSize = 12.5.sp,
                color = if (statusGood) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
            )
        }
        Chevron()
    }
}

/** 静态行：只读信息，右侧是值而非 chevron。 */
@Composable
private fun StaticRow(title: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            title,
            fontFamily = UiFont,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            fontFamily = UiFont,
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Chevron() {
    Text(
        "›",
        fontSize = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun fontModeSubtitle(): String {
    val mode by AppPrefs.fontMode.collectAsState()
    return stringResource(
        if (mode == FontMode.SERIF) R.string.settings_font_sub_serif
        else R.string.settings_font_sub_sans
    )
}

private val SegTrackShape = RoundedCornerShape(12.dp)
private val SegThumbShape = RoundedCornerShape(9.dp)
private val SegItemW = 34.dp
private val SegItemH = 31.dp
private val SegGap = 1.dp
private val SegPad = 3.dp

/** 三段图标切换：手机（跟随系统）/ 太阳（浅色）/ 月亮（深色），选中块整块滑动。 */
@Composable
private fun DarkModeSegmented() {
    val current by AppPrefs.themeMode.collectAsState()
    val requestTheme = LocalThemeSweep.current
    val density = LocalDensity.current
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    val idx = modes.indexOf(current).coerceAtLeast(0)
    val offset by animateDpAsState(
        targetValue = (SegItemW + SegGap) * idx,
        animationSpec = tween(SlideMs, easing = SlideEase),
        label = "darkThumb",
    )
    Box(
        Modifier
            .clip(SegTrackShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
        Row(horizontalArrangement = Arrangement.spacedBy(SegGap)) {
            modes.forEachIndexed { i, mode ->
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
                val originInRoot = with(density) {
                    Offset(
                        x = (SegPad + (SegItemW + SegGap) * i + SegItemW / 2).toPx(),
                        y = (SegPad + SegItemH / 2).toPx(),
                    )
                }
                Box(
                    Modifier
                        .size(SegItemW, SegItemH)
                        .clip(SegThumbShape)
                        .clickable {
                            if (requestTheme != null) requestTheme(mode, originInRoot)
                            else AppPrefs.setThemeMode(mode)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = label,
                        tint = if (on) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/** 两档文字切换：宋体 / 黑体，选中块整块滑动（胶囊轨道）。 */
@Composable
private fun FontSegmented() {
    val current by AppPrefs.fontMode.collectAsState()
    val modes = listOf(FontMode.SERIF, FontMode.SANS)
    val idx = modes.indexOf(current).coerceAtLeast(0)
    val pad = 3.dp
    val gap = 2.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val thumbW = (maxWidth - pad * 2 - gap) / 2
        val offset by animateDpAsState(
            targetValue = (thumbW + gap) * idx,
            animationSpec = tween(SlideMs, easing = SlideEase),
            label = "fontThumb",
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(pad),
        ) {
            Box(
                Modifier
                    .offset(x = offset)
                    .width(thumbW)
                    .height(SegItemH)
                    .clip(CircleShape)
                    .background(paperCardColor())
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                modes.forEach { mode ->
                    val on = mode == current
                    Box(
                        Modifier
                            .weight(1f)
                            .height(SegItemH)
                            .clip(CircleShape)
                            .clickable { AppPrefs.setFontMode(mode) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(
                                if (mode == FontMode.SERIF) R.string.settings_font_serif
                                else R.string.settings_font_sans
                            ),
                            fontFamily = UiFont,
                            fontSize = 12.5.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 字样：虚线细边的纸片，直接显示当前字体的样子。 */
@Composable
private fun FontSample() {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = outline,
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                        ),
                    ),
                )
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            stringResource(R.string.settings_font_sample),
            fontFamily = SerifFont,
            fontSize = 17.sp,
            lineHeight = 26.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(R.string.settings_font_sample_note),
            fontFamily = UiFont,
            fontSize = 10.5.sp,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
