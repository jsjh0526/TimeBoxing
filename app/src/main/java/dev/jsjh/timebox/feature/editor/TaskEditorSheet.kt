package dev.jsjh.timebox.feature.editor

import android.view.WindowManager
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.jsjh.timebox.R
import dev.jsjh.timebox.domain.model.DailyTask
import dev.jsjh.timebox.domain.model.DailyTaskSource
import dev.jsjh.timebox.domain.model.RecurrenceRule
import dev.jsjh.timebox.domain.model.RecurrenceType
import dev.jsjh.timebox.feature.tutorial.TutorialTarget
import dev.jsjh.timebox.feature.tutorial.TutorialTargetRegistry
import dev.jsjh.timebox.feature.tutorial.tutorialTarget
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private val Overlay      = Color(0xCC000000)
private val Panel        = Color(0xFF1E1E1E)
private val CardSurface  = Color(0xFF1E1E1E)
private val Field        = Color(0xFF2A2A2A)
private val FieldDark    = Color(0xFF121212)
private val Border       = Color(0xFF2A2A2A)
private val BorderStrong = Color(0xFF333333)
private val Accent       = Color(0xFF8687E7)
private val TextPrimary  = Color.White
private val TextSecondary = Color(0xFF99A1AF)
private val TextMuted    = Color(0xFF6A7282)
private val Danger       = Color(0xFFFF5F57)
private val TagFill      = Color(0xFF4A4970)
private val Success      = Color(0xFF7CFF7A)

@Immutable
data class TaskEditorDraft(
    val taskId: String? = null,
    val templateId: String? = null,
    val date: LocalDate,
    val title: String = "",
    val note: String = "",
    val tags: List<String> = emptyList(),
    val tagInput: String = "",
    val isBig3: Boolean = false,
    val recurringEnabled: Boolean = false,
    val recurrenceType: RecurrenceType = RecurrenceType.DAILY,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val timeBlockEnabled: Boolean = false,
    val startText: String = "09:00",
    val endText: String = "09:30",
    val alertEnabled: Boolean = false
)

fun DailyTask.toEditorDraft(existingRule: RecurrenceRule? = null): TaskEditorDraft {
    val rule = when {
        existingRule != null -> existingRule
        source == DailyTaskSource.RECURRING -> RecurrenceRule(RecurrenceType.DAILY)
        else -> null
    }
    return TaskEditorDraft(
        taskId = id, templateId = templateId, date = date, title = title,
        note = note.orEmpty(), tags = tags, isBig3 = isBig3,
        recurringEnabled = rule != null,
        recurrenceType = rule?.type ?: RecurrenceType.DAILY,
        repeatDays = editorRepeatDays(rule, date.dayOfWeek),
        timeBlockEnabled = schedule != null,
        startText = schedule?.let { formatTime(it.startMinute) } ?: "09:00",
        endText   = schedule?.let { formatTime(it.endMinute) }   ?: "09:30",
        alertEnabled = schedule?.reminderEnabled == true
    )
}

fun newTaskDraft(date: LocalDate, initialTitle: String = "") = TaskEditorDraft(date = date, title = initialTitle)

private fun applyStartChange(newStart: String, draft: TaskEditorDraft): TaskEditorDraft {
    val startMin = parseTime(newStart)
    val endMin   = parseTime(draft.endText)
    return if (endMin <= startMin) {
        val duration  = (endMin - parseTime(draft.startText)).coerceAtLeast(15)
        val newEndMin = (startMin + duration).coerceAtMost(24 * 60)
        draft.copy(startText = newStart, endText = formatTime(newEndMin))
    } else {
        draft.copy(startText = newStart)
    }
}

@Composable
fun TaskEditorDialog(
    draft: TaskEditorDraft,
    today: LocalDate,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: () -> Unit,
    onChange: (TaskEditorDraft) -> Unit,
    tutorialTargetRegistry: TutorialTargetRegistry? = null,
    tutorialFocusTarget: TutorialTarget? = null,
    tutorialHeader: (@Composable () -> Unit)? = null,
    tutorialOverlay: (@Composable () -> Unit)? = null
) {
    val bodyScroll = rememberScrollState()
    var tutorialContentBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    LaunchedEffect(tutorialFocusTarget) {
        val focusTarget = tutorialFocusTarget ?: return@LaunchedEffect
        val (initialTarget, initialViewport, initialMaxScroll) = snapshotFlow {
            Triple(
                tutorialTargetRegistry?.get(focusTarget),
                tutorialContentBounds,
                bodyScroll.maxValue
            )
        }.first { (target, viewport, maxScroll) ->
            target != null && viewport != null && maxScroll > 0
        }
        val target = initialTarget ?: return@LaunchedEffect
        val viewport = initialViewport ?: return@LaunchedEffect
        val destination = (
            bodyScroll.value + target.center.y - viewport.center.y
        ).roundToInt().coerceIn(0, initialMaxScroll)
        bodyScroll.animateScrollTo(destination, animationSpec = tween(durationMillis = 220))

        // Snap only the small post-layout remainder so large editor cards stay fully centered.
        delay(16)
        val settledTarget = tutorialTargetRegistry?.get(focusTarget) ?: return@LaunchedEffect
        val settledViewport = tutorialContentBounds ?: return@LaunchedEffect
        val residual = settledTarget.center.y - settledViewport.center.y
        if (kotlin.math.abs(residual) > 2f) {
            bodyScroll.scrollTo(
                (bodyScroll.value + residual).roundToInt().coerceIn(0, bodyScroll.maxValue)
            )
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Overlay)
                .imePadding()
                .then(if (tutorialHeader != null) Modifier.statusBarsPadding() else Modifier)
        ) {
            tutorialHeader?.invoke()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { tutorialContentBounds = it.boundsInRoot() }
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth().heightIn(max = 720.dp).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp))
                        .background(Panel).border(0.7.dp, Border, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isNewTask = draft.taskId == null && draft.templateId == null
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isNewTask) stringResource(R.string.editor_new_task) else stringResource(R.string.editor_edit_task),
                                style = TextStyle(color = TextPrimary, fontSize = 18.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
                            )
                            if (isNewTask || draft.date != today) {
                                EditorDatePill(date = draft.date)
                            }
                        }
                        Box(modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                            Text("\u00D7", style = TextStyle(color = TextSecondary, fontSize = 28.sp, fontWeight = FontWeight.Light, lineHeight = 28.sp))
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(0.7.dp).background(BorderStrong))

                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(bodyScroll).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EditorLabel(stringResource(R.string.editor_title))
                        EditorInput(value = draft.title, onValueChange = { onChange(draft.copy(title = it)) }, placeholder = stringResource(R.string.editor_title_placeholder), autoFocus = draft.taskId == null && draft.templateId == null)

                        EditorLabel(stringResource(R.string.editor_memo)) { MemoIcon(TextSecondary, Modifier.size(14.dp)) }
                        EditorInput(value = draft.note, onValueChange = { onChange(draft.copy(note = it)) }, placeholder = stringResource(R.string.editor_memo_placeholder), minLines = 3)

                        EditorLabel(stringResource(R.string.editor_tags)) { TagLabelIcon(TextSecondary, Modifier.size(14.dp)) }
                        TagEditor(draft = draft, onChange = onChange)

                        // Recurring Habit
                        SettingSection(
                            title = stringResource(R.string.editor_recurring_habit),
                            enabled = draft.recurringEnabled,
                            onToggle = { onChange(draft.copy(recurringEnabled = it)) },
                            icon = { RecurringIcon(Accent, Modifier.size(18.dp)) },
                            modifier = Modifier.tutorialTarget(
                                tutorialTargetRegistry,
                                TutorialTarget.RECURRING_HABIT
                            )
                        ) {
                            val isWeekdaysPreset = draft.recurrenceType == RecurrenceType.WEEKDAYS
                            val isWeekendPreset  = draft.recurrenceType == RecurrenceType.CUSTOM && draft.repeatDays == weekendDays()
                            val isCustomPreset   = draft.recurrenceType == RecurrenceType.CUSTOM && !isWeekendPreset
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RecurrenceSegment(stringResource(R.string.editor_daily), draft.recurrenceType == RecurrenceType.DAILY, { onChange(draft.copy(recurrenceType = RecurrenceType.DAILY, repeatDays = emptySet())) }, Modifier.weight(1f))
                                RecurrenceSegment(stringResource(R.string.editor_weekdays), isWeekdaysPreset, { onChange(draft.copy(recurrenceType = RecurrenceType.WEEKDAYS, repeatDays = defaultWeeklyDays())) }, Modifier.weight(1f))
                                RecurrenceSegment(stringResource(R.string.editor_weekend), isWeekendPreset, { onChange(draft.copy(recurrenceType = RecurrenceType.CUSTOM, repeatDays = weekendDays())) }, Modifier.weight(1f))
                                RecurrenceSegment(stringResource(R.string.editor_custom), isCustomPreset, { onChange(draft.copy(recurrenceType = RecurrenceType.CUSTOM, repeatDays = if (draft.repeatDays.isEmpty() || isWeekendPreset) setOf(draft.date.dayOfWeek) else draft.repeatDays)) }, Modifier.weight(1f))
                            }
                            if (isCustomPreset) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(stringResource(R.string.editor_select_days), style = TextStyle(color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.6.sp, fontWeight = FontWeight.Medium))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY).forEach { day ->
                                            DayCircle(dayLabel(day), day in draft.repeatDays, {
                                                val next = draft.repeatDays.toMutableSet()
                                                if (!next.add(day) && next.size > 1) next.remove(day)
                                                if (next.isNotEmpty()) onChange(draft.copy(repeatDays = next))
                                            }, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // Time Block
                        SettingSection(
                            title = stringResource(R.string.editor_time_block),
                            enabled = draft.timeBlockEnabled,
                            onToggle = { enabled ->
                                onChange(
                                    draft.copy(
                                        timeBlockEnabled = enabled,
                                        alertEnabled = if (enabled) true else draft.alertEnabled
                                    )
                                )
                            },
                            icon = { ClockIcon(Success, Modifier.size(18.dp)) },
                            modifier = Modifier.tutorialTarget(
                                tutorialTargetRegistry,
                                TutorialTarget.TIME_BLOCK
                            )
                        ) {
                            val startMin = parseTime(draft.startText)

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                TimeDropdownField(
                                    label    = stringResource(R.string.editor_start),
                                    value    = draft.startText,
                                    modifier = Modifier.weight(1f),
                                    options  = timeOptions(start = 0, end = 23 * 60 + 45),
                                    onSelect = { selected -> onChange(applyStartChange(formatTime(selected), draft)) }
                                )
                                Text("\u2192", style = TextStyle(color = Accent, fontSize = 18.sp, lineHeight = 28.sp))
                                TimeDropdownField(
                                    label    = stringResource(R.string.editor_end),
                                    value    = draft.endText,
                                    modifier = Modifier.weight(1f),
                                    options  = timeOptions(start = startMin + 15, end = 24 * 60),
                                    onSelect = { selected -> onChange(draft.copy(endText = formatTime(selected))) }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FieldDark).border(0.7.dp, Border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ClockIcon(Accent, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.editor_duration), style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 19.5.sp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(durationLabel(draft.startText, draft.endText), style = TextStyle(color = Accent, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.editor_alert), style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 19.5.sp))
                                    Spacer(Modifier.width(8.dp))
                                    EditorSwitch(checked = draft.alertEnabled, onToggle = { onChange(draft.copy(alertEnabled = it)) })
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().background(Panel).padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    TrashButton(enabled = onDelete != null, onClick = { onDelete?.invoke() })
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.editor_cancel), modifier = Modifier.clickable(onClick = onDismiss), style = TextStyle(color = TextSecondary, fontSize = 16.sp, lineHeight = 24.sp))
                        Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Accent).clickable(onClick = onSave).padding(horizontal = 26.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            val isNewTask = draft.taskId == null && draft.templateId == null
                            Text(if (isNewTask) stringResource(R.string.editor_create) else stringResource(R.string.editor_save), style = TextStyle(color = TextPrimary, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium))
                        }
                    }
                }

                }

                tutorialOverlay?.invoke()
            }
        }
    }
}

@Composable
private fun EditorDatePill(date: LocalDate) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Accent.copy(alpha = 0.18f))
            .border(0.7.dp, Accent.copy(alpha = 0.32f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
            maxLines = 1,
            style = TextStyle(
                color = Accent,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        )
    }
}

@Composable
private fun TimeDropdownField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    options: List<Int>,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val initialIndex = remember(value, options) { timeMenuStartIndex(value, options) }
    val scrollState  = rememberScrollState()
    val itemHeightPx = with(LocalDensity.current) { 48.dp.roundToPx() }

    LaunchedEffect(expanded, initialIndex) {
        if (expanded && options.isNotEmpty()) scrollState.scrollTo(initialIndex * itemHeightPx)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = TextStyle(color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.6.sp, fontWeight = FontWeight.Medium))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(
                modifier = Modifier.fillMaxWidth().height(44.dp)
                    .clip(RoundedCornerShape(10.dp)).background(FieldDark)
                    .border(0.7.dp, Border, RoundedCornerShape(10.dp))
                    .clickable { expanded = true },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text      = value,
                    modifier  = Modifier.fillMaxWidth(),
                    maxLines  = 1,
                    softWrap  = false,
                    overflow  = TextOverflow.Clip,
                    style     = TextStyle(color = TextPrimary, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                )
            }
            DropdownMenu(
                expanded          = expanded,
                onDismissRequest  = { expanded = false },
                scrollState       = scrollState,
                modifier          = Modifier.heightIn(max = 288.dp).clip(RoundedCornerShape(12.dp)).background(FieldDark)
            ) {
                options.forEach { minute ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                formatTime(minute),
                                style = TextStyle(color = if (formatTime(minute) == value) Accent else TextPrimary, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = FontFamily.Monospace)
                            )
                        },
                        onClick = { expanded = false; onSelect(minute) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorLabel(label: String, icon: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { icon(); Spacer(Modifier.width(8.dp)) }
        Text(label, style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun EditorInput(value: String, onValueChange: (String) -> Unit, placeholder: String, autoFocus: Boolean = false, minLines: Int = 1, modifier: Modifier = Modifier) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) focusRequester.requestFocus() }
    Box(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Field).padding(horizontal = 16.dp, vertical = 14.dp)) {
        BasicTextField(
            value = value, onValueChange = onValueChange,
            textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp, lineHeight = 22.5.sp),
            minLines  = minLines,
            modifier  = Modifier.fillMaxWidth().then(if (autoFocus) Modifier.focusRequester(focusRequester) else Modifier),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, style = TextStyle(color = TextMuted, fontSize = 15.sp, lineHeight = 22.5.sp))
                inner()
            }
        )
    }
}

@Composable
private fun TagEditor(draft: TaskEditorDraft, onChange: (TaskEditorDraft) -> Unit) {
    val focusRequester = remember { FocusRequester() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Field)
            .clickable { focusRequester.requestFocus() }
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            draft.tags.forEachIndexed { index, tag ->
                Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(TagFill).border(0.7.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("#$tag", style = TextStyle(color = Accent, fontSize = 12.sp, lineHeight = 18.sp))
                        Spacer(Modifier.width(6.dp))
                        Text("\u00D7", modifier = Modifier.clickable { onChange(draft.copy(tags = draft.tags.filterIndexed { i, _ -> i != index })) }, style = TextStyle(color = TextSecondary, fontSize = 11.sp))
                    }
                }
            }
            BasicTextField(
                value = draft.tagInput,
                onValueChange = { onChange(draft.copy(tagInput = it)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val v = draft.tagInput.trim().removePrefix("#").trim()
                    if (v.isNotEmpty()) {
                        val nextTags = if (v in draft.tags) draft.tags else draft.tags + v
                        onChange(draft.copy(tags = nextTags, tagInput = ""))
                    }
                }),
                textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp, lineHeight = 22.5.sp),
                modifier  = Modifier.width(180.dp).focusRequester(focusRequester),
                decorationBox = { inner ->
                    if (draft.tagInput.isEmpty()) Text(stringResource(R.string.editor_add_tag), style = TextStyle(color = TextMuted, fontSize = 15.sp))
                    inner()
                }
            )
        }
    }
}

@Composable
private fun SettingSection(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardSurface).border(0.7.dp, Border, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon(); Spacer(Modifier.width(10.dp))
                Text(title, style = TextStyle(color = TextPrimary, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold))
            }
            EditorSwitch(checked = enabled, onToggle = onToggle)
        }
        if (enabled) {
            Box(modifier = Modifier.fillMaxWidth().height(0.7.dp).background(BorderStrong))
            content()
        }
    }
}

@Composable
private fun EditorSwitch(checked: Boolean, onToggle: (Boolean) -> Unit) {
    Box(modifier = Modifier.width(44.dp).height(24.dp).clip(CircleShape).background(if (checked) Accent else Color(0xFF444444)).clickable { onToggle(!checked) }.padding(horizontal = 3.dp, vertical = 3.dp)) {
        Box(modifier = Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart).size(18.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun RecurrenceSegment(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.height(40.dp).shadow(if (selected) 10.dp else 0.dp, RoundedCornerShape(10.dp), ambientColor = Accent.copy(0.3f), spotColor = Accent.copy(0.3f)).clip(RoundedCornerShape(10.dp)).background(if (selected) Accent else FieldDark).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, maxLines = 1, overflow = TextOverflow.Clip, style = TextStyle(color = TextPrimary, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center))
    }
}

@Composable
private fun DayCircle(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.height(38.dp).shadow(if (selected) 10.dp else 0.dp, CircleShape, ambientColor = Accent.copy(0.35f), spotColor = Accent.copy(0.35f)).clip(CircleShape).background(if (selected) Accent else Color(0xFF4A4A4A)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, style = TextStyle(color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun TrashButton(enabled: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.size(32.dp).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        TrashIcon(color = if (enabled) Danger else Danger.copy(alpha = 0.35f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ClockIcon(color: Color, modifier: Modifier = Modifier) {
    Icon(Icons.Filled.AccessTime, contentDescription = null, tint = color, modifier = modifier)
}

@Composable
private fun RecurringIcon(color: Color, modifier: Modifier = Modifier) {
    Icon(Icons.Filled.Repeat, contentDescription = null, tint = color, modifier = modifier)
}

@Composable
private fun MemoIcon(color: Color, modifier: Modifier = Modifier) {
    Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null, tint = color, modifier = modifier)
}

@Composable
private fun TagLabelIcon(color: Color, modifier: Modifier = Modifier) {
    Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = color, modifier = modifier)
}

@Composable
private fun TrashIcon(color: Color, modifier: Modifier = Modifier) {
    Icon(Icons.Filled.Delete, contentDescription = null, tint = color, modifier = modifier)
}

// Time and recurrence helpers

internal fun formatTime(totalMinutes: Int): String =
    String.format(Locale.ENGLISH, "%02d:%02d", totalMinutes / 60, totalMinutes % 60)

private fun durationLabel(start: String, end: String): String {
    val duration = parseTime(end) - parseTime(start)
    return if (duration > 0) "$duration min" else "--"
}

private fun dayLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.SUNDAY    -> "S"; DayOfWeek.MONDAY    -> "M"; DayOfWeek.TUESDAY   -> "T"
    DayOfWeek.WEDNESDAY -> "W"; DayOfWeek.THURSDAY  -> "T"; DayOfWeek.FRIDAY    -> "F"
    DayOfWeek.SATURDAY  -> "S"
}

fun parseTime(value: String): Int {
    val parts = value.split(":")
    if (parts.size != 2) return 0
    val hour   = parts[0].toIntOrNull() ?: return 0
    val minute = parts[1].toIntOrNull() ?: return 0
    val safeMinute = minute.coerceIn(0, 59)
    return when {
        hour == 24 && safeMinute == 0 -> 24 * 60
        else -> (hour.coerceIn(0, 23) * 60) + safeMinute
    }
}

private fun timeOptions(start: Int, end: Int): List<Int> {
    val safeStart = start.coerceAtLeast(0)
    val safeEnd   = end.coerceAtMost(24 * 60)
    if (safeStart > safeEnd) return emptyList()
    return generateSequence(((safeStart + 14) / 15) * 15) { current ->
        val next = current + 15
        if (next <= safeEnd) next else null
    }.takeWhile { it <= safeEnd }.toList()
}

private fun timeMenuStartIndex(value: String, options: List<Int>): Int {
    if (options.isEmpty()) return 0
    val preferredMinute = parseTimeOrNull(value) ?: (12 * 60)
    val matchedIndex    = options.indexOfFirst { it >= preferredMinute }
    return if (matchedIndex >= 0) matchedIndex else options.lastIndex
}

private fun parseTimeOrNull(value: String): Int? {
    val parts = value.split(":")
    if (parts.size != 2) return null
    val hour   = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (minute !in 0..59) return null
    return when {
        hour == 24 && minute == 0 -> 24 * 60
        hour !in 0..23 -> null
        else -> (hour * 60) + minute
    }
}

private fun editorRepeatDays(rule: RecurrenceRule?, fallbackDay: DayOfWeek): Set<DayOfWeek> {
    if (rule == null) return emptySet()
    return when {
        rule.repeatDays.isNotEmpty()         -> rule.repeatDays
        rule.type == RecurrenceType.WEEKDAYS -> defaultWeeklyDays()
        rule.type == RecurrenceType.CUSTOM   -> setOf(fallbackDay)
        else -> emptySet()
    }
}

private fun defaultWeeklyDays(): Set<DayOfWeek> =
    setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

private fun weekendDays(): Set<DayOfWeek> =
    setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
