package com.gammac3.ddlapp.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.ui.SlideEase
import com.gammac3.ddlapp.ui.SlideMs
import com.gammac3.ddlapp.logic.DdlStatistics
import com.gammac3.ddlapp.logic.DdlStatisticsSummary
import com.gammac3.ddlapp.ui.theme.Clay
import com.gammac3.ddlapp.ui.theme.FigureFont
import com.gammac3.ddlapp.ui.theme.SansFont
import com.gammac3.ddlapp.ui.theme.paperCardColor
import com.gammac3.ddlapp.ui.theme.paperCardShadow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** 统计页的三档时间范围：本周 / 本月 / 本年。 */
private enum class StatsPeriod(val labelRes: Int) {
    WEEK(R.string.statistics_tab_week),
    MONTH(R.string.statistics_tab_month),
    YEAR(R.string.statistics_tab_year),
}

@Composable
fun DdlStatisticsScreen(viewModel: DdlListViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val events by viewModel.completionEvents.collectAsState()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val stats = remember(events, today) {
        DdlStatistics.calculate(events.map { it.completedAt }, today, zone)
    }
    var periodIndex by rememberSaveable { mutableIntStateOf(0) }
    val period = StatsPeriod.entries[periodIndex]

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { StatisticsTopBar(onBack) },
    ) { padding ->
        // 横向留白不放在外层：页签自己缩进 20dp，动画视口占满整宽，
        // 页内再留 20dp 内容边 + 10dp 阴影边——这样整页平移的裁剪不会削掉卡片投影。
        // 左右滑动切档：本年热力图自带横向滚动，落在它上面的拖动由子级先消费；
        // 其余区域一律判为切档——向左下一档、向右上一档，本周再向右退回首页。
        val latestOnBack by rememberUpdatedState(onBack)
        val switchThreshold = with(LocalDensity.current) { 56.dp.toPx() }
        var dragAccum by remember { mutableFloatStateOf(0f) }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .pointerInput(periodIndex) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            dragAccum += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            val total = dragAccum
                            dragAccum = 0f
                            when {
                                total <= -switchThreshold ->
                                    if (periodIndex < StatsPeriod.entries.lastIndex) periodIndex++
                                total >= switchThreshold ->
                                    if (periodIndex > 0) periodIndex-- else latestOnBack()
                            }
                        },
                        onDragCancel = { dragAccum = 0f },
                    )
                }
                .padding(top = 16.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PeriodTabs(
                selected = period,
                modifier = Modifier.padding(horizontal = 20.dp),
            ) { periodIndex = it.ordinal }

            // 与首页筛选同一套整页平移：方向随档位顺序，240ms 同一条缓动
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = period,
                modifier = Modifier.fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    val forward = if (rtl) targetState.ordinal < initialState.ordinal
                    else targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (
                        slideInHorizontally(tween(SlideMs, easing = SlideEase)) { full -> dir * full } togetherWith
                            slideOutHorizontally(tween(SlideMs, easing = SlideEase)) { full -> -dir * full }
                        )
                },
                label = "periodSlide",
            ) { pagePeriod ->
                val periodData = remember(pagePeriod, stats, today) { stats.forPeriod(pagePeriod, today) }
                Column(
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeroCard(period = pagePeriod, data = periodData)
                    when (pagePeriod) {
                        StatsPeriod.WEEK -> TrailCard(
                            title = stringResource(R.string.statistics_footprint),
                            subtitle = stringResource(R.string.statistics_footprint_week_sub),
                            values = periodData.days.map { it.second },
                            labels = periodData.days.map { weekdayNarrow(it.first.dayOfWeek) },
                        )
                        StatsPeriod.MONTH -> TrailCard(
                            title = stringResource(R.string.statistics_footprint),
                            subtitle = stringResource(
                                R.string.statistics_footprint_month_sub,
                                today.year,
                                today.monthValue,
                            ),
                            values = periodData.days.map { it.second },
                            labels = monthDayLabels(today.lengthOfMonth()),
                            sparseLabels = true,
                        )
                        StatsPeriod.YEAR -> CalendarCard(
                            days = stats.days,
                            year = today.year,
                            today = today,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 周期数据：某段时间的逐日完成数
// ---------------------------------------------------------------------------

private data class PeriodData(
    val total: Int,
    val activeDays: Int,
    val bestDay: Int,
    val elapsedDays: Int,
    val days: List<Pair<LocalDate, Int>>,
)

private fun DdlStatisticsSummary.forPeriod(period: StatsPeriod, today: LocalDate): PeriodData {
    val days: List<Pair<LocalDate, Int>> = when (period) {
        StatsPeriod.WEEK -> {
            val sunday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
            (0..6).map { offset ->
                val date = sunday.plusDays(offset.toLong())
                date to (allDays[date] ?: 0)
            }
        }
        StatsPeriod.MONTH -> (1..today.lengthOfMonth()).map { day ->
            val date = LocalDate.of(today.year, today.month, day)
            date to (allDays[date] ?: 0)
        }
        StatsPeriod.YEAR -> (1..today.lengthOfYear()).map { day ->
            val date = LocalDate.ofYearDay(today.year, day)
            date to (allDays[date] ?: 0)
        }
    }
    val total = when (period) {
        StatsPeriod.WEEK -> weekCount
        StatsPeriod.MONTH -> monthCount
        StatsPeriod.YEAR -> yearCount
    }
    val elapsedDays = when (period) {
        // 周日为一周第一天：周日算第 1 天，周六算第 7 天。
        StatsPeriod.WEEK -> today.dayOfWeek.value % 7 + 1
        StatsPeriod.MONTH -> today.dayOfMonth
        StatsPeriod.YEAR -> today.dayOfYear
    }
    return PeriodData(
        total = total,
        activeDays = days.count { it.second > 0 },
        bestDay = days.maxOfOrNull { it.second } ?: 0,
        elapsedDays = elapsedDays,
        days = days,
    )
}

private fun weekdayNarrow(day: DayOfWeek): String =
    day.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault())

/** 每 7 天一个刻度（1/8/15/22），末尾直接标月末，避免两位数挤在一起。 */
private fun monthDayLabels(length: Int): List<String> = (1..length).map { day ->
    when {
        day == 1 || day == 8 || day == 15 || day == 22 -> day.toString()
        day == length -> day.toString()
        else -> ""
    }
}

// ---------------------------------------------------------------------------
// 顶栏与分段控件
// ---------------------------------------------------------------------------

@Composable
private fun StatisticsTopBar(onBack: () -> Unit) {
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
                stringResource(R.string.statistics_title),
                modifier = Modifier.align(Alignment.Center),
                fontFamily = SansFont,
                fontSize = 20.sp,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 四档切换：不加外框，只把选中档做成压了亮纸与细边的胶囊。 */
@Composable
private fun PeriodTabs(
    selected: StatsPeriod,
    modifier: Modifier = Modifier,
    onSelect: (StatsPeriod) -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        StatsPeriod.entries.forEach { period ->
            val on = period == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .then(
                        if (on) Modifier.background(MaterialTheme.colorScheme.surface)
                        else Modifier
                    )
                    .clickable { onSelect(period) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(period.labelRes),
                    fontFamily = SansFont,
                    fontSize = 13.sp,
                    letterSpacing = 0.4.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 总览卡
// ---------------------------------------------------------------------------

@Composable
private fun HeroCard(period: StatsPeriod, data: PeriodData) {
    val label = when (period) {
        StatsPeriod.WEEK -> R.string.statistics_week
        StatsPeriod.MONTH -> R.string.statistics_month
        StatsPeriod.YEAR -> R.string.statistics_year
    }
    PaperCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Clay.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Clay),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(label),
                fontFamily = SansFont,
                fontSize = 13.sp,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                data.total.toString(),
                fontFamily = FigureFont,
                fontSize = 44.sp,
                lineHeight = 46.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.statistics_unit_item),
                fontFamily = SansFont,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            HeroMetric(
                value = data.activeDays.toString(),
                label = stringResource(R.string.statistics_active_days),
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            HeroMetric(
                value = data.bestDay.toString(),
                label = stringResource(R.string.statistics_best_day),
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            HeroMetric(
                value = if (data.elapsedDays <= 0) "0" else
                    String.format(Locale.getDefault(), "%.1f", data.total.toFloat() / data.elapsedDays),
                label = stringResource(R.string.statistics_daily_average),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricDivider() {
    Box(
        Modifier
            .padding(horizontal = 12.dp)
            .width(1.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun HeroMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Text(
            value,
            fontFamily = FigureFont,
            fontSize = 20.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontFamily = SansFont,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// 完成足迹（本周 / 本月柱状图）
// ---------------------------------------------------------------------------

@Composable
private fun TrailCard(
    title: String,
    subtitle: String,
    values: List<Int>,
    labels: List<String>,
    sparseLabels: Boolean = false,
) {
    PaperCard {
        CardHeader(title, subtitle)
        Spacer(Modifier.height(18.dp))
        val max = values.maxOrNull() ?: 0
        Row(
            Modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(if (sparseLabels) 2.dp else 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEach { value ->
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 全零时不画短桩：留 2dp 的空位只是撑住基线，避免被读成「有数据但很小」。
                    val barHeight = when {
                        max == 0 -> 2.dp
                        value == 0 -> 2.dp
                        else -> (108.dp * (value.toFloat() / max)).coerceAtLeast(4.dp)
                    }
                    val showBar = max > 0 && value > 0
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                            .background(
                                if (showBar) Clay
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            ),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (sparseLabels) 2.dp else 6.dp),
        ) {
            labels.forEach { label ->
                Box(
                    Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (label.isNotEmpty()) {
                        Text(
                            label,
                            // 单格只有约 10dp，两位数会被裁成一位；让文字按自身宽度居中溢出。
                            modifier = Modifier.wrapContentWidth(unbounded = true),
                            fontFamily = SansFont,
                            fontSize = if (sparseLabels) 8.sp else 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 完成日历（本年热力图）
// ---------------------------------------------------------------------------

@Composable
private fun CalendarCard(days: Map<LocalDate, Int>, year: Int, today: LocalDate) {
    val mostRecentActive = remember(days) {
        days.filterValues { it > 0 }.keys.maxOrNull() ?: today
    }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(mostRecentActive.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpochDay)
    val activeDays = days.count { it.value > 0 }
    PaperCard {
        CardHeader(
            title = stringResource(R.string.statistics_calendar),
            subtitle = stringResource(R.string.statistics_calendar_sub, year, activeDays),
        )
        Spacer(Modifier.height(16.dp))
        Heatmap(
            days = days,
            year = year,
            selected = selected,
            onSelect = { selectedEpochDay = it.toEpochDay() },
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val selectedCount = days[selected] ?: 0
            Text(
                text = if (selectedCount == 0) {
                    stringResource(R.string.statistics_selected_day_empty, formatDate(selected))
                } else {
                    stringResource(R.string.statistics_selected_day, formatDate(selected), selectedCount)
                },
                modifier = Modifier.weight(1f),
                fontFamily = SansFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.statistics_legend_less),
                fontFamily = SansFont,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            listOf(0, 1, 2, 3, 4).forEach { level ->
                Box(
                    Modifier
                        .padding(start = 2.dp)
                        .size(9.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(heatColor(level)),
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.statistics_legend_more),
                fontFamily = SansFont,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                stringResource(R.string.statistics_legend_scale),
                fontFamily = SansFont,
                fontSize = 10.sp,
                letterSpacing = 0.3.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun Heatmap(
    days: Map<LocalDate, Int>,
    year: Int,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val firstDay = LocalDate.of(year, 1, 1)
    // 每列以周日为起点，与「本周」柱状图口径一致（Sunday = 7，取模后为 0）。
    val gridStart = firstDay.minusDays((firstDay.dayOfWeek.value % 7).toLong())
    val weekCount = ((LocalDate.of(year, 12, 31).toEpochDay() - gridStart.toEpochDay()) / 7 + 1).toInt()
    val monthFormatter = remember {
        DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
    }
    val gap = 3.dp
    val cell = 11.dp
    // 初始值取极大，布局完成后自然钳到 maxValue：首次进入先看到最近几个月。
    val scroll = rememberScrollState(initial = Int.MAX_VALUE)

    Column {
        Row(Modifier.horizontalScroll(scroll)) {
            (1..12).forEach { month ->
                val monthStart = LocalDate.of(year, month, 1)
                val nextStart = if (month == 12) null else LocalDate.of(year, month + 1, 1)
                val startWeek = ((monthStart.toEpochDay() - gridStart.toEpochDay()) / 7).toInt()
                val endWeek = if (nextStart == null) weekCount
                else ((nextStart.toEpochDay() - gridStart.toEpochDay()) / 7).toInt()
                val span = (endWeek - startWeek).coerceAtLeast(1)
                Text(
                    text = monthStart.format(monthFormatter),
                    modifier = Modifier.width((cell + gap) * span.toFloat()),
                    fontFamily = SansFont,
                    fontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(weekCount) { week ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(7) { dayIndex ->
                        val date = gridStart.plusDays((week * 7 + dayIndex).toLong())
                        if (date.year == year) {
                            val count = days[date] ?: 0
                            val level = DdlStatistics.heatLevel(count)
                            val description = stringResource(
                                R.string.statistics_day_count,
                                date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                count,
                            )
                            val interaction = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .size(cell)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(heatColor(level))
                                    .then(
                                        if (date == selected) Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            RoundedCornerShape(2.dp),
                                        ) else Modifier
                                    )
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { onSelect(date) }
                                    .semantics { contentDescription = description },
                            )
                        } else {
                            Spacer(Modifier.size(cell))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun heatColor(level: Int): Color = when (level) {
    1 -> Clay.copy(alpha = 0.28f)
    2 -> Clay.copy(alpha = 0.52f)
    3 -> Clay
    4 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.surfaceVariant
}

// ---------------------------------------------------------------------------
// 共用纸卡
// ---------------------------------------------------------------------------

@Composable
private fun PaperCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .paperCardShadow()
            .clip(shape)
            .background(paperCardColor())
            .padding(18.dp),
        content = content,
    )
}

@Composable
private fun CardHeader(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontFamily = SansFont,
                fontSize = 18.sp,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                fontFamily = SansFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 三根小竖线：像页边的图表记号
        Row(
            Modifier.padding(start = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(6, 10, 14).forEach { h ->
                Box(
                    Modifier
                        .width(2.dp)
                        .height(h.dp)
                        .background(Clay.copy(alpha = 0.7f), RoundedCornerShape(1.dp)),
                )
            }
        }
    }
}

@Composable
private fun formatDate(date: LocalDate): String =
    date.format(
        DateTimeFormatter.ofPattern(
            stringResource(R.string.statistics_date_short),
            Locale.getDefault(),
        ),
    )
