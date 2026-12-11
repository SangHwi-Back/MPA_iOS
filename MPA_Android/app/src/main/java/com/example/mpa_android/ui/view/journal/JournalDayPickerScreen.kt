// [NO AC] Spec: specs/journal/SCREEN_SPEC.md
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)

package com.example.mpa_android.ui.view.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.R
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val FIRST_YEAR = 1900
private const val YEAR_COLUMNS = 3
private const val SWIPE_THRESHOLD = 120f

/** Part C 3.10: the text and dot of a day that cannot be picked. */
@Composable
private fun disabledColor(): Color = if (isSystemInDarkTheme()) Color(0xFF4A4640) else Color(0xFFC9C2B8)

/** Test tags of one use of [JournalDayPickerDialog]. */
data class JournalDayPickerTags(
    val dialog: String,
    val calendar: String,
    val confirm: String,
    val cancel: String,
)

/**
 * Part C 3.10 — the day picker shared by the editor's date button and detail's "날짜 변경".
 *
 * One entry per day: a day in [entryDays] cannot be picked, except [ownDay] (the edited entry's day,
 * null for an entry not stored yet). Future days cannot be picked either.
 * [확인] applies the day; [취소], the scrim and back close without a change.
 *
 * The M3 calendar can draw neither a dot nor a label per day, so the month grid is drawn here.
 * The dialog and the text input mode are M3's.
 */
@Composable
fun JournalDayPickerDialog(
    initialDay: LocalDate,
    entryDays: Set<LocalDate>,
    ownDay: LocalDate?,
    tags: JournalDayPickerTags,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val takenDays = entryDays - setOfNotNull(ownDay)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDay.toUtcMillis(),
        yearRange = FIRST_YEAR..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val day = utcTimeMillis.toLocalDate()
                return !day.isAfter(today) && day !in takenDays
            }

            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    val selectedDay = state.selectedDateMillis?.toLocalDate()
    var month by remember { mutableStateOf(YearMonth.from(initialDay)) }
    var isPickingYear by remember { mutableStateOf(false) }
    val isTyping = state.displayMode == DisplayMode.Input

    DatePickerDialog(
        onDismissRequest = onDismiss,
        // Dialogs are separate windows, so the app root's testTagsAsResourceId does not reach them.
        modifier = Modifier
            .testTag(tags.dialog)
            .semantics { testTagsAsResourceId = true },
        confirmButton = {
            TextButton(
                // Nothing is selected while the typed date is incomplete or cannot be picked.
                enabled = selectedDay != null,
                onClick = { selectedDay?.let(onConfirm) },
                modifier = Modifier.testTag(tags.confirm),
            ) { Text("확인", color = if (selectedDay != null) MPAColor.BRAND_PRIMARY.color() else disabledColor()) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(tags.cancel)) {
                Text("취소", color = MPAColor.BRAND_PRIMARY.color())
            }
        },
        colors = DatePickerDefaults.colors(containerColor = MPAColor.CONTAINER.color()),
    ) {
        Column {
            // Scrolls when the window is short; the hint below always stays on screen.
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                DayPickerHeader(
                    day = selectedDay,
                    isTyping = isTyping,
                    onToggleTyping = {
                        if (isTyping) month = YearMonth.from(selectedDay ?: initialDay)
                        isPickingYear = false
                        state.displayMode = if (isTyping) DisplayMode.Picker else DisplayMode.Input
                    },
                )
                HorizontalDivider(color = MPAColor.HAIRLINE.color())
                if (isTyping) {
                    DatePicker(
                        state = state,
                        modifier = Modifier.testTag(tags.calendar),
                        title = null,
                        headline = null,
                        showModeToggle = false,
                        colors = DatePickerDefaults.colors(containerColor = MPAColor.CONTAINER.color()),
                    )
                } else {
                    Column(modifier = Modifier.testTag(tags.calendar).padding(horizontal = 12.dp)) {
                        DayPickerMonthBar(
                            month = month,
                            isPickingYear = isPickingYear,
                            latestMonth = YearMonth.from(today),
                            onToggleYear = { isPickingYear = !isPickingYear },
                            onMove = { month = month.plusMonths(it) },
                        )
                        if (isPickingYear) {
                            DayPickerYearGrid(
                                selectedYear = month.year,
                                latestYear = today.year,
                                onSelect = { year ->
                                    month = minOf(month.withYear(year), YearMonth.from(today))
                                    isPickingYear = false
                                },
                            )
                        } else {
                            DayPickerMonthGrid(
                                month = month,
                                today = today,
                                selectedDay = selectedDay,
                                entryDays = entryDays,
                                takenDays = takenDays,
                                onMove = { offset ->
                                    val target = month.plusMonths(offset)
                                    if (target <= YearMonth.from(today)) month = target
                                },
                                onSelect = { state.selectedDateMillis = it.toUtcMillis() },
                            )
                        }
                    }
                }
            }
            JournalDayTakenHint(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp))
        }
    }
}

/** The selected day in large text, and ✎ to type a date instead. */
@Composable
private fun DayPickerHeader(day: LocalDate?, isTyping: Boolean, onToggleTyping: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("날짜 선택", fontSize = 14.sp, color = MPAColor.TEXT_SECONDARY.color())
            Spacer(Modifier.height(8.dp))
            Text(
                text = day?.let { "${it.monthValue}월 ${it.dayOfMonth}일 (${it.dayOfWeek.shortKorean()})" } ?: "날짜 선택",
                fontSize = 30.sp,
                lineHeight = 38.sp,
                color = MPAColor.TEXT_PRIMARY.color(),
            )
        }
        IconButton(onClick = onToggleTyping) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_edit),
                contentDescription = if (isTyping) "달력에서 고르기" else "날짜 직접 입력",
                tint = MPAColor.TEXT_PRIMARY.color(),
            )
        }
    }
}

@Composable
private fun DayPickerMonthBar(
    month: YearMonth,
    isPickingYear: Boolean,
    latestMonth: YearMonth,
    onToggleYear: () -> Unit,
    onMove: (Long) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .testTag(TestTags.Editor.DATE_PICKER_MONTH)
                .height(48.dp)
                .clickable(
                    onClickLabel = if (isPickingYear) "달력으로 돌아가기" else "연도 선택",
                    onClick = onToggleYear,
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${month.year}년 ${month.monthValue}월 ${if (isPickingYear) "▴" else "▾"}",
                modifier = Modifier.semantics { contentDescription = "${month.year}년 ${month.monthValue}월" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MPAColor.TEXT_SECONDARY.color(),
            )
        }
        Spacer(Modifier.weight(1f))
        if (!isPickingYear) {
            MonthArrow(R.drawable.ic_chevron_left, "이전 달", true, Modifier.testTag(TestTags.Editor.DATE_PICKER_PREV)) { onMove(-1) }
            MonthArrow(R.drawable.ic_chevron_right, "다음 달", month < latestMonth, Modifier.testTag(TestTags.Editor.DATE_PICKER_NEXT)) { onMove(1) }
        }
    }
}

@Composable
private fun MonthArrow(icon: Int, label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            imageVector = ImageVector.vectorResource(icon),
            contentDescription = label,
            tint = if (enabled) MPAColor.TEXT_PRIMARY.color() else disabledColor(),
        )
    }
}

@Composable
private fun DayPickerYearGrid(selectedYear: Int, latestYear: Int, onSelect: (Int) -> Unit) {
    val years = (FIRST_YEAR..latestYear).toList()
    val firstVisible = (selectedYear - FIRST_YEAR - YEAR_COLUMNS * 2).coerceAtLeast(0)
    LazyVerticalGrid(
        columns = GridCells.Fixed(YEAR_COLUMNS),
        state = rememberLazyGridState(initialFirstVisibleItemIndex = firstVisible),
        modifier = Modifier.height(288.dp),
    ) {
        items(years) { year ->
            val isSelected = year == selectedYear
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) MPAColor.BRAND_PRIMARY.color() else Color.Transparent)
                    .clickable { onSelect(year) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${year}년",
                    fontSize = 15.sp,
                    color = if (isSelected) MPAColor.BRAND_ON_PRIMARY.color() else MPAColor.TEXT_PRIMARY.color(),
                )
            }
        }
    }
}

@Composable
private fun DayPickerMonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDay: LocalDate?,
    entryDays: Set<LocalDate>,
    takenDays: Set<LocalDate>,
    onMove: (Long) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val leading = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val cells: List<LocalDate?> = List(leading) { null } + (1..month.lengthOfMonth()).map(month::atDay)
    var dragTotal by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.pointerInput(month) {
            detectHorizontalDragGestures(
                onDragStart = { dragTotal = 0f },
                onDragEnd = {
                    if (dragTotal < -SWIPE_THRESHOLD) onMove(1)
                    if (dragTotal > SWIPE_THRESHOLD) onMove(-1)
                },
                onHorizontalDrag = { _, amount -> dragTotal += amount },
            )
        },
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                Text(
                    text = firstDayOfWeek.plus(index.toLong()).shortKorean(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    fontSize = 13.sp,
                    color = MPAColor.TEXT_SECONDARY.color(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                (week + List(7 - week.size) { null }).forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f).height(48.dp))
                    } else {
                        DayPickerCell(
                            day = day,
                            isSelected = day == selectedDay,
                            isToday = day == today,
                            isFuture = day > today,
                            hasEntry = day in entryDays,
                            isTaken = day in takenDays,
                            onSelect = onSelect,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayPickerCell(
    day: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    hasEntry: Boolean,
    isTaken: Boolean,
    onSelect: (LocalDate) -> Unit,
) {
    val brand = MPAColor.BRAND_PRIMARY.color()
    val isEnabled = !isFuture && !isTaken
    val label = buildList {
        add("${day.monthValue}월 ${day.dayOfMonth}일")
        if (hasEntry) add("일기 있음")
        if (isTaken) add("선택할 수 없음")
        if (isSelected) add("선택됨")
    }.joinToString(", ")

    Box(
        modifier = Modifier
            .testTag(TestTags.Editor.datePickerDay(day))
            .weight(1f)
            .height(48.dp)
            .clickable(enabled = isEnabled) { onSelect(day) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isSelected) brand else Color.Transparent)
                .then(if (isToday && !isSelected) Modifier.border(1.dp, brand, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = day.dayOfMonth.toString(),
                modifier = Modifier.clearAndSetSemantics { },
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isSelected -> MPAColor.BRAND_ON_PRIMARY.color()
                    !isEnabled -> disabledColor()
                    isToday -> brand
                    else -> MPAColor.TEXT_PRIMARY.color()
                },
            )
        }
        if (hasEntry) {
            val dotColor = when {
                isSelected -> MPAColor.BRAND_ON_PRIMARY.color()
                isTaken -> disabledColor()
                else -> MPAColor.TEXT_TERTIARY.color()
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(4.dp)
                    .background(dotColor, CircleShape),
            )
        }
    }
}

/** Says in words what a blocked day means, so meaning does not rest on color alone. Sits above [취소]·[확인]. */
@Composable
private fun JournalDayTakenHint(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.testTag(TestTags.Editor.DATE_PICKER_HINT),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).background(MPAColor.TEXT_SECONDARY.color(), CircleShape))
        Text(
            "점이 있는 날은 이미 일기가 있어 고를 수 없어요",
            fontSize = 12.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
        )
    }
}

private fun DayOfWeek.shortKorean(): String = getDisplayName(TextStyle.SHORT, Locale.KOREAN)

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(name = "showCalendar")
@Composable
private fun JournalDayPickerDialogPreview() {
    val today = LocalDate.now()
    JournalDayPickerDialog(
        initialDay = today,
        entryDays = setOf(today.minusDays(1), today.minusDays(3), today.minusDays(8)),
        ownDay = null,
        tags = JournalDayPickerTags("preview", "preview.calendar", "preview.confirm", "preview.cancel"),
        onConfirm = {},
        onDismiss = {},
    )
}
