// [NO AC] Spec: specs/journal/SCREEN_SPEC.md

package com.example.mpa_android.ui.view.journal

import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.keywordFailureMessage
import com.example.mpa_android.model.chatFailureReason
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mpa_android.R
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.model.AnalysisState
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.JournalViewModel
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.*
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant as JavaInstant

/**
 * 일기 작성/편집 화면. 디자인 시안(1.png = 새 일기, 3.png = 날짜 선택)을 따른다.
 * 그날 쓴 일기가 있으면 편집, 없으면 새 일기 작성이다. "완료"를 누르면 저장하고 닫는다.
 */
@Composable
fun JournalEditorScreen(
    onClose: () -> Unit,
    initialPrompt: String? = null,
    initialDate: LocalDate? = null,
    viewModel: JournalViewModel = hiltViewModel(),
) {
    var day by remember { mutableStateOf(initialDate ?: LocalDate.now()) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var prompt by remember { mutableStateOf(initialPrompt) }
    var showDatePicker by remember { mutableStateOf(false) }
    var journal by remember { mutableStateOf(Journal(day = day, createdAt = Clock.System.now(), prompt = initialPrompt)) }
    var mode by remember { mutableStateOf(JournalEditorMode.WRITE) }
    /** Keywords reloaded from the text being edited. Applied on save, dropped on leaving without saving. */
    var draftKeywords by remember { mutableStateOf<List<JournalKeyword>?>(null) }
    var isReloadingKeywords by remember { mutableStateOf(false) }
    /** Why the last reload failed (3.11). Null while there is no failure. */
    var keywordReloadFailure by remember { mutableStateOf<AIChatException.Reason?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val isEmpty = title.isBlank() && body.isBlank()

    /** A new entry with something written, or an edit that differs from what is stored. */
    val hasUnsavedChanges = when (mode) {
        JournalEditorMode.WRITE -> !isEmpty
        JournalEditorMode.EDIT -> title != journal.title ||
            body != journal.body ||
            day != journal.day ||
            prompt != journal.prompt ||
            draftKeywords != null
    }

    fun requestClose() {
        if (hasUnsavedChanges) showDiscardDialog = true else onClose()
    }

    BackHandler(enabled = hasUnsavedChanges) { showDiscardDialog = true }

    /** Extracts keywords from the text as it is now. Stored only when the entry is saved. */
    fun reloadKeywords() {
        isReloadingKeywords = true
        keywordReloadFailure = null
        scope.launch {
            try {
                draftKeywords = viewModel.keywords(title, body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                keywordReloadFailure = e.chatFailureReason
            }
            isReloadingKeywords = false
        }
    }

    // A journal already written on this day opens in edit mode.
    LaunchedEffect(Unit) {
        viewModel.journal(on = day)?.let { existing ->
            journal = existing
            title = existing.title
            body = existing.body
            prompt = existing.prompt ?: prompt
            mode = JournalEditorMode.EDIT
        }
    }

    /** Copies the edits into [journal] and stores it. */
    fun save() {
        journal = journal.copy(day = day, title = title, body = body, prompt = prompt)
        when (mode) {
            JournalEditorMode.WRITE -> viewModel.saveNew(journal)
            JournalEditorMode.EDIT -> {
                journal = journal.copy(editedAt = Clock.System.now())
                draftKeywords?.let { journal = journal.withKeywords(it) }
                viewModel.save(journal)
            }
        }
    }

    Column(
        modifier = Modifier
            .testTag(TestTags.Editor.SCREEN)
            .fillMaxSize()
            .background(MPAColor.CANVAS.color())
            .statusBarsPadding(),
    ) {
        EditorTopBar(
            doneEnabled = !isEmpty,
            onClose = ::requestClose,
            onDone = {
                save()
                onClose()
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            DateField(day = day, onClick = { showDatePicker = true })
            Spacer(Modifier.height(12.dp))

            prompt?.let { text ->
                PromptChip(text = text, onDismiss = { prompt = null })
                Spacer(Modifier.height(16.dp))
            }

            EditorTitleField(value = title, onValueChange = { title = it })
            EditorBodyField(value = body, onValueChange = { body = it })

            // Keywords are shown only while editing a saved entry, never while writing a new one.
            if (mode == JournalEditorMode.EDIT && journal.analysisState != AnalysisState.Unavailable) {
                Spacer(Modifier.height(16.dp))
                KeywordsSection(
                    keywords = (draftKeywords ?: journal.visibleKeywords).map { it.name },
                    isReloading = isReloadingKeywords,
                    reloadEnabled = !isReloadingKeywords && !isEmpty,
                    reloadFailure = keywordReloadFailure,
                    onReload = ::reloadKeywords,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        EditorBottomToolbar(
            onPhotoClick = { },
            onMicClick = { },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            modifier = Modifier.testTag(TestTags.Editor.DISCARD_ALERT),
            title = { Text("저장하지 않고 나갈까요?") },
            text = { Text("작성한 내용은 저장되지 않아요.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onClose()
                    },
                    modifier = Modifier.testTag(TestTags.Editor.DISCARD_ALERT_LEAVE),
                ) { Text("나가기", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag(TestTags.Editor.DISCARD_ALERT_KEEP_WRITING),
                ) { Text("계속 쓰기") }
            },
        )
    }

    if (showDatePicker) {
        EditorDatePickerDialog(
            initialDate = day,
            onConfirm = { picked ->
                day = picked
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

// ── Top bar ──────────────────────────────────────────────────────────
@Composable
private fun EditorTopBar(
    doneEnabled: Boolean,
    onClose: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag(TestTags.Editor.CLOSE)) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_close),
                contentDescription = "닫기",
                tint = MPAColor.TEXT_PRIMARY.color(),
            )
        }

        Spacer(Modifier.weight(1f))

        Text(
            text = "완료",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (doneEnabled) MPAColor.BRAND_ON_PRIMARY.color() else MPAColor.TEXT_TERTIARY.color(),
            modifier = Modifier
                .testTag(TestTags.Editor.DONE)
                .clip(RoundedCornerShape(999.dp))
                .background(if (doneEnabled) MPAColor.BRAND_PRIMARY.color() else MPAColor.SUNKEN.color())
                .clickable(enabled = doneEnabled, onClick = onDone)
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

// ── Date field ───────────────────────────────────────────────────────
@Composable
private fun DateField(day: LocalDate, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag(TestTags.Editor.DATE).clickable(onClick = onClick),
    ) {
        Text(
            text = "${day.monthValue}월 ${day.dayOfMonth}일 ${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MPAColor.BRAND_PRIMARY.color(),
        )
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_expand_more),
            contentDescription = null,
            tint = MPAColor.BRAND_PRIMARY.color(),
            modifier = Modifier.size(18.dp),
        )
    }
}

// ── AI prompt chip ───────────────────────────────────────────────────
@Composable
private fun PromptChip(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .testTag(TestTags.Editor.PROMPT)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MPAColor.BRAND_CONTAINER.color())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_sparkle),
            contentDescription = null,
            tint = MPAColor.AI_ACCENT.color(),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MPAColor.BRAND_ON_CONTAINER.color(),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_close),
            contentDescription = "질문 지우기",
            tint = MPAColor.BRAND_ON_CONTAINER.color(),
            modifier = Modifier
                .testTag(TestTags.Editor.PROMPT_REMOVE)
                .size(18.dp)
                .clickable(onClick = onDismiss),
        )
    }
}

// ── Title & body ─────────────────────────────────────────────────────
private val transparentFieldColors
    @Composable get() = TextFieldDefaults.colors(
        unfocusedContainerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
    )

@Composable
private fun EditorTitleField(value: String, onValueChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .testTag(TestTags.Editor.TITLE)
            .fillMaxWidth()
            .padding(horizontal = 0.dp),
        placeholder = {
            Text(
                text = "오늘의 제목",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MPAColor.TEXT_TERTIARY.color(),
            )
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        colors = transparentFieldColors,
    )
}

@Composable
private fun EditorBodyField(value: String, onValueChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .testTag(TestTags.Editor.BODY)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 280.dp),
        placeholder = {
            Text(
                text = "떠오르는 대로 몇 줄 적어보세요.",
                style = MaterialTheme.typography.bodyLarge,
                color = MPAColor.TEXT_TERTIARY.color(),
            )
        },
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = transparentFieldColors,
    )
}

// ── Keywords (shown only once the entry has been analyzed) ────────────
@Composable
private fun KeywordsSection(
    keywords: List<String>,
    isReloading: Boolean,
    reloadEnabled: Boolean,
    reloadFailure: AIChatException.Reason?,
    onReload: () -> Unit,
) {
    Column(modifier = Modifier.testTag(TestTags.Editor.KEYWORDS)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_sparkle),
                contentDescription = null,
                tint = MPAColor.AI_ACCENT.color(),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "이 일기에서 발견한 키워드",
                style = MaterialTheme.typography.labelMedium,
                color = MPAColor.AI_ACCENT.color(),
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onReload,
                enabled = reloadEnabled,
                modifier = Modifier.testTag(TestTags.Editor.KEYWORDS_RELOAD),
            ) {
                if (isReloading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_refresh),
                        contentDescription = "키워드 다시 불러오기",
                        tint = MPAColor.AI_ACCENT.color(),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (reloadFailure != null) {
            Text(
                text = reloadFailure.keywordFailureMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MPAColor.TEXT_SECONDARY.color(),
                modifier = Modifier.testTag(TestTags.Editor.KEYWORDS_FAILED),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keywords.forEachIndexed { index, name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MPAColor.TEXT_PRIMARY.color(),
                    modifier = Modifier
                        .testTag(TestTags.Editor.keyword(index + 1))
                        .clip(RoundedCornerShape(999.dp))
                        .background(MPAColor.SUNKEN.color())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

// ── Bottom toolbar ───────────────────────────────────────────────────
@Composable
private fun EditorBottomToolbar(
    onPhotoClick: () -> Unit,
    onMicClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .testTag(TestTags.Editor.TOOLBAR)
            .fillMaxWidth()
            .background(MPAColor.CONTAINER.color())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_image_placeholder_glyph),
            contentDescription = "사진 추가",
            tint = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.testTag(TestTags.Editor.TOOLBAR_PHOTO).size(22.dp).clickable(onClick = onPhotoClick),
        )
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_mic),
            contentDescription = "음성 입력",
            tint = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.testTag(TestTags.Editor.TOOLBAR_MIC).size(22.dp).clickable(onClick = onMicClick),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .testTag(TestTags.Editor.TOOLBAR_PROMPT)
                .clip(RoundedCornerShape(999.dp))
                .background(MPAColor.BRAND_CONTAINER.color())
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_sparkle),
                contentDescription = null,
                tint = MPAColor.BRAND_ON_CONTAINER.color(),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "글감",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MPAColor.BRAND_ON_CONTAINER.color(),
            )
        }
    }
}

// ── Date picker dialog ───────────────────────────────────────────────
@Composable
private fun EditorDatePickerDialog(
    initialDate: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        // Dialogs are separate windows, so the app root's testTagsAsResourceId does not reach them.
        modifier = Modifier
            .testTag(TestTags.Editor.DATE_PICKER)
            .semantics { testTagsAsResourceId = true },
        confirmButton = {
            TextButton(modifier = Modifier.testTag(TestTags.Editor.DATE_PICKER_CONFIRM), onClick = {
                state.selectedDateMillis?.let { millis ->
                    onConfirm(JavaInstant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                } ?: onDismiss()
            }) {
                Text("확인", color = MPAColor.BRAND_PRIMARY.color())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(TestTags.Editor.DATE_PICKER_CANCEL)) {
                Text("취소", color = MPAColor.TEXT_SECONDARY.color())
            }
        },
        colors = DatePickerDefaults.colors(
            containerColor = MPAColor.SURFACE.color(),
            titleContentColor = MPAColor.TEXT_SECONDARY.color(),
            headlineContentColor = MPAColor.TEXT_PRIMARY.color(),
            selectedDayContainerColor = MPAColor.BRAND_PRIMARY.color(),
            selectedDayContentColor = MPAColor.BRAND_ON_PRIMARY.color(),
            todayDateBorderColor = MPAColor.BRAND_PRIMARY.color(),
            todayContentColor = MPAColor.BRAND_PRIMARY.color(),
        ),
    ) {
        DatePicker(
            state = state,
            modifier = Modifier.testTag(TestTags.Editor.DATE_PICKER_CALENDAR),
            colors = DatePickerDefaults.colors(
                containerColor = MPAColor.SURFACE.color(),
                selectedDayContainerColor = MPAColor.BRAND_PRIMARY.color(),
                selectedDayContentColor = MPAColor.BRAND_ON_PRIMARY.color(),
                todayDateBorderColor = MPAColor.BRAND_PRIMARY.color(),
                todayContentColor = MPAColor.BRAND_PRIMARY.color(),
            ),
        )
    }
}

enum class JournalEditorMode { WRITE, EDIT }
