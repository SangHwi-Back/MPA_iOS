// [NO AC] Spec: specs/principle/SCREEN_SPEC.md
package com.example.mpa_android.ui.view.principle

import android.content.Context
import android.content.res.Configuration
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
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
import com.example.mpa_android.TopAppBarStyle
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalSamples
import com.example.mpa_android.model.Principle
import com.example.mpa_android.model.PrinciplePreferences
import com.example.mpa_android.model.hiddenPrincipleNames
import com.example.mpa_android.model.principleList
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.PrincipleViewModel
import java.time.LocalDate

/** 원칙 탭 (spec 3). [journals] are the entries the 기록 tab shows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrincipleScreen(
    journals: List<Journal>,
    viewModel: PrincipleViewModel,
    onOpenPrinciple: (String) -> Unit,
    dynamicTopAppBar: (TopAppBarModel) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val preferences by viewModel.preferences.collectAsState()
    val pendingHide by viewModel.pendingHide.collectAsState()
    val principles = remember(journals, preferences, today) { journals.principleList(preferences, today) }
    val hiddenNames = remember(journals, preferences) { journals.hiddenPrincipleNames(preferences) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var isHiddenListPresented by remember { mutableStateOf(false) }
    var isPinLimitPresented by remember { mutableStateOf(false) }

    // 3.1: "일기 12개에서 찾았어요 · 10월 30일 갱신". Until the nightly run exists, the newest entry's day stands in.
    val subtitle = if (journals.size < Principle.MINIMUM_ENTRIES) null else
        "일기 ${journals.size}개에서 찾았어요 · ${Principle.dayText(journals.maxOf { it.day })} 갱신"
    val hiddenCount by rememberUpdatedState(hiddenNames.size)

    LaunchedEffect(subtitle) {
        dynamicTopAppBar(TopAppBarModel(
            title = "원칙",
            subTitle = subtitle,
            style = TopAppBarStyle.LARGE,
            scrollBehavior = { TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState()) },
            leadingSection = {},
            trailingSection = {
                var isMenuExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { isMenuExpanded = true }, modifier = Modifier.testTag(TestTags.Principle.MORE)) {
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
                            modifier = Modifier.testTag(TestTags.Principle.MORE_HIDDEN),
                            text = { Text("숨긴 원칙 보기($hiddenCount)") },
                            enabled = hiddenCount > 0,
                            onClick = {
                                isMenuExpanded = false
                                isHiddenListPresented = true
                            },
                        )
                    }
                }
            },
        ))
    }

    // 3.2 / 4.1: a hide from here or from the detail shows "경청을 숨겼어요 · 실행 취소".
    LaunchedEffect(pendingHide) {
        val name = pendingHide ?: return@LaunchedEffect
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val result = snackbarHostState.showSnackbar(
            message = "${Principle.withObjectParticle(preferences.displayName(name))} 숨겼어요",
            actionLabel = "실행 취소",
            duration = if (accessibility.isTouchExplorationEnabled) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoHide() else viewModel.clearPendingHide()
    }

    Box(Modifier.testTag(TestTags.Principle.SCREEN).fillMaxSize().background(MPAColor.CANVAS.color())) {
        if (journals.size < Principle.MINIMUM_ENTRIES) {
            PrincipleProgressScreen(count = journals.size, modifier = Modifier.testTag(TestTags.Principle.EMPTY).padding(16.dp))
        } else {
            LazyColumn(modifier = Modifier.testTag(TestTags.Principle.CURRENT), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Text(
                        text = "지금의 원칙",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MPAColor.BRAND_PRIMARY.color(),
                        modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                itemsIndexed(principles, key = { _, it -> it.name }) { index, principle ->
                    PrincipleRowScreen(
                        principle = principle,
                        index = index + 1,
                        onClick = { onOpenPrinciple(principle.name) },
                        onTogglePin = { if (!viewModel.togglePin(principle.name)) isPinLimitPresented = true },
                        onHide = { viewModel.hide(principle.name) },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            // Above the new-entry FAB the scaffold keeps on this tab (3.4).
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
        ) { data ->
            Snackbar(
                modifier = Modifier.testTag(TestTags.Principle.UNDO_TOAST),
                shape = RoundedCornerShape(8.dp),
                action = data.visuals.actionLabel?.let { label ->
                    {
                        TextButton(
                            onClick = { data.performAction() },
                            modifier = Modifier.testTag(TestTags.Principle.UNDO_TOAST_UNDO),
                            colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
                        ) { Text(label) }
                    }
                },
            ) { Text(data.visuals.message) }
        }
    }

    if (isPinLimitPresented) {
        AlertDialog(
            onDismissRequest = { isPinLimitPresented = false },
            // Dialogs are separate windows, so the app root's testTagsAsResourceId does not reach them.
            modifier = Modifier.testTag(TestTags.Principle.PIN_LIMIT_ALERT).semantics { testTagsAsResourceId = true },
            title = { Text("고정은 2개까지 할 수 있어요") },
            text = { Text("다른 원칙의 고정을 풀고 다시 시도해 주세요.") },
            confirmButton = {
                TextButton(onClick = { isPinLimitPresented = false }, modifier = Modifier.testTag(TestTags.Principle.PIN_LIMIT_ALERT_CONFIRM)) { Text("확인") }
            },
        )
    }

    if (isHiddenListPresented) {
        ModalBottomSheet(onDismissRequest = { isHiddenListPresented = false }) {
            // Sheets are separate windows, so the app root's testTagsAsResourceId does not reach them.
            Column(Modifier.testTag(TestTags.Principle.HIDDEN_LIST).semantics { testTagsAsResourceId = true }.padding(bottom = 24.dp)) {
                Text(
                    "숨긴 원칙",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MPAColor.TEXT_PRIMARY.color(),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                if (hiddenNames.isEmpty()) {
                    Text(
                        "숨긴 원칙이 없어요",
                        color = MPAColor.TEXT_SECONDARY.color(),
                        modifier = Modifier.testTag(TestTags.Principle.HIDDEN_LIST_EMPTY).padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                hiddenNames.forEachIndexed { index, name ->
                    Row(
                        modifier = Modifier.testTag(TestTags.Principle.hiddenListItem(index + 1)).fillMaxWidth().padding(start = 20.dp, end = 8.dp).height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            preferences.displayName(name),
                            fontSize = 16.sp,
                            color = MPAColor.TEXT_PRIMARY.color(),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { viewModel.unhide(name) },
                            modifier = Modifier.testTag(TestTags.Principle.hiddenListItemUnhide(index + 1)),
                        ) { Text("다시 보이기") }
                    }
                }
            }
        }
    }
}

/** One row of "지금의 원칙" (3.2). Android has no frequency bar: the row width goes to the ⋮ button. */
@Composable
private fun PrincipleRowScreen(
    principle: Principle,
    index: Int,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onHide: () -> Unit,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .testTag(TestTags.Principle.currentItem(index))
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${principle.rank}",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.width(24.dp).semantics { contentDescription = "${principle.rank}위" },
        )
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(principleStageColor(principle.stage))
                .semantics { contentDescription = principle.recencyText },
        )
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = principle.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MPAColor.TEXT_PRIMARY.color(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (principle.isPinned) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_push_pin),
                        contentDescription = "고정됨",
                        tint = MPAColor.BRAND_PRIMARY.color(),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = principle.rowSubtitle,
                fontSize = 13.sp,
                color = MPAColor.TEXT_SECONDARY.color(),
            )
        }
        Box {
            IconButton(onClick = { isMenuExpanded = true }, modifier = Modifier.testTag(TestTags.Principle.currentItemMenu(index))) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_more_vert),
                    contentDescription = "${principle.displayName} 더보기",
                    tint = MPAColor.TEXT_SECONDARY.color(),
                )
            }
            DropdownMenu(
                expanded = isMenuExpanded,
                onDismissRequest = { isMenuExpanded = false },
                // Popups are separate windows, so the app root's testTagsAsResourceId does not reach them.
                modifier = Modifier.semantics { testTagsAsResourceId = true },
            ) {
                DropdownMenuItem(
                    modifier = Modifier.testTag(TestTags.Principle.currentItemPin(index)),
                    text = { Text(if (principle.isPinned) "고정 해제" else "고정") },
                    onClick = {
                        isMenuExpanded = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    modifier = Modifier.testTag(TestTags.Principle.currentItemHide(index)),
                    text = { Text("숨기기") },
                    onClick = {
                        isMenuExpanded = false
                        onHide()
                    },
                )
            }
        }
    }
}

/** 3.4: fewer than 3 entries. Same progress (n / 3) and wording as 오늘. */
@Composable
private fun PrincipleProgressScreen(count: Int, modifier: Modifier = Modifier) {
    val threshold = Principle.MINIMUM_ENTRIES
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MPAColor.SURFACE.color())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "일기가 3개 이상 쌓이면\n원칙을 찾아드려요",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = MPAColor.TEXT_PRIMARY.color(),
        )
        Row(
            modifier = Modifier.testTag(TestTags.Principle.EMPTY_PROGRESS).semantics(mergeDescendants = true) { contentDescription = "원칙 분석까지 $count / $threshold" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(threshold) { index ->
                Box(
                    Modifier
                        .size(width = 28.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(if (index < count) MPAColor.BRAND_PRIMARY.color() else MPAColor.SUNKEN.color()),
                )
            }
            Text("$count / $threshold", fontSize = 14.sp, color = MPAColor.TEXT_SECONDARY.color())
        }
    }
}

/** Recency stage → principle scale (same as the home bubbles). */
@Composable
internal fun principleStageColor(stage: Int): Color = listOf(
    MPAColor.PRINCIPLE_1,
    MPAColor.PRINCIPLE_2,
    MPAColor.PRINCIPLE_3,
    MPAColor.PRINCIPLE_4,
    MPAColor.PRINCIPLE_5,
)[stage.coerceIn(0, Principle.STAGE_COUNT - 1)].color()

@Preview(name = "principle", showBackground = true)
@Preview(name = "principle-dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPrinciple() {
    val journals = JournalSamples.calendar
    val pinned = journals.principleList().getOrNull(1)?.name
    PrincipleScreen(
        journals = journals,
        viewModel = PrincipleViewModel.preview(PrinciplePreferences(pinned = listOfNotNull(pinned))),
        onOpenPrinciple = {},
        dynamicTopAppBar = {},
    )
}

@Preview(name = "principle-empty", showBackground = true)
@Composable
private fun PreviewPrincipleEmpty() {
    PrincipleScreen(
        journals = JournalSamples.calendar.take(1),
        viewModel = PrincipleViewModel.preview(),
        onOpenPrinciple = {},
        dynamicTopAppBar = {},
    )
}
