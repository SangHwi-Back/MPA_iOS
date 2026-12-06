// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.ui.view.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.InMemoryAIKeyStore
import com.example.mpa_android.data.ai.InMemoryOnDeviceAIPreferences
import com.example.mpa_android.data.ai.StoredAIKey
import com.example.mpa_android.R
import com.example.mpa_android.TopAppBarModel
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.Journal
import androidx.compose.ui.platform.testTag
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.SettingsUiState
import com.example.mpa_android.viewmodel.SettingsViewModel

internal val SettingsGutter = 20.dp

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    journals: List<Journal>,
    onOpenAIConnection: () -> Unit,
    onOpenPrivacyDescription: () -> Unit,
    dynamicTopAppBar: (TopAppBarModel) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    // Android 13+ needs runtime permission to post the daily reminder.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    SettingsContent(
        state = state,
        canExport = journals.isNotEmpty(),
        actions = SettingsListActions(
            onOpenAIConnection = onOpenAIConnection,
            onBiometricLockChange = viewModel::setBiometricLock,
            onOpenPrivacyDescription = onOpenPrivacyDescription,
            onOpenDailyReminder = { viewModel.presentDailyReminder(true) },
            onOpenExport = { viewModel.presentExport(true) },
        ),
        dynamicTopAppBar
    )

    if (state.isDailyReminderDialogPresented) {
        SettingsAlertDailyWriteDatePickerScreen(
            enabled = state.dailyReminderEnabled,
            hour = state.dailyReminderHour,
            minute = state.dailyReminderMinute,
            onConfirm = { enabled, hour, minute ->
                viewModel.updateDailyReminder(enabled, hour, minute)
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { viewModel.presentDailyReminder(false) },
        )
    }
    if (state.isExportDialogPresented) {
        SettingsAlertExportJournalsScreen(
            journals = journals,
            onDismiss = { viewModel.presentExport(false) },
        )
    }
}

private data class SettingsListActions(
    val onOpenAIConnection: () -> Unit = {},
    val onBiometricLockChange: (Boolean) -> Unit = {},
    val onOpenPrivacyDescription: () -> Unit = {},
    val onOpenDailyReminder: () -> Unit = {},
    val onOpenExport: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    canExport: Boolean,
    actions: SettingsListActions,
    dynamicTopAppBar: (TopAppBarModel) -> Unit,
) {
    LaunchedEffect(Unit) {
        dynamicTopAppBar(TopAppBarModel(
            title = "설정",
            scrollBehavior = { TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState()) },
            leadingSection = {},
            trailingSection = {},
        ))
    }

    Column(
        modifier = Modifier
            .testTag(TestTags.Settings.SCREEN)
            .fillMaxSize()
            .background(MPAColor.CANVAS.color())
            .verticalScroll(rememberScrollState())
            .padding(top = 36.dp, bottom = 32.dp),
    ) {
//        Text(
//            text = "설정",
//            fontFamily = FontFamily.Serif,
//            fontWeight = FontWeight.SemiBold,
//            fontSize = 30.sp,
//            color = MPAColor.TEXT_PRIMARY.color(),
//            modifier = Modifier
//                .padding(horizontal = SettingsGutter)
//                .semantics { heading() },
//        )
//        Spacer(Modifier.height(16.dp))

        SettingsSectionHeader("AI", Modifier.testTag(TestTags.Settings.section("ai")))
        SettingsRow(
            iconRes = R.drawable.ic_settings_ai,
            title = "AI 연결",
            subtitle = connectionValue(state.aiConnection),
            subtitleColor = connectionValueColor(state.aiConnection),
            onClick = actions.onOpenAIConnection,
            modifier = Modifier.testTag(TestTags.Settings.AI_CONNECTION),
            subtitleModifier = Modifier.testTag(TestTags.Settings.AI_CONNECTION_VALUE),
        )

        SettingsSectionGap()
        SettingsSectionHeader("개인정보", Modifier.testTag(TestTags.Settings.section("privacy")))
        SettingsRow(
            iconRes = R.drawable.ic_settings_lock,
            title = "지문·얼굴로 잠금",
            subtitle = "앱을 열 때마다 확인",
            onClick = { actions.onBiometricLockChange(!state.biometricLockEnabled) },
            modifier = Modifier.testTag(TestTags.Settings.BIOMETRIC_LOCK),
        ) {
            SettingsSwitch(
                state.biometricLockEnabled,
                actions.onBiometricLockChange,
                modifier = Modifier.testTag(TestTags.Settings.BIOMETRIC_LOCK_TOGGLE),
            )
        }
        SettingsRow(
            iconRes = R.drawable.ic_settings_data,
            title = "데이터는 어디에 저장되나요?",
            onClick = actions.onOpenPrivacyDescription,
            modifier = Modifier.testTag(TestTags.Settings.PRIVACY_DESCRIPTION),
        )

        SettingsSectionGap()
        SettingsSectionHeader("기록", Modifier.testTag(TestTags.Settings.section("record")))
        SettingsRow(
            iconRes = R.drawable.ic_settings_reminder,
            title = "매일 쓰기 알림",
            subtitle = state.dailyReminderTime,
            onClick = actions.onOpenDailyReminder,
            modifier = Modifier.testTag(TestTags.Settings.DAILY_REMINDER),
            subtitleModifier = Modifier.testTag(TestTags.Settings.DAILY_REMINDER_VALUE),
        )
        SettingsRow(
            iconRes = R.drawable.ic_settings_export,
            title = "기록 내보내기",
            subtitle = "텍스트 또는 JSON",
            enabled = canExport,
            onClick = actions.onOpenExport,
            modifier = Modifier.testTag(TestTags.Settings.EXPORT),
        )

        SettingsSectionGap()
        SettingsSectionHeader("도움말", Modifier.testTag(TestTags.Settings.section("help")))
        // Android has no "앱 정보" row; crisis help lives only in the help resource card (3).
        Text(
            text = "도움이 필요할 때는 App Store 혹은 Play Store 에 댓글을 남겨주시기 바랍니다.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.testTag(TestTags.Settings.HELP_NOTE).padding(horizontal = SettingsGutter, vertical = 8.dp),
        )

        Text(
            text = "AI가 만든 조언과 요약은 전문적인 상담이나 의료 조언을 대신하지 않아요.",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.testTag(TestTags.Settings.AI_DISCLAIMER).padding(start = 60.dp, end = SettingsGutter, top = 12.dp),
        )
    }
}

private fun connectionValue(state: AIConnectionState): String = when (state) {
    is AIConnectionState.NotConnected ->
        if (state.reason == AIUnavailableReason.SWITCHED_OFF) "꺼짐" else "연결 안 됨"
    is AIConnectionState.DeviceAI -> "기기 내장 AI (Gemini Nano)"
    is AIConnectionState.Connected -> "${state.connection.provider.displayName} (내 키)"
    is AIConnectionState.KeyError -> "${state.connection.provider.displayName} (내 키)"
}

/** "연결 안 됨" is a warning; "꺼짐" is the user's choice and stays in the normal color (3). */
@Composable
private fun connectionValueColor(state: AIConnectionState): Color =
    if (state is AIConnectionState.NotConnected && state.reason != AIUnavailableReason.SWITCHED_OFF) {
        MPAColor.WARNING_TEXT.color()
    } else {
        MPAColor.TEXT_SECONDARY.color()
    }

@Composable
private fun SettingsSectionGap() {
    Spacer(Modifier.height(16.dp))
}

@Composable
internal fun SettingsSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = MPAColor.BRAND_PRIMARY.color(),
        modifier = modifier
            .padding(horizontal = SettingsGutter)
            .padding(top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun SettingsRow(
    iconRes: Int,
    title: String,
    subtitle: String? = null,
    subtitleColor: Color = MPAColor.TEXT_SECONDARY.color(),
    enabled: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    subtitleModifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = SettingsGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, fontSize = 16.sp, color = MPAColor.TEXT_PRIMARY.color())
            if (subtitle != null) {
                Text(text = subtitle, fontSize = 14.sp, color = subtitleColor, modifier = subtitleModifier)
            }
        }
        trailing()
    }
}

@Composable
internal fun SettingsSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MPAColor.BRAND_PRIMARY.color(),
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MPAColor.BRAND_ON_PRIMARY.color(),
            checkedTrackColor = MPAColor.BRAND_PRIMARY.color(),
            checkedBorderColor = MPAColor.BRAND_PRIMARY.color(),
            uncheckedThumbColor = MPAColor.TEXT_SECONDARY.color(),
            uncheckedTrackColor = MPAColor.SUNKEN.color(),
            uncheckedBorderColor = MPAColor.TEXT_TERTIARY.color(),
        ),
    )
}

// ─── Preview ───

/** [deviceUnavailable] null means Gemini Nano can run. [onDeviceEnabled] null leaves the first-launch default to run. */
internal fun previewSettingsViewModel(
    deviceUnavailable: AIUnavailableReason?,
    onDeviceEnabled: Boolean? = null,
    connection: AIKeyConnection? = null,
    keyTestFailure: com.example.mpa_android.model.AIKeyTestFailure? = null,
) = SettingsViewModel(
    { _, _ -> keyTestFailure },
    { deviceUnavailable },
    InMemoryAIKeyStore(connection?.let { StoredAIKey("AIzaSyPreview3f9", it) }),
    AIKeyRejections(),
    InMemoryOnDeviceAIPreferences(
        isEnabled = onDeviceEnabled ?: false,
        isDefaultApplied = onDeviceEnabled != null,
    ),
)

// Consent time is 2026-10-30 noon in KST, so the date reads the same in nearby zones.
internal val PreviewKeyConnection = AIKeyConnection(
    provider = com.example.mpa_android.model.AIProvider.GEMINI,
    maskedKey = "AIza••••••3f9",
    lastTestedAtMillis = System.currentTimeMillis(),
    consentGrantedAtMillis = 1_793_329_200_000L,
)

@Preview(name = "settings", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun SettingsPreview() {
    val viewModel = remember { previewSettingsViewModel(deviceUnavailable = null, onDeviceEnabled = true) }
    SettingsScreen(
        viewModel = viewModel,
        journals = emptyList(),
        onOpenAIConnection = {},
        onOpenPrivacyDescription = {},
        dynamicTopAppBar = {},
    )
}
