package com.gammac3.ddlapp.ui.list

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.logic.ReminderTimeCalculator
import com.gammac3.ddlapp.model.DdlRow
import com.gammac3.ddlapp.ui.Format
import com.gammac3.ddlapp.ui.theme.BellMuted
import com.gammac3.ddlapp.ui.theme.BellSolid
import com.gammac3.ddlapp.ui.theme.MonoFont
import com.gammac3.ddlapp.ui.theme.paperCardColor
import com.gammac3.ddlapp.ui.theme.UiFont
import com.gammac3.ddlapp.ui.theme.SerifFont
import com.gammac3.ddlapp.ui.theme.homeListCardColor
import java.time.Instant
import java.time.ZoneId

/** 数字/西文/符号段：段内不缩，段尾留一点呼吸，避免等宽数字紧贴后面的汉字。 */
private val monoRunRegex = Regex("[0-9A-Za-z:.%/·+-]+")

private fun mixedMono(text: String, tail: TextUnit): AnnotatedString = buildAnnotatedString {
    append(text)
    for (m in monoRunRegex.findAll(text)) {
        val last = m.range.last
        addStyle(SpanStyle(letterSpacing = tail), last, last + 1)
    }
}

// 一张纸卡：亮一档的纸面 + 四边等距的极轻阴影（无边框）。
// 标题用宋体（像议程上的一行议题），数字用 Maple（像账簿上的墨迹），
// 其余信息用黑体小字。层级靠字号与留白，不靠色块。
@Composable
fun DdlItemCard(
    row: DdlRow,
    nowMillis: Long,
    overdue: Boolean,
    onPostpone: (Long?) -> Unit = {},
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    modifier: Modifier = Modifier,
) {
    // 纯展示卡（R46）：此前 Card(onClick=…) 是高层 clickable，会参与横向手势竞争——
    // 悬停/划回拖动的「松手结算」若被它截断，卡片就会停在阻尼渐近线（真机截图病例）。
    // SwipeRow 在随手势移动的前景容器上处理卡片点按。
    // 例外（v1.15.0 顺延 chip）：卡内唯一可点区，hit 区小而独立，拖动不入此层。
    val context = LocalContext.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(homeListCardColor()),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 10.dp)) {
            Text(
                text = if (row.title.length > 28) row.title.take(28) + "…" else row.title,
                fontFamily = SerifFont,
                fontWeight = FontWeight.Medium,
                fontSize = 16.5.sp,
                lineHeight = 23.sp,
                letterSpacing = 0.2.sp,
                color = if (row.isDone) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (row.isDone) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.note.isNotBlank()) {
                Text(
                    text = row.note,
                    fontFamily = UiFont,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (row.isDone) {
                Text(
                    text = stringResource(R.string.card_done_tag),
                    fontFamily = UiFont,
                    fontSize = 11.sp,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                // 账簿上的数字：墨色正体，逾期才转赭红
                Text(
                    text = mixedMono(Format.remaining(context, row.deadlineMillis, nowMillis), 0.9.sp),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = MonoFont,
                        fontSize = 23.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (overdue) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                text = mixedMono(
                    stringResource(
                        R.string.card_due,
                        Format.absolute(context, row.deadlineMillis),
                    ),
                    0.45.sp,
                ),
                fontFamily = MonoFont,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            ) {
                // 与闹钟调度同源：只保留尚未触发的提醒（含到期时刻），升序
                val upcomingReminders = remember(row.deadlineMillis, row.leadsMinutes, nowMillis) {
                    ReminderTimeCalculator.futureTriggers(
                        row.deadlineMillis,
                        row.leadsMinutes,
                        nowMillis,
                    ).map { it.triggerAtMillis }
                }
                ReminderPill(
                    muted = row.muted,
                    upcoming = upcomingReminders,
                    nowMillis = nowMillis,
                )
                if (overdue && !row.isDone) {
                    PostponeChip(
                        deadlineMillis = row.deadlineMillis,
                        nowMillis = nowMillis,
                        onPostpone = onPostpone,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 通栏顺延条里是 14sp 的 › 对 12.5sp 的文字。旁边是纯中文「顺延」，字面重心比
 *  「今天 22:59」里的数字更高，实测未上提时偏低 2.3dp，故比小胶囊那档提得更多。 */
private val ChevronOpticalOffsetLg = (-2.3).dp

/** 提醒胶囊右侧的小箭头：用路径画在固定尺寸的盒子里，行内垂直居中不依赖字体度量。
 *  墨迹约 4dp 高、1.1dp 细笔画，视觉重量与 10.5sp 的等宽小字相当，不抢文字的份量。 */
@Composable
private fun PillChevron(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(10.dp)) {
        val stroke = 1.1.dp.toPx()
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.38f, h * 0.30f)
            lineTo(w * 0.64f, h * 0.5f)
            lineTo(w * 0.38f, h * 0.70f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 逾期一键顺延：整行通栏的胶囊按钮条（与提醒胶囊同料 —— surfaceVariant 底、无描边、等宽小字），
 *  文字居中；视觉 32dp 高，点击区由外层 44dp 的透明 Box 承担，保住 44dp 防误触。
 *  按压微缩走 R48 的 pressed 反馈语汇（无 ripple）。菜单目标：今晚/明天 23:59、
 *  明天同一时刻、自定义（onPostpone(null) → 屏上层转编辑器）。 */
@Composable
private fun PostponeChip(
    deadlineMillis: Long,
    nowMillis: Long,
    onPostpone: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    var menuOpen by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 通栏宽度下 0.94 会缩掉十几 dp，压到 0.97 才是「按下去」而不是「躲一下」
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(140),
        label = "postponePress",
    )
    val today = remember(nowMillis, zone) {
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    }
    val deadlineTime = remember(deadlineMillis, zone) {
        Instant.ofEpochMilli(deadlineMillis).atZone(zone).toLocalTime()
    }
    val postponeText = stringResource(R.string.chip_postpone)
    val tonightLabel = stringResource(R.string.postpone_tonight)
    val tomorrowLabel = stringResource(R.string.postpone_tomorrow)
    val sameTimeLabel = stringResource(R.string.postpone_same_time)
    val customLabel = stringResource(R.string.postpone_custom)
    val shape = CircleShape
    val background = MaterialTheme.colorScheme.surfaceVariant
    val foreground = MaterialTheme.colorScheme.onSurface
    // 通栏按钮条：视觉 32dp 高，外层 44dp 的透明 Box 负责点击区与行高
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(interactionSource = interaction, indication = null) { menuOpen = true },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .fillMaxWidth()
                .height(32.dp)
                .clip(shape)
                .background(color = background, shape = shape),
        ) {
            Text(
                text = postponeText,
                fontFamily = MonoFont,
                fontSize = 12.5.sp,
                color = foreground,
            )
            Text(
                text = "›",
                fontSize = 14.sp,
                lineHeight = 12.5.sp,
                color = foreground.copy(alpha = 0.7f),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .offset(y = ChevronOpticalOffsetLg),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            PostponeMenuItem(tonightLabel) {
                menuOpen = false
                onPostpone(today.atTime(23, 59).atZone(zone).toInstant().toEpochMilli())
            }
            PostponeMenuItem(tomorrowLabel) {
                menuOpen = false
                onPostpone(today.plusDays(1).atTime(23, 59).atZone(zone).toInstant().toEpochMilli())
            }
            PostponeMenuItem(sameTimeLabel) {
                menuOpen = false
                onPostpone(
                    today.plusDays(1).atTime(deadlineTime).atZone(zone).toInstant().toEpochMilli()
                )
            }
            PostponeMenuItem(customLabel) {
                menuOpen = false
                onPostpone(null)
            }
        }
    }
}

@Composable
private fun PostponeMenuItem(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(mixedMono(label, 0.5.sp), fontFamily = MonoFont, fontSize = 14.sp) },
        onClick = onClick,
    )
}

/** 提醒标签：只显示最近一条未触发的提醒；还有其它未触发提醒时右侧带 ›，点开看全部。 */
@Composable
private fun ReminderPill(
    muted: Boolean,
    upcoming: List<Long>,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    // 提醒全部触发过的卡片不再显示提醒标签
    if (!muted && upcoming.isEmpty()) return
    val context = LocalContext.current
    val shape = RoundedCornerShape(6.dp)
    // 浅色为暖灰纸 #EDE9DD，深色自动换 #2A2823；文字随主题
    val background = if (muted) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (muted) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.onSurface
    val more = !muted && upcoming.size > 1
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(shape)
                .background(color = background, shape = shape)
                .then(
                    if (muted) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    } else {
                        Modifier
                    }
                )
                .then(if (more) Modifier.clickable { open = true } else Modifier)
                .padding(start = if (more) 5.dp else 7.dp, end = 7.dp, top = 3.dp, bottom = 3.dp),
        ) {
            Icon(
                imageVector = if (muted) BellMuted else BellSolid,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = foreground,
            )
            Spacer(Modifier.width(4.dp))
            val label = if (muted) {
                AnnotatedString(stringResource(R.string.pill_muted))
            } else {
                mixedMono(Format.moment(context, upcoming.first(), nowMillis), 0.4.sp)
            }
            Text(
                text = label,
                fontFamily = MonoFont,
                fontSize = 10.5.sp,
                color = foreground,
            )
            if (more) {
                // 文字墨迹中心比行盒中心低约 1dp（10.5sp 等宽字的上升/下降不对称），
                // 箭头按行盒居中会显得偏高，这里下移 1dp 落到文字的视觉中线上。
                PillChevron(
                    color = foreground.copy(alpha = 0.82f),
                    modifier = Modifier.padding(start = 3.dp).offset(y = 1.dp),
                )
            }
        }
        if (more) {
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                shape = RoundedCornerShape(12.dp),
                containerColor = paperCardColor(),
            ) {
                upcoming.forEach { at ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                mixedMono(Format.moment(context, at, nowMillis), 0.4.sp),
                                fontFamily = MonoFont,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = { open = false },
                    )
                }
            }
        }
    }
}
