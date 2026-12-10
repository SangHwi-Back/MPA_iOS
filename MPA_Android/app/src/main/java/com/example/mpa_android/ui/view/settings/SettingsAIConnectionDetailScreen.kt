// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.ui.view.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import android.content.Context
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import com.example.mpa_android.R
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIKeyTestFailure
import com.example.mpa_android.model.AIProvider
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.switchCaption
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.SettingsUiState
import com.example.mpa_android.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ScreenInset = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAIConnectionDetailScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MPAColor.CANVAS.color())
            // Shrink the scroll viewport above the keyboard so the focused key field stays visible.
            // The host already pads the navigation bar, so only the part of the IME above it is added.
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_arrow_back),
                    contentDescription = "뒤로",
                    tint = MPAColor.TEXT_PRIMARY.color(),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(text = "AI 연결", fontSize = 24.sp, color = MPAColor.TEXT_PRIMARY.color())
        }
        Spacer(Modifier.height(4.dp))

        StatusCard(state.aiConnection)
        Spacer(Modifier.height(20.dp))

        DeviceAISection(state, viewModel)

        if (state.showsKeyInput) {
            KeyInputSection(state, viewModel)
        }
        val connection = state.keyConnection
        if (connection != null && !state.isEditingKey) {
            if (state.isKeyOnStandby) {
                StandbyKeySection(connection, viewModel)
            } else {
                ConnectionInfoSection(state, connection, viewModel)
            }
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshDeviceState() }

    if (state.isTurnOffDeviceConfirmPresented) {
        AlertDialog(
            onDismissRequest = viewModel::dismissTurnOffDevice,
            containerColor = MPAColor.CONTAINER.color(),
            title = { Text("기기 내장 AI를 끌까요?") },
            text = { Text("AI 기능이 꺼지고 일기 앱으로 사용돼요") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmTurnOffDevice) {
                    Text("끄기", color = MPAColor.DANGER.color())
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissTurnOffDevice) {
                    Text("취소", color = MPAColor.BRAND_PRIMARY.color())
                }
            },
        )
    }

    state.pendingAIChange?.let { request ->
        AlertDialog(
            onDismissRequest = viewModel::cancelAIChange,
            containerColor = MPAColor.CONTAINER.color(),
            icon = {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_swap),
                    contentDescription = null,
                    tint = MPAColor.BRAND_PRIMARY.color(),
                )
            },
            title = { Text("AI를 바꿀까요?", textAlign = TextAlign.Center) },
            text = { Text(request.message) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmAIChange) {
                    Text("바꾸기", color = MPAColor.BRAND_PRIMARY.color())
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelAIChange) {
                    Text("취소", color = MPAColor.BRAND_PRIMARY.color())
                }
            },
        )
    }

    if (state.isConsentPresented) {
        ModalBottomSheet(
            onDismissRequest = viewModel::cancelConsent,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MPAColor.CONTAINER.color(),
        ) {
            ConsentSheetContent(
                provider = state.selectedProvider,
                modifier = Modifier.fillMaxHeight(0.82f),
                onAgree = viewModel::agreeToConsent,
                onCancel = viewModel::cancelConsent,
            )
        }
    }

    if (state.isDisconnectConfirmPresented) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDisconnect,
            containerColor = MPAColor.CONTAINER.color(),
            title = { Text("연결을 해제할까요?") },
            text = { Text("AI 기능이 꺼지고 일기 앱으로 사용돼요") },
            confirmButton = {
                TextButton(onClick = viewModel::disconnect) {
                    Text("연결 해제", color = MPAColor.DANGER.color())
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDisconnect) {
                    Text("취소", color = MPAColor.BRAND_PRIMARY.color())
                }
            },
        )
    }
}

// ─── Status card ───

@Composable
private fun StatusCard(state: AIConnectionState) {
    when (state) {
        is AIConnectionState.NotConnected if state.reason == AIUnavailableReason.SWITCHED_OFF -> StatusCardBody(
            isWarning = true,
            showsIcon = false,
            title = "연결 안 됨",
            detail = state.reason.message,
            caption = null,
        )
        is AIConnectionState.NotConnected -> StatusCardBody(
            isWarning = true,
            title = "연결 안 됨",
            detail = state.reason.message,
            caption = "일기 쓰기는 그대로 사용할 수 있어요.",
        )
        is AIConnectionState.DeviceAI -> StatusCardBody(
            isWarning = false,
            title = "기기 내장 AI 사용 중",
            detail = "Gemini Nano로 이 휴대전화 안에서 분석해요.",
            caption = null,
        )
        is AIConnectionState.Connected -> {
            val name = state.connection.provider.displayName
            StatusCardBody(
                isWarning = false,
                title = "$name API (내 키) 사용 중",
                detail = "AI 카드에는 “✦ $name (내 API 키)”로 표시돼요.",
                caption = "연결 테스트 성공 · ${relativeTime(state.connection.lastTestedAtMillis)}",
            )
        }
        is AIConnectionState.KeyError -> StatusCardBody(
            isWarning = true,
            title = "키를 확인해 주세요",
            detail = "키가 만료되었거나 올바르지 않아요.",
            caption = "일기 쓰기는 그대로 사용할 수 있어요.",
        )
    }
}

@Composable
private fun StatusCardBody(
    isWarning: Boolean,
    showsIcon: Boolean = true,
    title: String,
    detail: String,
    caption: String?,
) {
    val contentColor =
        if (isWarning) MPAColor.TEXT_PRIMARY.color() else MPAColor.BRAND_ON_CONTAINER.color()
    val captionColor =
        if (isWarning) MPAColor.TEXT_SECONDARY.color() else MPAColor.BRAND_ON_CONTAINER.color()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset)
            .clip(RoundedCornerShape(24.dp))
            .background(if (isWarning) MPAColor.CONTAINER.color() else MPAColor.BRAND_CONTAINER.color())
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showsIcon) {
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (isWarning) R.drawable.ic_alert_dialog else R.drawable.ic_status_connected_outline,
                ),
                contentDescription = null,
                tint = if (isWarning) MPAColor.WARNING_TEXT.color() else Color.Unspecified,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = contentColor)
            Text(text = detail, fontSize = 15.sp, lineHeight = 22.sp, color = contentColor)
            if (caption != null) {
                Text(text = caption, fontSize = 14.sp, color = captionColor)
            }
        }
    }
}

// ─── Device AI (4.1a, 4.1b) ───

@Composable
private fun DeviceAISection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val reason = state.deviceUnavailable
    val isAvailable = reason == null

    SettingsSectionHeader("기기 내장 AI 사용")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .alpha(if (isAvailable) 1f else 0.38f)
            .padding(horizontal = SettingsGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Gemini Nano", fontSize = 16.sp, color = MPAColor.TEXT_PRIMARY.color())
            Text(
                text = reason?.switchCaption ?: "일기를 이 휴대전화 안에서만 분석해요",
                fontSize = 14.sp,
                color = MPAColor.TEXT_SECONDARY.color(),
            )
        }
        SettingsSwitch(
            checked = state.isOnDeviceEnabled,
            onCheckedChange = viewModel::requestOnDeviceEnabled,
            enabled = isAvailable,
        )
    }

    if (state.isKeyOnStandby) {
        state.keyConnection?.let { StandbyWarningCard(it.provider) }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun StandbyWarningCard(provider: AIProvider) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MPAColor.CONTAINER.color())
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_alert_dialog),
            contentDescription = null,
            tint = MPAColor.WARNING_TEXT.color(),
            modifier = Modifier.size(24.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "저장된 API 키는 사용하지 않아요",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MPAColor.TEXT_PRIMARY.color(),
            )
            Text(
                text = "기기 내장 AI를 켜 두는 동안 ${provider.displayName} 키는 이 휴대전화에 보관만 되고, 일기는 외부로 보내지 않아요.",
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = MPAColor.TEXT_PRIMARY.color(),
            )
            Text(
                text = "키가 더 필요 없다면 아래에서 연결을 해제하세요.",
                fontSize = 14.sp,
                color = MPAColor.TEXT_SECONDARY.color(),
            )
        }
    }
}

// ─── Key input ───

@Composable
private fun KeyInputSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val isLocked = state.isKeyInputLocked

    SettingsSectionHeader("내 API 키로 연결")
    if (isLocked) {
        Text(
            text = "기기 내장 AI를 끄면 사용할 수 있어요",
            fontSize = 14.sp,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.padding(horizontal = SettingsGutter, vertical = 4.dp),
        )
    }
    Spacer(Modifier.height(4.dp))
    Column(Modifier.alpha(if (isLocked) 0.38f else 1f)) {

    // With one provider there is nothing to choose, so the picker is left out.
    if (AIProvider.entries.size > 1) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenInset),
        ) {
            AIProvider.entries.forEachIndexed { index, provider ->
                SegmentedButton(
                    selected = state.selectedProvider == provider,
                    onClick = { viewModel.selectProvider(provider) },
                    enabled = !state.isTesting && !isLocked,
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = AIProvider.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MPAColor.BRAND_CONTAINER.color(),
                        activeContentColor = MPAColor.BRAND_ON_CONTAINER.color(),
                        inactiveContainerColor = Color.Transparent,
                        inactiveContentColor = MPAColor.TEXT_PRIMARY.color(),
                    ),
                    label = {
                        Text(
                            text = provider.displayName,
                            fontWeight = if (state.selectedProvider == provider) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    KeyField(state, viewModel)
    Spacer(Modifier.height(8.dp))

    Row(
        modifier = Modifier
            .clickable(enabled = !isLocked) { openInCustomTab(context, state.selectedProvider.keyIssueUrl) }
            .heightIn(min = 48.dp)
            .padding(horizontal = SettingsGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "${state.selectedProvider.displayName} API 키 발급 방법",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MPAColor.BRAND_PRIMARY.color(),
        )
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_north_east),
            contentDescription = null,
            tint = MPAColor.BRAND_PRIMARY.color(),
            modifier = Modifier.size(16.dp),
        )
    }
    Spacer(Modifier.height(8.dp))

    Button(
        onClick = viewModel::startConnectionTest,
        enabled = state.canTestConnection,
        colors = ButtonDefaults.buttonColors(
            containerColor = MPAColor.BRAND_PRIMARY.color(),
            contentColor = MPAColor.BRAND_ON_PRIMARY.color(),
            disabledContainerColor = if (state.isTesting) MPAColor.BRAND_PRIMARY.color() else MPAColor.HAIRLINE.color(),
            disabledContentColor = if (state.isTesting) MPAColor.BRAND_ON_PRIMARY.color() else MPAColor.TEXT_TERTIARY.color(),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset)
            .height(48.dp),
    ) {
        if (state.isTesting) {
            CircularProgressIndicator(
                color = MPAColor.BRAND_ON_PRIMARY.color(),
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("확인 중…", fontWeight = FontWeight.Bold)
        } else {
            Text("연결 테스트", fontWeight = FontWeight.Bold)
        }
    }

    if (state.isEditingKey) {
        TextButton(
            onClick = viewModel::cancelKeyChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenInset),
        ) {
            Text("취소", color = MPAColor.BRAND_PRIMARY.color())
        }
    }
    }

    SettingsFootnote(
        "키는 이 기기의 Android 키 저장소에만 저장되고, 개발자 서버를 거치지 않아요. 요금은 입력한 키의 계정에 부과돼요.",
    )
}

@Composable
private fun KeyField(state: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    var isKeyVisible by rememberSaveable { mutableStateOf(false) }
    val errorMessage = when {
        state.hasKeyFormatError -> "키 형식을 확인해 주세요"
        else -> state.testFailure?.message
    }

    OutlinedTextField(
        value = state.apiKeyInput,
        onValueChange = viewModel::updateApiKey,
        enabled = !state.isKeyInputLocked,
        label = { Text("API 키") },
        singleLine = true,
        isError = errorMessage != null,
        visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        placeholder = { Text(state.selectedProvider.keyHint) },
        supportingText = errorMessage?.let { message -> { Text(message) } },
        trailingIcon = {
            Row {
                IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_visibility),
                        contentDescription = if (isKeyVisible) "키 가리기" else "키 보기",
                        tint = Color.Unspecified,
                    )
                }
                IconButton(onClick = {
                    scope.launch {
                        val clipData = clipboard.getClipEntry()?.clipData
                        val text = clipData?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                            ?.trim()

                        if (text != null) {
                            viewModel.updateApiKey(text)
                        }
                    }
                }) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_paste),
                        contentDescription = "붙여넣기",
                        tint = Color.Unspecified,
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MPAColor.BRAND_PRIMARY.color(),
            unfocusedBorderColor = if (state.apiKeyInput.isEmpty()) MPAColor.TEXT_TERTIARY.color() else MPAColor.BRAND_PRIMARY.color(),
            focusedLabelColor = MPAColor.BRAND_PRIMARY.color(),
            unfocusedLabelColor = MPAColor.BRAND_PRIMARY.color(),
            cursorColor = MPAColor.BRAND_PRIMARY.color(),
            focusedSupportingTextColor = MPAColor.TEXT_SECONDARY.color(),
            unfocusedSupportingTextColor = MPAColor.TEXT_SECONDARY.color(),
            errorBorderColor = MPAColor.DANGER.color(),
            errorLabelColor = MPAColor.DANGER.color(),
            errorSupportingTextColor = MPAColor.DANGER.color(),
            errorCursorColor = MPAColor.DANGER.color(),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset),
    )
}

// ─── Connected ───

@Composable
private fun ConnectionInfoSection(
    state: SettingsUiState,
    connection: AIKeyConnection,
    viewModel: SettingsViewModel,
) {
    SettingsSectionHeader("내 API 키로 연결")

    InfoRow(label = "제공자", value = connection.provider.displayName)
    InfoRow(label = "API 키", value = connection.maskedKey, valueIsMonospace = true) {
        TextButton(onClick = viewModel::beginKeyChange) {
            Text("변경", fontWeight = FontWeight.Bold, color = MPAColor.BRAND_PRIMARY.color())
        }
    }
    InfoRow(label = "외부 전송 동의", value = formattedDate(connection.consentGrantedAtMillis))
    Spacer(Modifier.height(16.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = viewModel::retestConnection,
            enabled = !state.isRetesting,
            border = BorderStroke(1.dp, MPAColor.TEXT_TERTIARY.color()),
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
        ) {
            if (state.isRetesting) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Text("다시 테스트", fontWeight = FontWeight.Bold, color = MPAColor.BRAND_PRIMARY.color())
            }
        }
        OutlinedButton(
            onClick = viewModel::requestDisconnect,
            border = BorderStroke(1.dp, MPAColor.DANGER.color()),
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
        ) {
            Text("연결 해제", fontWeight = FontWeight.Bold, color = MPAColor.DANGER.color())
        }
    }

    // 4.4 다시 테스트 offline / server error: still connected, so a warning line, not an error.
    state.testFailure?.let { failure ->
        Row(
            modifier = Modifier.padding(horizontal = SettingsGutter, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_alert_dialog),
                contentDescription = null,
                tint = MPAColor.WARNING_TEXT.color(),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "${failure.message}. 키는 그대로 유지돼요.",
                fontSize = 14.sp,
                color = MPAColor.WARNING_TEXT.color(),
            )
        }
    }
    SettingsFootnote("연결을 해제하면 키가 Android 키 저장소에서 지워지고 외부 전송 동의도 철회돼요. 일기는 그대로 남아요.")
}

/** Gemini Nano on with a saved key: provider and key are dimmed, only "연결 해제" works (4.4). */
@Composable
private fun StandbyKeySection(connection: AIKeyConnection, viewModel: SettingsViewModel) {
    SettingsSectionHeader("내 API 키로 연결 · 대기 중")

    InfoRow(label = "제공자", value = connection.provider.displayName, isDimmed = true)
    InfoRow(label = "API 키", value = connection.maskedKey, valueIsMonospace = true, isDimmed = true)
    Spacer(Modifier.height(16.dp))

    OutlinedButton(
        onClick = viewModel::requestDisconnect,
        border = BorderStroke(1.dp, MPAColor.DANGER.color()),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenInset)
            .height(48.dp),
    ) {
        Text("연결 해제", fontWeight = FontWeight.Bold, color = MPAColor.DANGER.color())
    }
    SettingsFootnote("연결을 해제하면 키가 Android 키 저장소에서 지워지고 외부 전송 동의도 철회돼요. 일기는 그대로 남아요.")
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    valueIsMonospace: Boolean = false,
    isDimmed: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = SettingsGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 16.sp,
                color = if (isDimmed) MPAColor.TEXT_TERTIARY.color() else MPAColor.TEXT_PRIMARY.color(),
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontFamily = if (valueIsMonospace) FontFamily.Monospace else null,
                color = if (isDimmed) MPAColor.TEXT_TERTIARY.color() else MPAColor.TEXT_SECONDARY.color(),
            )
        }
        trailing()
    }
}

@Composable
private fun SettingsFootnote(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = MPAColor.TEXT_SECONDARY.color(),
        modifier = Modifier.padding(horizontal = SettingsGutter, vertical = 12.dp),
    )
}

// ─── Consent sheet ───

@Composable
private fun ConsentSheetContent(
    provider: AIProvider,
    modifier: Modifier = Modifier,
    onAgree: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        // The sheet is a separate window, so the app root's testTagsAsResourceId does not reach it.
        modifier = Modifier
            .testTag(TestTags.AIConsentSheet.SCREEN)
            .semantics { testTagsAsResourceId = true }
            .then(modifier)
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_cloud_upload),
                contentDescription = null,
                tint = MPAColor.BRAND_PRIMARY.color(),
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "일기 내용이 ${provider.companyName} 서버로 전송돼요",
                modifier = Modifier.testTag(TestTags.AIConsentSheet.TITLE),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                color = MPAColor.TEXT_PRIMARY.color(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "AI 분석을 위해 일기 내용이 선택한 제공자(${provider.companyName}) 서버로 전송됩니다. 요금과 데이터 처리는 입력한 키의 계정 정책을 따릅니다.",
                modifier = Modifier.testTag(TestTags.AIConsentSheet.MESSAGE),
                fontSize = 15.sp,
                lineHeight = 23.sp,
                color = MPAColor.TEXT_PRIMARY.color(),
            )
            ConsentDivider(top = 16.dp, bottom = 14.dp)
            Column(modifier = Modifier.testTag(TestTags.AIConsentSheet.SCOPE)) {
                ConsentRow(isSent = true, modifier = Modifier.testTag(TestTags.AIConsentSheet.scopeItem(1))) {
                    append("가능하면 기기에서 줄인 ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("요약·키워드") }
                    append("만 보내요")
                }
                ConsentRow(isSent = true, modifier = Modifier.testTag(TestTags.AIConsentSheet.scopeItem(2))) { append("조언에 꼭 필요할 때만 본문 일부를 보내요") }
                ConsentRow(isSent = false, modifier = Modifier.testTag(TestTags.AIConsentSheet.scopeItem(3))) { append("사진과 사진 캡션은 보내지 않아요") }
                ConsentRow(isSent = false, modifier = Modifier.testTag(TestTags.AIConsentSheet.scopeItem(4))) { append("개발자 서버는 거치지 않아요") }
            }
            ConsentDivider(top = 6.dp, bottom = 12.dp)
            Text(
                text = "동의는 설정 › AI 연결의 ‘연결 해제’로 언제든 철회할 수 있어요.",
                fontSize = 13.sp,
                color = MPAColor.TEXT_SECONDARY.color(),
                modifier = Modifier.testTag(TestTags.AIConsentSheet.WITHDRAW_NOTE),
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, MPAColor.TEXT_TERTIARY.color()),
                modifier = Modifier
                    .testTag(TestTags.AIConsentSheet.CANCEL)
                    .weight(1f)
                    .height(48.dp),
            ) {
                Text("취소", fontWeight = FontWeight.Bold, color = MPAColor.BRAND_PRIMARY.color())
            }
            Button(
                onClick = onAgree,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MPAColor.BRAND_PRIMARY.color(),
                    contentColor = MPAColor.BRAND_ON_PRIMARY.color(),
                ),
                modifier = Modifier
                    .testTag(TestTags.AIConsentSheet.AGREE)
                    .weight(1.9f)
                    .height(48.dp),
            ) {
                Text("동의하고 연결", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ConsentDivider(top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp) {
    HorizontalDivider(
        color = MPAColor.HAIRLINE.color(),
        modifier = Modifier.padding(top = top, bottom = bottom),
    )
}

@Composable
private fun ConsentRow(
    isSent: Boolean,
    modifier: Modifier = Modifier,
    text: androidx.compose.ui.text.AnnotatedString.Builder.() -> Unit,
) {
    Row(
        modifier = modifier.padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(
                if (isSent) R.drawable.ic_consent_send else R.drawable.ic_consent_not_send,
            ),
            contentDescription = if (isSent) "보내는 것" else "보내지 않는 것",
            tint = Color.Unspecified,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = buildAnnotatedString(text),
            fontSize = 15.sp,
            color = MPAColor.TEXT_PRIMARY.color(),
        )
    }
}

// ─── Helpers ───

/** The key issue page opens in Custom Tabs, inside the app (4.2). */
private fun openInCustomTab(context: Context, url: String) {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url.toUri())
}

private fun relativeTime(millis: Long): String {
    val minutes = (System.currentTimeMillis() - millis) / 60_000
    return when {
        minutes < 1 -> "방금"
        minutes < 60 -> "${minutes}분 전"
        minutes < 1_440 -> "${minutes / 60}시간 전"
        else -> "${minutes / 1_440}일 전"
    }
}

private fun formattedDate(millis: Long): String =
    DateTimeFormatter.ofPattern("yyyy년 M월 d일", Locale.KOREAN)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

// ─── Preview ───

private const val PREVIEW_KEY = "AIzaSyD00000000"

@Preview(name = "aiConnectionDetail", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun AIConnectionDetailPreview() {
    val viewModel = remember {
        previewSettingsViewModel(AIUnavailableReason.UNSUPPORTED).apply { updateApiKey(PREVIEW_KEY) }
    }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}

@Preview(name = "beforeConfirm", showBackground = true, widthDp = 412, heightDp = 750)
@Composable
private fun BeforeConfirmPreview() {
    Column(Modifier.background(MPAColor.CONTAINER.color())) {
        ConsentSheetContent(
            provider = AIProvider.GEMINI,
            modifier = Modifier
                .fillMaxHeight()
                .padding(top = 32.dp),
            onAgree = {},
            onCancel = {},
        )
    }
}

@Preview(name = "afterConfirm", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun AfterConfirmPreview() {
    val viewModel = remember {
        previewSettingsViewModel(deviceUnavailable = null, onDeviceEnabled = false, connection = PreviewKeyConnection)
    }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}

@Preview(name = "cloudAIConnectionFailed", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun CloudAIConnectionFailedPreview() {
    val viewModel = remember {
        previewSettingsViewModel(
            deviceUnavailable = null,
            onDeviceEnabled = false,
            connection = PreviewKeyConnection,
            keyTestFailure = AIKeyTestFailure.OFFLINE,
        ).apply { retestConnection() }
    }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}

@Preview(name = "confirmAIChange", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun ConfirmAIChangePreview() {
    val viewModel = remember {
        previewSettingsViewModel(deviceUnavailable = null, onDeviceEnabled = false, connection = PreviewKeyConnection)
            .apply { requestOnDeviceEnabled(true) }
    }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}

@Preview(name = "afterEnableDeviceAIButCloudAIKeyAlsoExist", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun AfterEnableDeviceAIPreview() {
    val viewModel = remember {
        previewSettingsViewModel(deviceUnavailable = null, onDeviceEnabled = true, connection = PreviewKeyConnection)
    }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}

@Preview(name = "deviceAIOff", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun DeviceAIOffPreview() {
    val viewModel = remember { previewSettingsViewModel(deviceUnavailable = null, onDeviceEnabled = false) }
    SettingsAIConnectionDetailScreen(viewModel = viewModel, onBack = {})
}
