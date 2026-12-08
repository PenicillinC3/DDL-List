package com.gammac3.ddlapp.ui.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gammac3.ddlapp.R
import com.gammac3.ddlapp.model.DdlRow
import com.gammac3.ddlapp.notify.CandidateLeads
import com.gammac3.ddlapp.notify.LeadLabels
import com.gammac3.ddlapp.ui.list.DdlDraft
import com.gammac3.ddlapp.ui.theme.DangerRed
import com.gammac3.ddlapp.ui.theme.FieldShape
import com.gammac3.ddlapp.ui.theme.MonoFont
import com.gammac3.ddlapp.ui.theme.SansFont
import com.gammac3.ddlapp.ui.theme.monoTypography
import com.gammac3.ddlapp.ui.theme.SectionLabel
import com.gammac3.ddlapp.ui.theme.SerifFont
import com.gammac3.ddlapp.ui.theme.StampChip
import com.gammac3.ddlapp.ui.theme.paperFieldColors
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val LEAD_CHOICES: List<Long> = CandidateLeads.ALL.filter { it > 0 }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DdlEditorSheet(
    open: Boolean,
    editing: DdlRow?,
    onDismiss: () -> Unit,
    onSave: (DdlDraft, Long?) -> Unit,
    onToggleDone: (DdlRow) -> Unit,
    onDelete: (DdlRow) -> Unit,
) {
    if (!open) return
    val zone = remember { ZoneId.systemDefault() }
    val stateKey = editing?.id
    val context = LocalContext.current

    var title by remember(stateKey) { mutableStateOf(editing?.title.orEmpty()) }
    var note by remember(stateKey) { mutableStateOf(editing?.note.orEmpty()) }
    var z by remember(stateKey) {
        mutableStateOf(
            if (editing == null) {
                ZonedDateTime.now(zone).plusHours(1).withSecond(0).withNano(0)
            } else {
                Instant.ofEpochMilli(editing.deadlineMillis).atZone(zone)
            }
        )
    }
    var leads by remember(stateKey) { mutableStateOf(editing?.leadsMinutes?.toSet() ?: emptySet()) }
    var muted by remember(stateKey) { mutableStateOf(editing?.muted ?: false) }

    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    val inPast = ZonedDateTime.now(zone).toInstant().toEpochMilli() >= z.toInstant().toEpochMilli()
    val canSave = title.isNotBlank() && (editing != null || !inPast)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 输入框：透明底 + 1dp 细边，聚焦时细线转为陶土色（纸上的铅笔框）
    val fieldColors = paperFieldColors()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 标题：宋体，像一页纸的页眉
            Text(
                stringResource(if (editing == null) R.string.add_ddl else R.string.edit_ddl),
                fontFamily = SerifFont,
                fontWeight = FontWeight.Medium,
                fontSize = 23.sp,
                lineHeight = 30.sp,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = {
                    Text(
                        stringResource(R.string.editor_title_required),
                        fontFamily = SerifFont,
                        fontWeight = FontWeight.Medium,
                    )
                },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = FieldShape,
                colors = fieldColors,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = SerifFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 17.sp,
                    letterSpacing = 0.2.sp,
                ),
            )
            // 日期/时间展示值：模式出自资源，系统英文下出「Nov 4, 2026」
            val editorLocale = remember(context) { context.resources.configuration.locales[0] }
            val datePattern = remember(context) { context.getString(R.string.fmt_editor_date) }
            val dateText = remember(z, editorLocale, datePattern) {
                z.toLocalDate().format(DateTimeFormatter.ofPattern(datePattern, editorLocale))
            }
            val timeText = remember(z) {
                z.hour.toString().padStart(2, '0') + ":" + z.minute.toString().padStart(2, '0')
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(3f)) {
                    OutlinedTextField(
                        value = stringResource(R.string.editor_date_value, dateText),
                        onValueChange = {}, readOnly = true,
                        label = { Text(stringResource(R.string.editor_date), fontFamily = SansFont) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = FieldShape,
                        colors = fieldColors,
                        // 日期/时间读数用等宽组合：数字 Cascadia Mono，中文思源黑体
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = MonoFont,
                            fontSize = 15.sp,
                        ),
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(
                                onClickLabel = stringResource(R.string.editor_click_change_date),
                            ) { showDate = true },
                    )
                }
                Box(Modifier.weight(2f)) {
                    OutlinedTextField(
                        value = stringResource(R.string.editor_time_value, timeText),
                        onValueChange = {}, readOnly = true,
                        label = { Text(stringResource(R.string.editor_time), fontFamily = SansFont) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = FieldShape,
                        colors = fieldColors,
                        // 日期/时间读数用等宽组合：数字 Cascadia Mono，中文思源黑体
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = MonoFont,
                            fontSize = 15.sp,
                        ),
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(
                                onClickLabel = stringResource(R.string.editor_click_change_time),
                            ) { showTime = true },
                    )
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text(stringResource(R.string.editor_note_optional), fontFamily = SansFont) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = FieldShape,
                colors = fieldColors,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = SansFont,
                    fontSize = 14.sp,
                ),
            )
            // 小标题：字距拉开的小号标签
            SectionLabel(stringResource(R.string.editor_leads_title), fontFamily = SansFont)
            // 9 个选项排成 3×3 的等宽格子：内容宽度的流式换行会排出 5+4 的锯齿，
            // 而且行间没有间距，挤在一起。三列刚好整除，每格等宽、列列对齐。
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                maxItemsInEachRow = 3,
            ) {
                StampChip(
                    text = stringResource(R.string.pill_muted),
                    selected = muted,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        muted = !muted
                        if (muted) leads = emptySet()
                    },
                )
                LEAD_CHOICES.forEach { lead ->
                    val selected = lead in leads
                    StampChip(
                        text = LeadLabels.text(context, lead),
                        selected = selected,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            leads = if (selected) leads - lead else leads + lead
                            muted = false
                        },
                    )
                }
            }
            if (editing == null && inPast) {
                Text(
                    stringResource(R.string.editor_past_error),
                    fontFamily = SansFont,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 11.5.sp,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 保存按钮：与卡片上的顺延条同一套材质 —— 暖灰纸面胶囊、无描边；
                // 禁用态只是把纸面调淡、字转灰，不画边框。
                Button(
                    enabled = canSave,
                    onClick = {
                        onSave(
                            DdlDraft(
                                title = title,
                                note = note,
                                deadlineMillis = z.toInstant().toEpochMilli(),
                                leadsMinutes = leads.sorted(),
                                muted = muted,
                            ),
                            editing?.id,
                        )
                    },
                    modifier = Modifier.weight(2f).height(46.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    Text(
                        stringResource(R.string.btn_save),
                        fontFamily = SansFont,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                }
                if (editing != null) {
                    // 两个次按钮沿用保存的胶囊材质：已完成用同色纸面，删除换红底白字
                    Button(
                        onClick = { onToggleDone(editing) },
                        modifier = Modifier.weight(1.2f).height(46.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            stringResource(
                                if (editing.isDone) R.string.editor_mark_not_done
                                else R.string.editor_mark_done,
                            ),
                            fontFamily = SansFont,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = { onDelete(editing) },
                        modifier = Modifier.weight(1.2f).height(46.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DangerRed,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        // I1 线描垃圾桶（R47 定款）：图标与文字都是纯白
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_del),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.btn_delete),
                                fontFamily = SansFont,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }

    if (showDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = z.toLocalDate()
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        // 选择器是 M3 组件，字族由 Typography 决定：局部换成等宽组合
        MaterialTheme(typography = monoTypography()) {
            DatePickerDialog(
                onDismissRequest = { showDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            val newDate = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                            z = newDate.atTime(z.hour, z.minute).atZone(zone)
                        }
                        showDate = false
                    }) { Text(stringResource(R.string.btn_ok)) }
                },
                dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.btn_cancel)) } },
            ) {
                DatePicker(state = pickerState)
            }
        }
    }
    if (showTime) {
        val timeState = rememberTimePickerState(
            initialHour = z.hour, initialMinute = z.minute, is24Hour = true,
        )
        MaterialTheme(typography = monoTypography()) {
            AlertDialog(
                onDismissRequest = { showTime = false },
                title = { Text(stringResource(R.string.editor_pick_time)) },
                text = { TimePicker(state = timeState) },
                confirmButton = {
                    TextButton(onClick = {
                        z = z.withHour(timeState.hour).withMinute(timeState.minute)
                        showTime = false
                    }) { Text(stringResource(R.string.btn_ok)) }
                },
                dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.btn_cancel)) } },
            )
        }
    }
}
