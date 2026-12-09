// [NO AC] Spec: specs/home/SCREEN_SPEC.md

package com.example.mpa_android.ui.view.home

import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.homeWarningText
import com.example.mpa_android.model.homeWarningLabel
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mpa_android.R
import com.example.mpa_android.TopAppBarModel
import com.example.mpa_android.TopAppBarStyle
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIFeedback
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.HomeAIPhase
import com.example.mpa_android.model.HomeAIStatus
import com.example.mpa_android.model.HomeLayout
import com.example.mpa_android.model.HomeSamples
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalSamples
import com.example.mpa_android.model.homeAlertMessage
import com.example.mpa_android.model.homeAlertTitle
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.ui.view.WRITE_FAB_RESERVED_HEIGHT
import com.example.mpa_android.ui.view.journal.JournalHelpResourceCard
import com.example.mpa_android.viewmodel.HomeUiState
import com.example.mpa_android.viewmodel.HomeViewModel
import kotlinx.coroutines.delay
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

val GUTTER = 20.dp
val CARD_RADIUS = 24.dp
val CARD_PADDING = 20.dp
val TOUCH_TARGET = 48.dp
val BUBBLE_AREA_HEIGHT = 240.dp

/** Callbacks from 오늘 to the rest of the app. */
data class HomeActions(
    val onWrite: (date: LocalDate?, prompt: String?) -> Unit = { _, _ -> },
    val onOpenEntry: (Journal) -> Unit = {},
    val onOpenPrinciples: () -> Unit = {},
    val onOpenJournal: () -> Unit = {},
    val onConnectKey: () -> Unit = {},
)

/** Callbacks into [HomeViewModel]. */
data class HomeModelActions(
    val onFeedback: (AIFeedback) -> Unit = {},
    val onRegenerateAdvice: () -> Unit = {},
    val onRetryAdvice: () -> Unit = {},
    val onNextPrompt: () -> Unit = {},
    val onToggleSummary: () -> Unit = {},
    val onRetrySummary: () -> Unit = {},
    val onAlertPresented: (Boolean) -> Unit = {},
    val onChangeWeek: (Int) -> Unit = {},
)

// ── Root ──────────────────────────────────────────────────────────────

/*
 # uitest
 ## 개요
 - HomeScreen 은 오늘 탭의 화면. 공용 상단 바에 인사·날짜·AI 경고 버튼을 넘기고, 본문은 HomeContent 가 그린다
 - 폰과 태블릿, 세로와 가로 모두 같은 한 칸 배치를 쓴다 (iOS 의 사이드바 같은 분기가 없다)
 ## 용어 정리
 - 준비 상태 (테스트 실행 인자로 만든다)
   - `[빈 상태]` : 일기 0개
 - `AI 경고 버튼` : `home.aiWarningButton`. AI 를 쓸 수 없을 때만 상단 바에 보인다
 - `새 일기 버튼` : `home.newJournalButton`. 오늘 탭에서만 태그가 붙는 공용 FAB
 ## 테스트할 요소
 - 공통: `home.screen` 과 `home.newJournalButton` 이 보인다
 - 폰 가로로 돌리면: `home.screen` 과 `home.newJournalButton` 이 그대로 보인다
 - [일기 앱] 공통: `home.aiWarningButton` 을 누르면 알림이 뜨고, 알림의 확인 버튼을 누르면 알림이 사라진다
 - [빈 상태] 공통: 시나리오 "새 일기 작성"
   1. `home.empty` 가 보인다
   2. `home.newJournalButton` 을 누르면 `editor.screen` 이 보인다
   3. `editor.title`, `editor.body` 에 아무 내용이나 입력하고, 입력한 내용과 `editor.date` 내용을 기억해 놓은 뒤 `editor.done` 을 누른다
   4. `home.recent.item.1` 혹은 `home.todayPreview` 이 보인다
   5. `home.recent.item.1` 혹은 `home.todayPreview` 을 누르면 `detail.screen` 이 보인다. `detail.edit` 을 누르면 `editor.screen` 이 보인다. 기억해 놓은 내용이 `editor.title`, `editor.body`, `editor.date` 에 정확히 들어있는지 확인한다.
   6. `editor.close` 누른 후 `home.newJournalButton` 을 누르면 `editor.screen` 이 보인다. 기억해 놓은 내용이 `editor.title`, `editor.body`, `editor.date` 에 정확히 들어있는지 확인한다.
 ## 제외
 - 인사·날짜: 모든 탭이 같이 쓰는 상단 바(MainActivity)의 제목이라 홈 전용 태그가 없음
 - 알림의 API 키 연결 버튼: 설정 화면으로 넘어가는 동작이라 그 화면의 태그가 생긴 뒤에 추가
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    aiConnection: AIConnectionState,
    actions: HomeActions,
    dynamicTopAppBar: (model: TopAppBarModel) -> Unit,
    onFabExpandedChange: (Boolean) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(aiConnection) { viewModel.setAIStatus(HomeAIStatus.from(aiConnection)) }

    // Large title "좋은 아침이에요" with the date as the M3 subtitle (3.2). Actions hold only the warning (3.12).
    val isAIAvailable = state.aiStatus.isAvailable
    LaunchedEffect(state.greeting, state.dateLine, isAIAvailable) {
        dynamicTopAppBar(
            TopAppBarModel(
                title = state.greeting,
                subTitle = state.dateLine,
                style = TopAppBarStyle.LARGE,
                scrollBehavior = { TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState()) },
                leadingSection = {},
                trailingSection = {
                    AnimatedVisibility(visible = state.showsWarning, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                        HomeWarningButton(state.aiException) { viewModel.setAlertPresented(true) }
                    }
                },
            ),
        )
    }

    HomeContent(
        state = state,
        actions = actions,
        modelActions = HomeModelActions(
            onFeedback = viewModel::toggleFeedback,
            onRegenerateAdvice = {
                /** ↻: back to the loading state, then a new advice (3.5). */
                viewModel.generateAdvice()
                                 },
            onRetryAdvice = viewModel::generateAdvice,
            onNextPrompt = viewModel::nextPrompt,
            onToggleSummary = viewModel::toggleSummary,
            onRetrySummary = viewModel::generateSummary,
            onAlertPresented = viewModel::setAlertPresented,
            onChangeWeek = viewModel::changeWeek,
        ),
        onFabExpandedChange = onFabExpandedChange,
    )
}

/**
 * 3.12: a failed call or a rejected key shows why (text capsule or icon circle); no AI shows the warning icon.
 * The visible shape is 40dp; the touch target stays 48dp.
 */
@Composable
private fun HomeWarningButton(exception: AIChatException?, onClick: () -> Unit) {
    if (exception == null) {
        HomeUnavailableWarningButton(onClick)
        return
    }
    val background = when (exception) {
        is AIChatException.InvalidKey -> MPAColor.DANGER
        is AIChatException.Failed -> MPAColor.DANGER
        is AIChatException.QuotaExceeded -> MPAColor.WARNING
        is AIChatException.Offline -> MPAColor.TEXT_PRIMARY
        is AIChatException.Blocked -> MPAColor.TEXT_PRIMARY
    }.color()
    val content = MPAColor.ON_STATUS.color()
    val text = exception.homeWarningText
    Box(
        modifier = Modifier
            .testTag(TestTags.Home.AI_WARNING_BUTTON)
            .defaultMinSize(minWidth = TOUCH_TARGET, minHeight = TOUCH_TARGET)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = exception.homeWarningLabel
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(40.dp)
                .then(if (text == null) Modifier.width(40.dp) else Modifier)
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = if (text == null) 0.dp else 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (text != null) {
                Text(text, color = content, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } else {
                val icon = when (exception) {
                    is AIChatException.Failed -> R.drawable.ic_warning_close
                    is AIChatException.Blocked -> R.drawable.ic_chat_off
                    else -> R.drawable.ic_network_off
                }
                Icon(
                    imageVector = ImageVector.vectorResource(icon),
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeUnavailableWarningButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier
        .testTag(TestTags.Home.AI_WARNING_BUTTON)
        .size(TOUCH_TARGET)) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_alert_button),
            contentDescription = "AI 경고",
            tint = Color.Unspecified,
            modifier = Modifier.size(40.dp),
        )
    }
}

/*
 # uitest
 ## 개요
 - HomeScreen 의 본문. 일기 개수와 AI 사용 가능 여부에 따라 `첫 실행`, `일기 앱`, `AI 초기`, `AI 전체` 중 한 상태를 보여준다
 ## 용어 정리
 - 준비 상태 (테스트 실행 인자로 만든다. iOS 와 같은 이름을 쓴다)
   - `[빈 상태]` : 일기 0개
   - `[일기 앱]` : AI 사용 불가, 일기 3개, 오늘 일기 없음
   - `[일기 앱·오늘 씀]` : AI 사용 불가, 오늘 일기를 포함한 일기 3개
   - `[AI 초기]` : AI 사용 가능, 일기 1개, 오늘 일기 없음
   - `[AI 전체]` : AI 사용 가능, 이번 주 일기를 포함한 일기 3개 이상, 오늘 일기 없음
 - `첫 실행` : `home.empty` 와 예시 질문 `home.empty.example.[1번부터 시작하는 번호]` 가 있는 상태. AI 를 쓸 수 있으면 `home.privacyNote` 도 보인다
 - `일기 앱` : `home.weekStrip`, `home.recent` 가 있는 상태. 오늘 일기가 없으면 `home.todayCard`, 있으면 `home.todayPreview` 가 보인다
 - `AI 초기` : `ai.card.homeAdvice`, `home.prompt`, `home.principles.progress` 가 있는 상태
 - `AI 전체` : `ai.card.homeAdvice`, `home.prompt`, `home.principles` 가 있고 `home.principles.progress` 는 없는 상태. 이번 주 일기가 있으면 `ai.card.homeWeekly` 가 보인다
 ## 테스트할 요소
 - [빈 상태] 공통: `home.empty`, `home.empty.example.1` 이 보이고 `home.recent`, `ai.card.homeAdvice` 는 없다
 - [일기 앱] 공통: `home.todayCard`, `home.weekStrip`, `home.recent.item.1` 이 보이고 `ai.card.homeAdvice` 는 없다
 - [일기 앱·오늘 씀] 공통: `home.todayPreview` 가 보이고 `home.todayCard` 는 없다
 - [AI 초기] 공통: `ai.card.homeAdvice`, `home.prompt`, `home.principles.progress` 가 보이고 `home.aiWarningButton` 은 없다
 - [AI 전체] 공통: `ai.card.homeAdvice`, `home.principles`, `ai.card.homeWeekly` 가 보이고 `home.principles.progress` 는 없다
 ## 제외
 - 다른 화면으로 넘어가는 동작 (예시 질문, 글감 쓰기, 최근 기록 항목, 주간 스트립 날짜를 눌렀을 때 에디터·상세가 열리는지): 에디터·상세 화면의 태그가 아직 없음
 - AI 카드 안의 내용과 버튼 (조언 문구, 출처 칩, 피드백·다시 생성): 생성 결과에 따라 달라짐. 표시 여부는 위 상태 케이스에서, 값은 Unit 테스트에서 확인
 */

@Composable
private fun HomeContent(
    state: HomeUiState,
    actions: HomeActions,
    modelActions: HomeModelActions,
    onFabExpandedChange: (Boolean) -> Unit = {},
    showsHeader: Boolean = false,
) {
    val scrollState = rememberScrollState()
    // The FAB shrinks to its icon while scrolling down and expands again on the way up (3.1).
    LaunchedEffect(scrollState) {
        var previous = scrollState.value
        snapshotFlow { scrollState.value }.collect { value ->
            if (value != previous) onFabExpandedChange(value < previous || value == 0)
            previous = value
        }
    }

    Column(
        modifier = Modifier
            .testTag(TestTags.Home.SCREEN)
            .fillMaxSize()
            .background(MPAColor.CANVAS.color())
            .verticalScroll(scrollState)
            .padding(horizontal = GUTTER)
            .padding(top = 8.dp, bottom = 120.dp + WRITE_FAB_RESERVED_HEIGHT),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Previews draw the large title themselves; in the app it is the top app bar.
        if (showsHeader) HomePreviewHeader(state)
        when (state.layout) {
            HomeLayout.FIRST_RUN -> HomeFirstRun(state, actions)
            HomeLayout.EARLY -> {
                AdviceCard(state, actions, modelActions)
                HomeTodayOrPromptCard(state, actions, modelActions)
                PrincipleProgress(state.entries.size, Modifier.padding(top = 16.dp))
            }
            HomeLayout.FULL -> {
                AdviceCard(state, actions, modelActions)
                HomeTodayOrPromptCard(state, actions, modelActions)
                PrinciplesSection(state, actions, Modifier.padding(top = 24.dp))
                if (state.showsWeeklySummary) WeeklySummaryCard(state, actions, modelActions)
            }
            HomeLayout.DIARY -> {
                HomeTodayOrDiaryCard(state, actions)
                WeekStrip(state, actions, modelActions, Modifier.padding(top = 16.dp))
                RecentSection(state.recentEntries, actions, Modifier.padding(top = 16.dp))
            }
        }
    }

    val exception = state.aiException
    val reason = (state.aiStatus as? HomeAIStatus.Unavailable)?.reason
    if (state.isAlertPresented && exception != null) {
        HomeChatFailureAlert(
            exception,
            onDismiss = { modelActions.onAlertPresented(false) },
            onCheckKey = {
                modelActions.onAlertPresented(false)
                actions.onConnectKey()
            },
        )
    } else if (state.isAlertPresented && reason != null) {
        HomeAIAlert(
            reason = reason,
            onDismiss = { modelActions.onAlertPresented(false) },
            onConnectKey = {
                modelActions.onAlertPresented(false)
                actions.onConnectKey()
            },
        )
    }
}

/** Stand-in for the large top app bar in previews (title + subtitle, warning action). */
@Composable
private fun HomePreviewHeader(state: HomeUiState) {
    Column {
        Row(Modifier
            .fillMaxWidth()
            .height(56.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (state.showsWarning) HomeWarningButton(state.aiException) {}
        }
        Text(
            text = state.greeting,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = MPAColor.TEXT_PRIMARY.color(),
        )
        Text(
            text = state.dateLine,
            fontSize = 16.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
        )
    }
}

// ── Shared pieces ───────────────────────────────────────────────────────

@Composable
fun SectionHeader(title: String, subtitle: String? = null, actionTitle: String? = null, actionTag: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MPAColor.TEXT_PRIMARY.color(),
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(text = subtitle, fontSize = 15.sp, color = MPAColor.TEXT_SECONDARY.color())
            }
        }
        if (actionTitle != null) {
            TextButton(onClick = onAction, modifier = if (actionTag != null) Modifier.testTag(actionTag) else Modifier) {
                Text(actionTitle, fontSize = 16.sp, color = MPAColor.BRAND_PRIMARY.color())
            }
        }
    }
}

/** Word-by-word fade in (Part B 2, 120 ms per word). Screen readers get the full text at once. */
@Composable
private fun RevealText(modifier: Modifier = Modifier, text: String, revealsByWord: Boolean, fontSize: Int = 18) {
    val words = remember(text) { text.split(" ") }
    var visible by remember(text) { mutableIntStateOf(if (revealsByWord) 0 else Int.MAX_VALUE) }
    LaunchedEffect(text, revealsByWord) {
        if (!revealsByWord) { visible = Int.MAX_VALUE; return@LaunchedEffect }
        for (count in 1..words.size) {
            delay(120.milliseconds)
            visible = count
        }
    }
    val annotated: AnnotatedString = buildAnnotatedString {
        words.forEachIndexed { index, word ->
            val part = if (index == 0) word else " $word"
            if (index < visible) append(part) else withStyle(SpanStyle(color = Color.Transparent)) { append(part) }
        }
    }
    SelectionContainer {
        Text(
            text = annotated,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.6).sp,
            color = MPAColor.TEXT_PRIMARY.color(),
            modifier = modifier.semantics { contentDescription = text },
        )
    }
}

@Composable
private fun FeedbackIcon(iconRes: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.size(TOUCH_TARGET)) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = label,
            tint = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.size(26.dp),
        )
    }
}

// ── 3.3 오늘의 조언 ─────────────────────────────────────────────────────

@Composable
private fun AdviceCard(state: HomeUiState, actions: HomeActions, modelActions: HomeModelActions) {
    val context = LocalContext.current
    val view = LocalView.current
    val phase = state.advicePhase
    when {
        state.isSensitive -> JournalHelpResourceCard(
            modifier = Modifier.testTag(TestTags.AI.HELP_CARD),
            onCall = { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:109".toUri())) },
            onOpenResources = {},
        )
        state.aiStatus is HomeAIStatus.KeyError -> AiCard(modifier = Modifier.testTag(TestTags.AICard.HOME_ADVICE), isNeutral = true) {
            Text("내 API 키를 확인해 주세요", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MPAColor.TEXT_PRIMARY.color())
            Text(
                "Gemini가 키를 받지 않았어요. 키가 만료됐거나 올바르지 않을 수 있어요.",
                fontSize = 15.sp,
                color = MPAColor.TEXT_SECONDARY.color(),
            )
            OutlinedButton(modifier = Modifier.testTag(TestTags.AICard.checkKey(TestTags.AICard.HOME_ADVICE)), onClick = actions.onConnectKey) { Text("키 확인", color = MPAColor.BRAND_PRIMARY.color()) }
        }
        phase == HomeAIPhase.Failed -> AiCard(modifier = Modifier.testTag(TestTags.AICard.HOME_ADVICE), isNeutral = true) {
            Text("조언을 만들지 못했어요. 잠시 후 다시 시도해 주세요.", fontSize = 15.sp, color = MPAColor.TEXT_SECONDARY.color())
            OutlinedButton(modifier = Modifier.testTag(TestTags.AICard.retry(TestTags.AICard.HOME_ADVICE)), onClick = modelActions.onRetryAdvice) { Text("다시 시도", color = MPAColor.BRAND_PRIMARY.color()) }
        }
        phase == HomeAIPhase.Resting -> AiCard(modifier = Modifier.testTag(TestTags.AICard.HOME_ADVICE), isNeutral = true) {
            Text("오늘은 쉬어 갈게요", fontSize = 15.sp, color = MPAColor.TEXT_SECONDARY.color())
        }
        else -> AiCard(modifier = Modifier.testTag(TestTags.AICard.HOME_ADVICE)) {
            AiLabel("오늘의 조언")
            val text = phase.text
            if (text == null) {
                HomeSkeleton(lines = 3)
                Text("기기에서 만드는 중…", fontSize = 12.sp, color = MPAColor.TEXT_SECONDARY.color())
            } else {
                RevealText(Modifier.testTag(TestTags.AICard.text(TestTags.AICard.HOME_ADVICE)), text.text, state.revealsAdviceByWord)
                HomeSourceRow(TestTags.AICard.HOME_ADVICE, state.sources(text), actions.onOpenEntry)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = text.engine.sourceLabel,
                        fontSize = 12.sp,
                        color = MPAColor.TEXT_SECONDARY.color(),
                        modifier = Modifier
                            .testTag(TestTags.AICard.sourceLabel(TestTags.AICard.HOME_ADVICE))
                            .weight(1f),
                    )
                    val confirm = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    }
                    // Picking one hides the other (Part B 3).
                    if (text.feedback != AIFeedback.NOT_HELPFUL) {
                        FeedbackIcon(
                            if (text.feedback == AIFeedback.HELPFUL) R.drawable.ic_thumb_up_filled else R.drawable.ic_thumb_up,
                            "도움됨",
                            Modifier.testTag(TestTags.AICard.feedbackUp(TestTags.AICard.HOME_ADVICE)),
                        ) { confirm(); modelActions.onFeedback(AIFeedback.HELPFUL) }
                    }
                    if (text.feedback != AIFeedback.HELPFUL) {
                        FeedbackIcon(
                            if (text.feedback == AIFeedback.NOT_HELPFUL) R.drawable.ic_thumb_down_filled else R.drawable.ic_thumb_down,
                            "도움 안 됨",
                            Modifier.testTag(TestTags.AICard.feedbackDown(TestTags.AICard.HOME_ADVICE)),
                        ) { confirm(); modelActions.onFeedback(AIFeedback.NOT_HELPFUL) }
                    }
                    FeedbackIcon(R.drawable.ic_refresh, "다시 생성", Modifier.testTag(TestTags.AICard.regenerate(TestTags.AICard.HOME_ADVICE)), modelActions.onRegenerateAdvice)
                }
                if (text.feedback == AIFeedback.NOT_HELPFUL) {
                    TextButton(modifier = Modifier.testTag(TestTags.AICard.moreAdvice(TestTags.AICard.HOME_ADVICE)), onClick = modelActions.onRegenerateAdvice) {
                        Text("다른 조언 보기", fontWeight = FontWeight.SemiBold, color = MPAColor.BRAND_PRIMARY.color())
                    }
                }
            }
        }
    }
}

@Composable
private fun PrinciplesSection(state: HomeUiState, actions: HomeActions, modifier: Modifier = Modifier) {
    Column(Modifier
        .testTag(TestTags.Home.PRINCIPLES)
        .then(modifier), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(
            title = "나의 원칙",
            subtitle = "일기 ${state.entries.size}개에서 찾았어요",
            actionTitle = "전체 보기",
            actionTag = TestTags.Home.PRINCIPLES_SEE_ALL,
            onAction = actions.onOpenPrinciples,
        )
        BubbleCloud(state.principles, actions.onOpenEntry)
        BubbleLegend(Modifier
            .testTag(TestTags.Home.PRINCIPLES_LEGEND)
            .align(Alignment.CenterHorizontally))
    }
}

// ── 3.9 원칙 진행 표시 ─────────────────────────────────────────────────

@Composable
private fun PrincipleProgress(count: Int, modifier: Modifier = Modifier) {
    val threshold = HomeViewModel.PRINCIPLE_THRESHOLD
    val hairline = MPAColor.HAIRLINE.color()
    Column(Modifier
        .testTag(TestTags.Home.PRINCIPLES)
        .then(modifier), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(title = "나의 원칙")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CARD_RADIUS))
                .drawDashedBorder(hairline)
                .padding(CARD_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            val p1 = MPAColor.PRINCIPLE_1.color()
            val p3 = MPAColor.PRINCIPLE_3.color()
            val tertiary = MPAColor.TEXT_TERTIARY.color()
            Canvas(Modifier.size(64.dp)) {
                drawCircle(p1, radius = 20.dp.toPx(), center = Offset(22.dp.toPx(), 38.dp.toPx()), style = Stroke(2.dp.toPx()))
                drawCircle(p3, radius = 11.dp.toPx(), center = Offset(48.dp.toPx(), 18.dp.toPx()), style = Stroke(2.dp.toPx()))
                drawCircle(
                    tertiary, radius = 8.dp.toPx(), center = Offset(52.dp.toPx(), 54.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "일기가 3개 이상 쌓이면\n원칙을 찾아드려요",
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = MPAColor.TEXT_PRIMARY.color(),
                )
                Row(
                    modifier = Modifier
                        .testTag(TestTags.Home.PRINCIPLES_PROGRESS)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "원칙 분석까지 $count / $threshold"
                            progressBarRangeInfo =
                                ProgressBarRangeInfo(count.toFloat(), 0f..threshold.toFloat(), threshold)
                        },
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
    }
}

/** Dashed outline for the empty principle card. */
private fun Modifier.drawDashedBorder(color: Color): Modifier = drawBehind {
    drawRoundRect(
        color = color,
        style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
        cornerRadius = CornerRadius(CARD_RADIUS.toPx()),
    )
}

@Composable
private fun RecentSection(entries: List<Journal>, actions: HomeActions, modifier: Modifier = Modifier) {
    Column(Modifier
        .testTag(TestTags.Home.RECENT)
        .then(modifier)) {
        SectionHeader(title = "최근 기록", actionTitle = "모두 보기", actionTag = TestTags.Home.RECENT_SEE_ALL, onAction = actions.onOpenJournal)
        entries.forEachIndexed { index, entry ->
            RecentRow(entry, Modifier.testTag(TestTags.Home.recentItem(index + 1))) { actions.onOpenEntry(entry) }
            if (index < entries.lastIndex) HorizontalDivider(color = MPAColor.HAIRLINE.color())
        }
    }
}

/** Date block + title + 2-line body + thumbnail. No keyword chips (3.13). */
@Composable
private fun RecentRow(entry: Journal, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${entry.day.dayOfMonth}", fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = MPAColor.TEXT_PRIMARY.color())
            Text(entry.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN), fontSize = 13.sp, color = MPAColor.TEXT_SECONDARY.color())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.displayTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MPAColor.TEXT_PRIMARY.color(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(entry.previewText, fontSize = 15.sp, lineHeight = 22.sp, color = MPAColor.TEXT_SECONDARY.color(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (entry.thumbnail != null) HomeThumbnail()
    }
}

// ── 3.12 AI 경고 ───────────────────────────────────────────────────────

/** M3 AlertDialog: warning icon, centered title, 확인 rightmost. Scrim tap and back dismiss it. */
@Composable
private fun HomeAIAlert(reason: AIUnavailableReason, onDismiss: () -> Unit, onConnectKey: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_alert_dialog),
                contentDescription = null,
                tint = MPAColor.WARNING_TEXT.color(),
            )
        },
        title = { Text(reason.homeAlertTitle, textAlign = TextAlign.Center) },
        text = { Text(reason.homeAlertMessage, color = MPAColor.TEXT_SECONDARY.color()) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인", color = MPAColor.BRAND_PRIMARY.color()) } },
        dismissButton = { TextButton(onClick = onConnectKey) { Text("API 키 연결", color = MPAColor.BRAND_PRIMARY.color()) } },
        containerColor = MPAColor.CONTAINER.color(),
    )
}

/** A failed call or a rejected key (3.12): one line and [확인]; an invalid key adds [키 확인]. */
@Composable
private fun HomeChatFailureAlert(exception: AIChatException, onDismiss: () -> Unit, onCheckKey: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_alert_dialog),
                contentDescription = null,
                tint = MPAColor.WARNING_TEXT.color(),
            )
        },
        text = { Text(exception.homeAlertMessage, color = MPAColor.TEXT_SECONDARY.color()) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인", color = MPAColor.BRAND_PRIMARY.color()) } },
        dismissButton = if (exception is AIChatException.InvalidKey) {
            { TextButton(onClick = onCheckKey) { Text("키 확인", color = MPAColor.BRAND_PRIMARY.color()) } }
        } else {
            null
        },
        containerColor = MPAColor.CONTAINER.color(),
    )
}

// ── Previews ───────────────────────────────────────────────────────────

private val PREVIEW_NOW: LocalDateTime = LocalDateTime.of(2026, 10, 30, 8, 12)

private fun previewText(text: String, sources: List<Journal>) = AIText(
    text = text,
    engine = AIEngine.GEMINI_NANO,
    generatedAt = Instant.parse("2026-10-29T23:12:00Z"),
    sourceJournalIds = sources.map { it.id },
)

private fun previewState(
    entries: List<Journal>,
    status: HomeAIStatus = HomeAIStatus.Available(AIEngine.GEMINI_NANO),
    isAlertPresented: Boolean = false,
    chatFailure: AIChatException? = null,
): HomeUiState {
    val isShort = entries.size < HomeViewModel.PRINCIPLE_THRESHOLD
    val sources = if (isShort) entries.sortedBy { it.day } else entries.filter { it.day.dayOfMonth in setOf(20, 27) }
    return HomeUiState(
        entries = entries,
        aiStatus = status,
        now = PREVIEW_NOW,
        advicePhase = HomeAIPhase.Loaded(previewText(if (isShort) HomeSamples.SHORT_ADVICE else HomeSamples.ADVICE, sources)),
        promptPhase = HomeAIPhase.Loaded(previewText(HomeSamples.WRITING_PROMPT, emptyList())),
        summaryPhase = HomeAIPhase.Loaded(previewText(HomeSamples.WEEKLY_SUMMARY, emptyList())),
        isAlertPresented = isAlertPresented,
        chatFailure = chatFailure,
    )
}

/** 3+ entries with nothing today, so the 글감 card shows. */
private val fullSamples get() = JournalSamples.list.filter { it.day.dayOfMonth != 30 }

@Composable
private fun PreviewHome(state: HomeUiState) {
    HomeContent(state = state, actions = HomeActions(), modelActions = HomeModelActions(), showsHeader = true)
}

@Preview(name = "home", heightDp = 1300)
@Composable
private fun PreviewHomeDefault() = PreviewHome(previewState(fullSamples))

@Preview(name = "noJournalToday", heightDp = 1300)
@Composable
private fun PreviewNoJournalToday() = PreviewHome(previewState(fullSamples))

@Preview(name = "todayJournalExist", heightDp = 1000)
@Composable
private fun PreviewTodayJournalExist() = PreviewHome(previewState(JournalSamples.homeEarly))

@Preview(name = "emptyJournals", heightDp = 1000)
@Composable
private fun PreviewEmptyJournals() = PreviewHome(previewState(emptyList()))

@Preview(name = "aiNotAvailable", heightDp = 1000)
@Composable
private fun PreviewAiNotAvailable() =
    PreviewHome(previewState(JournalSamples.homeDiary, HomeAIStatus.Unavailable(AIUnavailableReason.UNSUPPORTED)))

@Preview(name = "aiNotAvailableButtonTapped", heightDp = 1000)
@Composable
private fun PreviewAiNotAvailableButtonTapped() = PreviewHome(
    previewState(JournalSamples.homeDiary, HomeAIStatus.Unavailable(AIUnavailableReason.UNSUPPORTED), isAlertPresented = true),
)

@Preview(name = "chatFailedQuota", heightDp = 1000)
@Composable
private fun PreviewChatFailedQuota() =
    PreviewHome(previewState(fullSamples, chatFailure = AIChatException.QuotaExceeded(URL(""), 31690L)))

@Preview(name = "chatFailedOffline", heightDp = 1000)
@Composable
private fun PreviewChatFailedOffline() =
    PreviewHome(previewState(fullSamples, chatFailure = AIChatException.Offline(null)))

@Preview(name = "chatFailedOfflineDark", heightDp = 1000, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewChatFailedOfflineDark() =
    PreviewHome(previewState(fullSamples, chatFailure = AIChatException.Offline(null)))

@Preview(name = "chatFailedBlocked", heightDp = 1000)
@Composable
private fun PreviewChatFailedBlocked() =
    PreviewHome(previewState(fullSamples, chatFailure = AIChatException.Blocked("")))

@Preview(name = "chatFailedFailed", heightDp = 1000)
@Composable
private fun PreviewChatFailedFailed() =
    PreviewHome(previewState(fullSamples, chatFailure = AIChatException.Failed("")))

@Preview(name = "keyErrorButtonTapped", heightDp = 1000)
@Composable
private fun PreviewKeyErrorButtonTapped() = PreviewHome(
    previewState(fullSamples, HomeAIStatus.KeyError(AIEngine.GEMINI_API_KEY), isAlertPresented = true),
)

@Preview(name = "bubbleLongTap", heightDp = 1300)
@Composable
private fun PreviewBubbleLongTap() {
    // Tap 경청 in interactive mode to open its menu.
    PreviewHome(previewState(fullSamples))
}

@Preview(name = "darkMode", heightDp = 1300, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewDarkMode() = PreviewHome(previewState(fullSamples))

