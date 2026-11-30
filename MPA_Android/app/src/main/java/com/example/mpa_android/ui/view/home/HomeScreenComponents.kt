package com.example.mpa_android.ui.view.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.R
import com.example.mpa_android.model.HomeAIPhase
import com.example.mpa_android.model.Journal
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.HomeUiState
import com.example.mpa_android.viewmodel.HomeViewModel

@Composable
fun AiLabel(text: String, fontSize: Int = 15, color: Color = MPAColor.AI_ACCENT.color()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_sparkle),
            contentDescription = null,
            tint = MPAColor.AI_ACCENT.color(),
            modifier = Modifier.size((fontSize - 2).dp),
        )
        Text(text = text, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun SurfaceCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(MPAColor.SURFACE.color())
            .border(1.dp, MPAColor.HAIRLINE.color(), RoundedCornerShape(CARD_RADIUS))
            .padding(CARD_PADDING),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** Lavender AI card. Failure states switch to a neutral surface (Part B 4). */
@Composable
fun AiCard(modifier: Modifier = Modifier, isNeutral: Boolean = false, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(if (isNeutral) MPAColor.SUNKEN.color() else MPAColor.AI_TINT.color())
            .padding(CARD_PADDING)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
fun HomeThumbnail() {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MPAColor.SUNKEN.color()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_image_placeholder_glyph),
            contentDescription = null,
            tint = MPAColor.TEXT_TERTIARY.color(),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun HomeSourceRow(card: String, sources: List<Journal>, onOpen: (Journal) -> Unit) {
    if (sources.isEmpty()) return
    FlowRow(
        verticalArrangement = Arrangement.Center,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("참고한 일기", fontSize = 13.sp, color = MPAColor.TEXT_SECONDARY.color())
        sources.forEachIndexed { index, entry ->
            HomeSourceChip(HomeViewModel.chipDate(entry.day), Modifier.testTag(TestTags.AICard.source(card, index + 1))) { onOpen(entry) }
        }
    }
}

/** "참고한 일기" chip: M3 assist chip shape (radius 8). */
@Composable
private fun HomeSourceChip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = TOUCH_TARGET)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = MPAColor.TEXT_PRIMARY.color(),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MPAColor.SURFACE.color())
                .border(1.dp, MPAColor.HAIRLINE.color(), RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 7.dp),
        )
    }
}

@Composable
fun HomeSkeleton(lines: Int) {
    val alpha by animateFloatAsState(targetValue = 1f, label = "skeleton")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.alpha(alpha)) {
        repeat(lines) { index ->
            Box(
                Modifier
                    .fillMaxWidth(if (index == lines - 1) 0.6f else 1f)
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(MPAColor.AI_ACCENT.color().copy(alpha = 0.12f)),
            )
        }
    }
}

// ── 3.8 나의 원칙 ───────────────────────────────────────────────────────

@Composable
fun HomeTodayOrPromptCard(state: HomeUiState, actions: HomeActions, modelActions: HomeModelActions) {
    val today = state.todayEntry
    if (today != null) {
        HomeTodayPreviewCard(today) { actions.onOpenEntry(today) }
    } else {
        HomePromptCard(state.promptPhase, onWrite = { actions.onWrite(null, it) }, onNext = modelActions.onNextPrompt)
    }
}

@Composable
private fun HomeTodayPreviewCard(entry: Journal, onOpen: () -> Unit) {
    SurfaceCard(Modifier.testTag(TestTags.Home.TODAY_PREVIEW).clickable(onClickLabel = "오늘 일기 열기", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                "오늘의 일기",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MPAColor.TEXT_SECONDARY.color(),
                modifier = Modifier.weight(1f),
            )
            Text(HomeViewModel.timeText(entry.createdAt), fontSize = 14.sp, color = MPAColor.TEXT_TERTIARY.color())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    entry.displayTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    color = MPAColor.TEXT_PRIMARY.color(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.previewText,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = MPAColor.TEXT_SECONDARY.color(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.thumbnail != null) HomeThumbnail()
        }
    }
}

@Composable
private fun HomePromptCard(phase: HomeAIPhase, onWrite: (String) -> Unit, onNext: () -> Unit) {
    SurfaceCard(Modifier.testTag(TestTags.Home.PROMPT).animateContentSize()) {
        AiLabel("오늘의 글감", fontSize = 14)
        val prompt = phase.text?.text
        when {
            prompt != null -> Text(prompt, fontSize = 22.sp, lineHeight = 32.sp, color = MPAColor.TEXT_PRIMARY.color(), modifier = Modifier.testTag(TestTags.Home.PROMPT_TEXT))
            phase == HomeAIPhase.Failed -> Text("질문을 만들지 못했어요.", fontSize = 15.sp, color = MPAColor.TEXT_SECONDARY.color())
            else -> HomeSkeleton(lines = 2)
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The FAB handles plain writing, so the label names this button's role (3.6).
            Button(
                onClick = { prompt?.let(onWrite) },
                enabled = prompt != null,
                modifier = Modifier.testTag(TestTags.Home.PROMPT_WRITE).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MPAColor.BRAND_PRIMARY.color(),
                    contentColor = MPAColor.BRAND_ON_PRIMARY.color(),
                ),
            ) { Text("쓰기", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(
                onClick = onNext,
                enabled = phase != HomeAIPhase.Loading,
                modifier = Modifier.testTag(TestTags.Home.PROMPT_ANOTHER)
            ) {
                Text("다른 질문", fontSize = 16.sp, color = MPAColor.BRAND_PRIMARY.color())
            }
        }
    }
}

@Composable
fun HomeTodayOrDiaryCard(state: HomeUiState, actions: HomeActions) {
    val today = state.todayEntry
    if (today != null) HomeTodayPreviewCard(today) { actions.onOpenEntry(today) } else DiaryTodayCard()
}

/** Android has no button here: the FAB handles writing (3.13). */
@Composable
private fun DiaryTodayCard() {
    SurfaceCard(Modifier.testTag(TestTags.Home.TODAY_CARD)) {
        Text("오늘의 일기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MPAColor.TEXT_SECONDARY.color())
        Text("오늘 하루를 몇 줄로 남겨보세요", fontSize = 22.sp, color = MPAColor.TEXT_PRIMARY.color())
        Text("짧아도 괜찮아요. 오른쪽 아래 ‘쓰기’를 눌러 시작하세요.", fontSize = 15.sp, color = MPAColor.TEXT_SECONDARY.color())
    }
}