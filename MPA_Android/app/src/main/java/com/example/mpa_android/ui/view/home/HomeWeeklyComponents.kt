package com.example.mpa_android.ui.view.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.R
import com.example.mpa_android.model.HomeAIPhase
import com.example.mpa_android.model.HomeSamples
import com.example.mpa_android.model.HomeWeekDay
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.HomeUiState
import com.example.mpa_android.viewmodel.HomeViewModel
import java.time.format.TextStyle
import java.util.Locale

// ── 3.11 이번 주 요약 ───────────────────────────────────────────────────

@Composable
fun WeeklySummaryCard(state: HomeUiState, actions: HomeActions, modelActions: HomeModelActions) {
    val phase = state.summaryPhase
    AiCard(
        modifier = Modifier
            .testTag(TestTags.AICard.HOME_WEEKLY)
            .clickable(onClick = modelActions.onToggleSummary)
            .semantics { stateDescription = if (state.isSummaryExpanded) "펼쳐짐" else "접힘" },
        isNeutral = phase == HomeAIPhase.Failed || phase == HomeAIPhase.Resting,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AiLabel("이번 주 요약", fontSize = 20, color = MPAColor.TEXT_PRIMARY.color())
                Text(
                    listOf(
                        state.weeklyRangeLine,
                        HomeSamples.WEEKLY_MOOD
                    ).filter { it.isNotEmpty() }.joinToString(" · "),
                    fontSize = 14.sp,
                    color = MPAColor.TEXT_SECONDARY.color(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(TestTags.Home.WEEKLY_SUMMARY_LINE),
                )
            }
            val rotation by animateFloatAsState(
                if (state.isSummaryExpanded) 180f else 0f,
                label = "chevron"
            )
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MPAColor.TEXT_SECONDARY.color(),
                modifier = Modifier.size(28.dp).rotate(rotation),
            )
        }
        if (state.isSummaryExpanded) {
            when (phase) {
                is HomeAIPhase.Loaded -> {
                    Text(
                        phase.text.text,
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        color = MPAColor.TEXT_PRIMARY.color(),
                        modifier = Modifier.testTag(TestTags.AICard.text(TestTags.AICard.HOME_WEEKLY))
                    )
                    HomeSourceRow(TestTags.AICard.HOME_WEEKLY, state.sources(phase.text), actions.onOpenEntry)
                }
                HomeAIPhase.Failed -> {
                    Text(
                        "요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.",
                        fontSize = 15.sp,
                        color = MPAColor.TEXT_SECONDARY.color()
                    )
                    OutlinedButton(
                        modifier = Modifier.testTag(TestTags.AICard.retry(TestTags.AICard.HOME_WEEKLY)),
                        onClick = modelActions.onRetrySummary
                    ) { Text("다시 시도", color = MPAColor.BRAND_PRIMARY.color()) }
                }
                HomeAIPhase.Resting -> Text(
                    "오늘은 쉬어 갈게요",
                    fontSize = 15.sp,
                    color = MPAColor.TEXT_SECONDARY.color()
                )
                else -> HomeSkeleton(lines = 3)
            }
        }
    }
}

@Composable
fun WeekStrip(state: HomeUiState, actions: HomeActions, modelActions: HomeModelActions, modifier: Modifier = Modifier.Companion) {
    Column(
        Modifier.testTag(TestTags.Home.WEEK_STRIP).then(modifier),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "이번 주",
            actionTitle = "캘린더",
            actionTag = TestTags.Home.WEEK_STRIP_CALENDAR,
            onAction = actions.onOpenJournal
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total > 80f) modelActions.onChangeWeek(-1)
                            if (total < -80f) modelActions.onChangeWeek(1)
                        },
                    ) { _, amount -> total += amount }
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            state.weekDays.forEach { day ->
                WeekDayCell(
                    day,
                    Modifier.testTag(TestTags.Home.weekStripDay(day.date)).weight(1f)
                ) {
                    val entry =
                        HomeViewModel.newestFirst(state.entries).firstOrNull { it.day == day.date }
                    if (entry != null) actions.onOpenEntry(entry) else actions.onWrite(
                        day.date,
                        null
                    )
                }
            }
        }
    }
}

/** Today is a filled container (#DCE0F4); future days are dimmed and disabled (3.13). */
@Composable
private fun WeekDayCell(day: HomeWeekDay, modifier: Modifier = Modifier.Companion, onClick: () -> Unit) {
    val weekday = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)
    val dayColor = when {
        day.isToday -> MPAColor.BRAND_ON_CONTAINER.color()
        day.isFuture -> MPAColor.TEXT_TERTIARY.color()
        else -> MPAColor.TEXT_PRIMARY.color()
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (day.isToday) MPAColor.BRAND_CONTAINER.color() else Color.Transparent)
            .clickable(enabled = !day.isFuture, onClick = onClick)
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription =
                    HomeViewModel.dateLine(day.date) + if (day.hasEntry) ", 일기 있음" else ""
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            weekday,
            fontSize = 13.sp,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (day.isToday) MPAColor.BRAND_ON_CONTAINER.color() else MPAColor.TEXT_SECONDARY.color(),
        )
        Text(
            "${day.date.dayOfMonth}",
            fontSize = 20.sp,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            color = dayColor
        )
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (day.hasEntry) MPAColor.BRAND_PRIMARY.color() else Color.Transparent),
        )
    }
}