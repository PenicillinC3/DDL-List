package com.gammac3.ddlapp.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.gammac3.ddlapp.data.DdlCompletion
import com.gammac3.ddlapp.logic.DdlStatistics
import com.gammac3.ddlapp.logic.DdlStatisticsSummary
import com.gammac3.ddlapp.ui.theme.Clay
import com.gammac3.ddlapp.ui.theme.FigureFont
import com.gammac3.ddlapp.ui.theme.SerifFont
import com.gammac3.ddlapp.ui.theme.UiFont
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** 统计页的四档时间范围：本周 / 本月 / 本年 / 累计。 */
private enum class StatsPeriod(val labelRes: Int) {
    WEEK(R.string.statistics_tab_week),
    MONTH(R.string.statistics_tab_month),
    YEAR(R.string.statistics_tab_year),
    ALL(R.string.statistics_tab_all),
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
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PeriodTabs(selected = period) { periodIndex = it.ordinal }

            val periodData = remember(period, stats, today) { stats.forPeriod(period, today) }
            HeroCard(period = period, data = periodData)

            when (period) {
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
                StatsPeriod.ALL -> PreferenceCard(stats.allDays)
            }

            RecentCard(events, zone)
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
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            (0..6).map { offset ->
                val date = monday.plusDays(offset.toLong())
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
        StatsPeriod.ALL -> allDays.entries.sortedBy { it.key }.map { it.key to it.value }
    }
    val total = when (period) {
        StatsPeriod.WEEK -> weekCount
        StatsPeriod.MONTH -> monthCount
        StatsPeriod.YEAR -> yearCount
        StatsPeriod.ALL -> allCount
    }
    val elapsedDays = when (period) {
        StatsPeriod.WEEK -> today.dayOfWeek.value
        StatsPeriod.MONTH -> today.dayOfMonth
        StatsPeriod.YEAR -> today.dayOfYear
        StatsPeriod.ALL -> {
            val first = allDays.keys.minOrNull()
            if (first == null) 1 else (today.toEpochDay() - first.toEpochDay() + 1).toInt().coerceAtLeast(1)
        }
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

/** 31 格只给 1/5/10/15/20/25/月末留字，避免挤成一团。 */
private fun monthDayLabels(length: Int): List<String> = (1..length).map { day ->
    when {
        day == 1 || day == 5 || day == 10 || day == 15 || day == 20 || day == 25 -> day.toString()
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

/** 印刷目录式的四档切换：细边围出一张纸，选中格压一层亮纸与墨线。 */
@Composable
private fun PeriodTabs(selected: StatsPeriod, onSelect: (StatsPeriod) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        StatsPeriod.entries.forEach { period ->
            val on = period == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .then(
                        if (on) Modifier
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(7.dp),
                            )
                        else Modifier
                    )
                    .clickable { onSelect(period) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(period.labelRes),
                    fontFamily = UiFont,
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
        StatsPeriod.ALL -> R.string.statistics_all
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
                fontFamily = UiFont,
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
                fontFamily = UiFont,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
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
            fontFamily = UiFont,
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
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (sparseLabels) 2.dp else 6.dp),
        ) {
            labels.forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    fontFamily = UiFont,
                    fontSize = if (sparseLabels) 8.sp else 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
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
                fontFamily = UiFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.statistics_legend_less),
                fontFamily = UiFont,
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
                fontFamily = UiFont,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                stringResource(R.string.statistics_legend_scale),
                fontFamily = UiFont,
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
    val gridStart = firstDay.minusDays((firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())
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
                    fontFamily = UiFont,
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
// 完成偏好（累计）
// ---------------------------------------------------------------------------

@Composable
private fun PreferenceCard(allDays: Map<LocalDate, Int>) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val counts = remember(allDays) {
        val arr = IntArray(7)
        allDays.forEach { (date, count) -> arr[date.dayOfWeek.value - 1] += count }
        arr
    }
    val indices = when (filter) {
        1 -> (0..4).toList()
        2 -> listOf(5, 6)
        else -> (0..6).toList()
    }
    val total = indices.sumOf { counts[it] }
    val topIndex = indices.maxByOrNull { counts[it] } ?: 0
    val topCount = counts[topIndex]
    val percent = if (total == 0) 0 else Math.round(topCount * 100f / total)

    PaperCard {
        CardHeader(
            title = stringResource(R.string.statistics_preference),
            subtitle = stringResource(R.string.statistics_preference_sub),
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                R.string.statistics_pref_all,
                R.string.statistics_pref_workday,
                R.string.statistics_pref_weekend,
            ).forEachIndexed { index, res ->
                val on = filter == index
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(
                            if (on) MaterialTheme.colorScheme.inverseSurface
                            else Color.Transparent,
                        )
                        .border(
                            1.dp,
                            if (on) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
                        .clickable { filter = index }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        stringResource(res),
                        fontFamily = UiFont,
                        fontSize = 12.sp,
                        color = if (on) MaterialTheme.colorScheme.inverseOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Clay.copy(alpha = 0.08f))
                .border(1.dp, Clay.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(14.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(6.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.statistics_top_weekday),
                        fontFamily = UiFont,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.statistics_top_badge, percent),
                        fontFamily = UiFont,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        weekdayFull(DayOfWeek.of(topIndex + 1)),
                        fontFamily = SerifFont,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.statistics_top_count, topCount),
                        fontFamily = FigureFont,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (0..6).forEach { index ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            1.dp,
                            if (indices.contains(index)) Clay.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(6.dp),
                        )
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        weekdayNarrow(DayOfWeek.of(index + 1)),
                        fontFamily = UiFont,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        counts[index].toString(),
                        fontFamily = FigureFont,
                        fontSize = 14.sp,
                        color = if (counts[index] > 0) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                stringResource(R.string.statistics_pref_hint),
                fontFamily = UiFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun weekdayFull(day: DayOfWeek): String =
    day.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())

// ---------------------------------------------------------------------------
// 最近完成
// ---------------------------------------------------------------------------

@Composable
private fun RecentCard(events: List<DdlCompletion>, zone: ZoneId) {
    val recent = remember(events) { events.sortedByDescending { it.completedAt }.take(12) }
    PaperCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.statistics_recent),
                    fontFamily = SerifFont,
                    fontSize = 18.sp,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    stringResource(R.string.statistics_recent_sub),
                    fontFamily = UiFont,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.statistics_recent_count, recent.size),
                fontFamily = UiFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (recent.isEmpty()) {
            Text(
                stringResource(R.string.statistics_empty),
                fontFamily = UiFont,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else {
            val untitled = stringResource(R.string.statistics_untitled)
            recent.forEachIndexed { index, event ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
                val date = Instant.ofEpochMilli(event.completedAt).atZone(zone).toLocalDate()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier
                            .width(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            fontFamily = FigureFont,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            date.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())),
                            fontFamily = UiFont,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            event.title.ifBlank { untitled },
                            fontFamily = SerifFont,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            Instant.ofEpochMilli(event.completedAt)
                                .atZone(zone)
                                .format(DateTimeFormatter.ofPattern("HH:mm")),
                            fontFamily = UiFont,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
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
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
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
                fontFamily = SerifFont,
                fontSize = 18.sp,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                fontFamily = UiFont,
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
