// [NO AC] Spec: specs/principle/SCREEN_SPEC.md
package com.example.mpa_android.ui.view.principle

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.R
import com.example.mpa_android.TopAppBarModel
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalSamples
import com.example.mpa_android.model.Principle
import com.example.mpa_android.model.principleList
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.PrincipleViewModel
import java.time.LocalDate

private const val PREVIEW_COUNT = 3

/** 원칙 상세 (spec 4). [name] is the keyword, which stays the same after a rename. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrincipleDetailScreen(
    name: String,
    journals: List<Journal>,
    viewModel: PrincipleViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Journal) -> Unit,
    onOpenAll: (String) -> Unit,
    /** Called before the hide, so the list is showing when its Snackbar comes up (4.1). */
    onHidden: () -> Unit,
    dynamicTopAppBar: (TopAppBarModel) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val preferences by viewModel.preferences.collectAsState()
    val principle = remember(journals, preferences, name, today) {
        journals.principleList(preferences, today).firstOrNull { it.name == name }
    }
    var isPinLimitPresented by remember { mutableStateOf(false) }
    var isRenamePresented by remember { mutableStateOf(false) }
    val isPinned = principle?.isPinned == true

    LaunchedEffect(isPinned, principle?.displayName) {
        dynamicTopAppBar(TopAppBarModel(
            title = "",
            scrollBehavior = { TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState()) },
            leadingSection = {
                IconButton(onClick = onBack, modifier = Modifier.testTag(TestTags.PrincipleDetail.BACK)) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_arrow_back),
                        contentDescription = "뒤로",
                        tint = MPAColor.TEXT_PRIMARY.color(),
                    )
                }
            },
            trailingSection = {
                IconButton(
                    onClick = { if (!viewModel.togglePin(name)) isPinLimitPresented = true },
                    modifier = Modifier.testTag(TestTags.PrincipleDetail.PIN),
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(if (isPinned) R.drawable.ic_push_pin else R.drawable.ic_push_pin_outline),
                        contentDescription = if (isPinned) "고정 해제" else "고정",
                        tint = if (isPinned) MPAColor.BRAND_PRIMARY.color() else MPAColor.TEXT_PRIMARY.color(),
                    )
                }
                var isMenuExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { isMenuExpanded = true }, modifier = Modifier.testTag(TestTags.PrincipleDetail.MORE)) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_more_vert),
                            contentDescription = "원칙 더보기",
                            tint = MPAColor.TEXT_PRIMARY.color(),
                        )
                    }
                    DropdownMenu(
                        expanded = isMenuExpanded,
                        onDismissRequest = { isMenuExpanded = false },
                        // Popups are separate windows, so the app root's testTagsAsResourceId does not reach them.
                        modifier = Modifier.semantics { testTagsAsResourceId = true },
                    ) {
                        DropdownMenuItem(
                            modifier = Modifier.testTag(TestTags.PrincipleDetail.MORE_HIDE),
                            text = { Text("숨기기") },
                            onClick = {
                                isMenuExpanded = false
                                onHidden()
                                viewModel.hide(name)
                            },
                        )
                        DropdownMenuItem(
                            modifier = Modifier.testTag(TestTags.PrincipleDetail.MORE_RENAME),
                            text = { Text("이름 바꾸기") },
                            onClick = {
                                isMenuExpanded = false
                                isRenamePresented = true
                            },
                        )
                    }
                }
            },
        ))
    }

    if (principle == null) {
        // Hidden or no longer in the list (an entry was deleted): nothing to show.
        Box(Modifier.testTag(TestTags.PrincipleDetail.SCREEN).fillMaxSize().background(MPAColor.CANVAS.color()), contentAlignment = Alignment.Center) {
            Text("이 원칙은 지금 목록에 없어요", color = MPAColor.TEXT_SECONDARY.color(), modifier = Modifier.testTag(TestTags.PrincipleDetail.NOT_FOUND))
        }
        return
    }

    val entriesById = remember(journals) { journals.associateBy { it.id } }
    val related = principle.relatedEntryIds.mapNotNull { entriesById[it] }
    val weekStarts = remember(today) { Principle.weekStarts(today) }
    var selectedWeek by rememberSaveable(name) { mutableStateOf<Int?>(null) }
    val shown = selectedWeek?.let { index ->
        val start = weekStarts[index]
        related.filter { !it.day.isBefore(start) && it.day.isBefore(start.plusWeeks(1)) }
    } ?: related.take(PREVIEW_COUNT)

    Column(
        modifier = Modifier
            .testTag(TestTags.PrincipleDetail.SCREEN)
            .fillMaxSize()
            .background(MPAColor.CANVAS.color())
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        PrincipleDetailHeader(principle, modifier = Modifier.testTag(TestTags.PrincipleDetail.HEADER))
        PrincipleDetailStats(principle, modifier = Modifier.testTag(TestTags.PrincipleDetail.STATS))
        SectionTitle("최근 ${Principle.WEEK_COUNT}주 등장 횟수")
        PrincipleWeekChart(
            counts = principle.weeklyCounts,
            weekStarts = weekStarts,
            selected = selectedWeek,
            onSelect = { index -> selectedWeek = if (selectedWeek == index) null else index },
            modifier = Modifier.testTag(TestTags.PrincipleDetail.CHART),
        )
        SectionTitle("관련 일기")
        Column(Modifier.testTag(TestTags.PrincipleDetail.RELATED)) {
            if (shown.isEmpty()) {
                Text(
                    "이 주에는 관련 일기가 없어요",
                    fontSize = 15.sp,
                    color = MPAColor.TEXT_SECONDARY.color(),
                    modifier = Modifier.testTag(TestTags.PrincipleDetail.RELATED_EMPTY).padding(vertical = 12.dp),
                )
            }
            shown.forEachIndexed { index, entry ->
                RelatedEntryRow(entry, onClick = { onOpenEntry(entry) }, modifier = Modifier.testTag(TestTags.PrincipleDetail.relatedItem(index + 1)))
            }
        }
        OutlinedButton(onClick = { onOpenAll(name) }, modifier = Modifier.testTag(TestTags.PrincipleDetail.RELATED_SEE_ALL)) {
            Text(
                "${principle.count}편 모두 보기",
                fontWeight = FontWeight.Bold,
                color = MPAColor.BRAND_PRIMARY.color(),
            )
        }
    }

    if (isPinLimitPresented) {
        AlertDialog(
            onDismissRequest = { isPinLimitPresented = false },
            // Dialogs are separate windows, so the app root's testTagsAsResourceId does not reach them.
            modifier = Modifier.testTag(TestTags.PrincipleDetail.PIN_LIMIT_ALERT).semantics { testTagsAsResourceId = true },
            title = { Text("고정은 2개까지 할 수 있어요") },
            text = { Text("다른 원칙의 고정을 풀고 다시 시도해 주세요.") },
            confirmButton = {
                TextButton(onClick = { isPinLimitPresented = false }, modifier = Modifier.testTag(TestTags.PrincipleDetail.PIN_LIMIT_ALERT_CONFIRM)) { Text("확인") }
            },
        )
    }

    if (isRenamePresented) {
        var text by remember { mutableStateOf(principle.displayName) }
        AlertDialog(
            onDismissRequest = { isRenamePresented = false },
            // Dialogs are separate windows, so the app root's testTagsAsResourceId does not reach them.
            modifier = Modifier.testTag(TestTags.PrincipleDetail.RENAME_ALERT).semantics { testTagsAsResourceId = true },
            title = { Text("이름 바꾸기") },
            text = {
                OutlinedTextField(
                    modifier = Modifier.testTag(TestTags.PrincipleDetail.RENAME_ALERT_FIELD),
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(principle.name) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(name, text)
                        isRenamePresented = false
                    },
                    modifier = Modifier.testTag(TestTags.PrincipleDetail.RENAME_ALERT_SAVE),
                ) { Text("저장") }
            },
            dismissButton = {
                TextButton(onClick = { isRenamePresented = false }, modifier = Modifier.testTag(TestTags.PrincipleDetail.RENAME_ALERT_CANCEL)) { Text("취소") }
            },
        )
    }
}

/** 4.2: color circle + serif name, with rank and recency in words. */
@Composable
private fun PrincipleDetailHeader(principle: Principle, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(top = 8.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(principleStageColor(principle.stage)),
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                principle.displayName,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                color = MPAColor.TEXT_PRIMARY.color(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(principle.detailSubtitle, fontSize = 14.sp, color = MPAColor.TEXT_SECONDARY.color())
        }
    }
}

/** 4.4: 처음 등장 / 관련 일기 / 마지막. Not tappable. */
@Composable
private fun PrincipleDetailStats(principle: Principle, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MPAColor.SUNKEN.color())
            .padding(vertical = 14.dp),
    ) {
        listOf(
            Triple(Principle.dayText(principle.firstSeen), "처음 등장", TestTags.PrincipleDetail.STATS_FIRST_SEEN),
            Triple("${principle.count}편", "관련 일기", TestTags.PrincipleDetail.STATS_COUNT),
            Triple(Principle.dayText(principle.lastSeen), "마지막", TestTags.PrincipleDetail.STATS_LAST_SEEN),
        ).forEach { (value, label, tag) ->
            Column(
                modifier = Modifier.testTag(tag).weight(1f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MPAColor.TEXT_PRIMARY.color())
                Text(label, fontSize = 12.sp, color = MPAColor.TEXT_SECONDARY.color())
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = MPAColor.BRAND_PRIMARY.color(),
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
    )
}

/**
 * 4.5: weekly counts for 8 weeks. This week is brand-colored, a zero week is a 2dp floor line.
 * Tapping a bar keeps only that week's entries below; tapping it again clears the filter.
 */
@Composable
private fun PrincipleWeekChart(
    counts: List<Int>,
    weekStarts: List<LocalDate>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxCount = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val maxHeight = 48.dp
    val summary = "최근 ${Principle.WEEK_COUNT}주 동안 ${counts.sum()}번, 이번 주 ${counts.lastOrNull() ?: 0}번"
    Column(modifier.semantics(mergeDescendants = false) { contentDescription = summary }) {
        Row(Modifier.fillMaxWidth()) {
            counts.forEachIndexed { index, count ->
                val isThisWeek = index == counts.lastIndex
                val isSelected = selected == index
                val label = if (isThisWeek) "이번 주" else "${weekStarts[index].monthValue}/${weekStarts[index].dayOfMonth}"
                // Only this week is brand-colored; a filter dims the other weeks instead (same as iOS).
                val barColor = if (isThisWeek) MPAColor.BRAND_PRIMARY.color() else MPAColor.TEXT_TERTIARY.color().copy(alpha = 0.45f)
                Column(
                    modifier = Modifier
                        .testTag(TestTags.PrincipleDetail.chartBar(weekStarts[index]))
                        .weight(1f)
                        .alpha(if (selected != null && !isSelected) 0.35f else 1f)
                        .clickable { onSelect(index) }
                        .clearAndSetSemantics {
                            contentDescription = "$label ${count}번"
                            role = Role.Button
                            this.selected = isSelected
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(maxHeight), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .width(20.dp)
                                .height(if (count == 0) 2.dp else maxHeight * (count.toFloat() / maxCount))
                                .clip(if (count == 0) RoundedCornerShape(1.dp) else RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(if (count == 0) MPAColor.HAIRLINE.color() else barColor),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        maxLines = 1,
                        fontWeight = if (isThisWeek) FontWeight.Bold else FontWeight.Normal,
                        color = if (isThisWeek) MPAColor.BRAND_PRIMARY.color() else MPAColor.TEXT_SECONDARY.color(),
                    )
                }
            }
        }
    }
}

/** 4.6: date + title. Opens the entry. */
@Composable
private fun RelatedEntryRow(entry: Journal, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            Principle.dayText(entry.day),
            fontSize = 14.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.width(80.dp),
        )
        Text(
            entry.displayTitle,
            fontSize = 16.sp,
            color = MPAColor.TEXT_PRIMARY.color(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Preview(name = "detail", showBackground = true)
@Preview(name = "detail-dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPrincipleDetail() {
    val journals = JournalSamples.calendar
    PrincipleDetailScreen(
        name = journals.principleList().firstOrNull()?.name.orEmpty(),
        journals = journals,
        viewModel = PrincipleViewModel.preview(),
        onBack = {},
        onOpenEntry = {},
        onOpenAll = {},
        onHidden = {},
        dynamicTopAppBar = {},
    )
}
