//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  SettingsAIConnectionDetailView.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SafariServices
import SwiftUI

struct SettingsAIConnectionDetailView: View {

    @Bindable var viewModel: SettingsViewModel

    @State private var keyIssuePage: KeyIssuePage?
    @FocusState private var isKeyFieldFocused: Bool
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                statusCard
                deviceAISection

                if viewModel.showsKeyInput {
                    keyInputSection
                }
                if let connection = viewModel.keyConnection, !viewModel.isEditingKey {
                    if viewModel.isKeyOnStandby {
                        standbyKeySection(connection)
                    } else {
                        connectionInfoSection(connection)
                        disconnectSection
                    }
                }
            }
            .frame(maxWidth: isRegular ? 558 : .infinity, alignment: .leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, isRegular ? 48 : SettingsLayout.gutter)
            .padding(.trailing, isRegular ? 96 : SettingsLayout.gutter)
            .padding(.top, 12)
            .padding(.bottom, 32)
        }
        .background((isRegular ? Color.CANVAS : Color.SUNKEN).ignoresSafeArea())
        .navigationTitle("AI 연결")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $viewModel.isConsentPresented, onDismiss: viewModel.cancelConsent) {
            SettingsAIConsentSheet(
                provider: viewModel.selectedProvider,
                onAgree: { Task { await viewModel.agreeToConsent() } },
                onCancel: viewModel.cancelConsent
            )
            .presentationDetents([.large])
            .presentationDragIndicator(.visible)
        }
        .sheet(item: $keyIssuePage) { page in
            SafariView(url: page.url)
                .ignoresSafeArea()
        }
        .confirmationDialog(
            "연결을 해제할까요? AI 기능이 꺼지고 일기 앱으로 사용돼요",
            isPresented: $viewModel.isDisconnectConfirmPresented,
            titleVisibility: .visible
        ) {
            Button("연결 해제", role: .destructive, action: viewModel.disconnect)
            Button("취소", role: .cancel) {}
        }
        .alert(
            "기기 내장 AI를 끌까요?",
            isPresented: $viewModel.isTurnOffDeviceConfirmPresented
        ) {
            Button("취소", role: .cancel) {}
            Button("끄기", role: .destructive, action: viewModel.confirmTurnOffDevice)
        } message: {
            Text("AI 기능이 꺼지고 일기 앱으로 사용돼요")
        }
        .alert(
            "AI를 바꿀까요?",
            isPresented: Binding(
                get: { viewModel.pendingAIChange != nil },
                set: { if !$0 { viewModel.cancelAIChange() } }
            ),
            presenting: viewModel.pendingAIChange
        ) { _ in
            Button("취소", role: .cancel, action: viewModel.cancelAIChange)
            Button("바꾸기", action: viewModel.confirmAIChange)
                .keyboardShortcut(.defaultAction)
        } message: { request in
            Text(request.message)
        }
        .onAppear(perform: viewModel.refreshDeviceAvailability)
    }

    // MARK: - Status card

    @ViewBuilder
    private var statusCard: some View {
        switch viewModel.aiConnection {
        case .notConnected(.switchedOff):
            StatusCard(
                kind: .plain,
                title: "연결 안 됨",
                detail: AIUnavailableReason.switchedOff.message,
                caption: nil,
                isRegular: isRegular
            )
        case .notConnected(let reason):
            StatusCard(
                kind: .warning,
                title: "연결 안 됨",
                detail: reason.message,
                caption: "일기 쓰기는 그대로 사용할 수 있어요.",
                isRegular: isRegular
            )
        case .deviceAI:
            StatusCard(
                kind: .success,
                title: "기기 내장 AI 사용 중",
                detail: "Apple Intelligence로 이 \(deviceName) 안에서 분석해요.",
                caption: nil,
                isRegular: isRegular
            )
        case .connected(let connection):
            StatusCard(
                kind: .success,
                title: "\(connection.provider.displayName) API (내 키) 사용 중",
                detail: "AI 카드에는 “✦ \(connection.provider.displayName) (내 API 키)”로 표시돼요.",
                caption: "연결 테스트 성공 · \(relativeTime(connection.lastTestedAt))",
                isRegular: isRegular
            )
        case .keyError:
            StatusCard(
                kind: .warning,
                title: "키를 확인해 주세요",
                detail: "키가 만료되었거나 올바르지 않아요.",
                caption: "일기 쓰기는 그대로 사용할 수 있어요.",
                isRegular: isRegular
            )
        }
    }

    // MARK: - Device AI (4.1a, 4.1b)

    private var deviceAISection: some View {
        let reason = viewModel.deviceUnavailableReason
        let isAvailable = reason == nil

        return VStack(alignment: .leading, spacing: 8) {
            SectionLabel(title: "기기 내장 AI 사용", isRegular: isRegular)

            detailCard {
                VStack(alignment: .leading, spacing: 0) {
                    Toggle(isOn: Binding(
                        get: { viewModel.isOnDeviceEnabled },
                        set: { viewModel.requestOnDeviceEnabled($0) }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Apple Intelligence")
                                .font(.system(size: 17))
                                .foregroundStyle(Color.TEXT_PRIMARY)
                            Text(reason?.switchCaption ?? "일기를 이 \(deviceName) 안에서만 분석해요")
                                .font(.system(size: 14))
                                .foregroundStyle(Color.TEXT_SECONDARY)
                        }
                    }
                    .tint(Color.BRAND_PRIMARY)
                    .disabled(!isAvailable)
                    .opacity(isAvailable ? 1 : 0.45)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .frame(minHeight: SettingsLayout.rowHeight)

                    if viewModel.isKeyOnStandby, let connection = viewModel.keyConnection {
                        standbyWarningCard(connection.provider)
                            .padding(.horizontal, 16)
                            .padding(.bottom, 14)
                    }
                }
            }
        }
    }

    private func standbyWarningCard(_ provider: AIProvider) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image("status_disconnected")
                .resizable()
                .frame(width: 36, height: 36)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                Text("저장된 API 키는 사용하지 않아요")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(Color.TEXT_PRIMARY)
                Text("기기 내장 AI를 켜 두는 동안 \(provider.displayName) 키는 이 \(deviceName)에 보관만 되고, 일기는 외부로 보내지 않아요.")
                    .font(.system(size: 15))
                    .lineSpacing(3)
                    .foregroundStyle(Color.TEXT_PRIMARY)
                    .fixedSize(horizontal: false, vertical: true)
                Text("키가 더 필요 없다면 아래에서 연결을 해제하세요.")
                    .font(.system(size: 14))
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.SUNKEN, in: .rect(cornerRadius: 16))
    }

    // MARK: - Key input

    private var keyInputSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionLabel(title: "내 API 키로 연결", isRegular: isRegular)

            detailCard {
                VStack(alignment: .leading, spacing: 14) {
                    // With one provider there is nothing to choose, so the picker is left out.
                    if AIProvider.allCases.count > 1 {
                        Picker("제공자", selection: $viewModel.selectedProvider) {
                            ForEach(AIProvider.allCases) { provider in
                                Text(provider.displayName).tag(provider)
                            }
                        }
                        .pickerStyle(.segmented)
                        .disabled(viewModel.isTesting)
                    }

                    keyField

                    Button {
                        keyIssuePage = KeyIssuePage(url: viewModel.selectedProvider.keyIssueURL)
                    } label: {
                        HStack(spacing: 6) {
                            Text("\(viewModel.selectedProvider.displayName) API 키 발급 방법")
                            if !isRegular {
                                Image(systemName: "arrow.up.right")
                                    .font(.system(size: 11, weight: .semibold))
                            }
                        }
                        .font(.system(size: 15))
                        .foregroundStyle(Color.BRAND_PRIMARY)
                        .frame(minHeight: 44)
                    }
                    .buttonStyle(.plain)
                    .padding(.vertical, -12)

                    if let failure = viewModel.testFailure {
                        Text(failure.message)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.DANGER)
                    }

                    testButton

                    if viewModel.isEditingKey {
                        Button("취소", action: viewModel.cancelKeyChange)
                            .font(.system(size: 15))
                            .foregroundStyle(Color.BRAND_PRIMARY)
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .buttonStyle(.plain)
                    }
                }
                .padding(14)
                .disabled(viewModel.isKeyInputLocked)
                .opacity(viewModel.isKeyInputLocked ? 0.45 : 1)
            }

            if viewModel.isKeyInputLocked {
                SettingsFootnote("기기 내장 AI를 끄면 사용할 수 있어요")
            }

            SettingsFootnote("키는 이 기기의 키체인에만 저장되고, 개발자 서버를 거치지 않아요. 요금은 입력한 키의 계정에 부과돼요.")
                .padding(.top, 2)
        }
    }

    private var keyField: some View {
        let isEmphasized = isKeyFieldFocused || !viewModel.apiKeyInput.isEmpty

        return VStack(alignment: .leading, spacing: 6) {
            Text("API 키")
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(Color.TEXT_SECONDARY)

            HStack(spacing: 8) {
                SecureField(
                    "API 키",
                    text: $viewModel.apiKeyInput,
                    prompt: Text(viewModel.selectedProvider.keyHint)
                        .foregroundStyle(Color.TEXT_TERTIARY)
                )
                .focused($isKeyFieldFocused)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .privacySensitive()
                .font(.system(size: 16))
                .foregroundStyle(Color.TEXT_PRIMARY)

                Button {
                    if let pasted = UIPasteboard.general.string {
                        viewModel.apiKeyInput = pasted.trimmingCharacters(in: .whitespacesAndNewlines)
                    }
                } label: {
                    Text("붙여넣기")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(Color.BRAND_ON_CONTAINER)
                        .padding(.horizontal, 12)
                        .frame(height: 36)
                        .background(isEmphasized ? Color.BRAND_CONTAINER : Color.clear, in: .capsule)
                }
                .buttonStyle(.plain)
            }
            .padding(.leading, 16)
            .padding(.trailing, 6)
            .frame(minHeight: 48)
            .background(Color.SUNKEN, in: .rect(cornerRadius: 14))
            .overlay {
                RoundedRectangle(cornerRadius: 14)
                    .stroke(Color.BRAND_PRIMARY, lineWidth: isEmphasized ? 1.5 : 0)
            }

            if viewModel.hasKeyFormatError {
                Text("키 형식을 확인해 주세요")
                    .font(.system(size: 13))
                    .foregroundStyle(Color.DANGER)
            }
        }
    }

    private var testButton: some View {
        let isEnabled = viewModel.canTestConnection

        return Button {
            isKeyFieldFocused = false
            Task { await viewModel.startConnectionTest() }
        } label: {
            HStack(spacing: 8) {
                if viewModel.isTesting {
                    ProgressView()
                        .tint(Color.BRAND_ON_PRIMARY)
                }
                Text(viewModel.isTesting ? "확인 중…" : "연결 테스트")
                    .font(.system(size: 16, weight: .bold))
            }
            .foregroundStyle(isEnabled || viewModel.isTesting ? Color.BRAND_ON_PRIMARY : Color.TEXT_TERTIARY)
            .frame(maxWidth: .infinity, minHeight: 48)
            .background(isEnabled || viewModel.isTesting ? Color.BRAND_PRIMARY : Color.HAIRLINE, in: .capsule)
        }
        .buttonStyle(.plain)
        .disabled(!isEnabled)
    }

    // MARK: - Connected

    private func connectionInfoSection(_ connection: AIKeyConnection) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionLabel(title: "내 API 키로 연결", isRegular: isRegular)

            detailCard {
                infoRow(label: "제공자") {
                    SettingsRowValue(text: connection.provider.displayName)
                }
                infoDivider
                infoRow(label: "API 키") {
                    Text(connection.maskedKey)
                        .font(.system(size: 15, design: .monospaced))
                        .foregroundStyle(Color.TEXT_SECONDARY)
                        .lineLimit(1)
                }
                infoDivider
                infoRow(label: "외부 전송 동의") {
                    SettingsRowValue(text: formattedDate(connection.consentGrantedAt))
                }
                infoDivider
                SettingsActionRow(title: "키 변경", color: .BRAND_PRIMARY, action: viewModel.beginKeyChange)
                    .padding(.leading, 2)
                infoDivider
                SettingsRow(title: "다시 테스트", titleColor: .BRAND_PRIMARY, action: {
                    Task { await viewModel.retestConnection() }
                }) {
                    if viewModel.isRetesting {
                        ProgressView()
                    }
                }
                .padding(.leading, 2)
                .disabled(viewModel.isRetesting)
            }

            // 4.4 다시 테스트 offline / server error: still connected, so a warning line, not an error.
            if let failure = viewModel.testFailure {
                Label {
                    Text("\(failure.message). 키는 그대로 유지돼요.")
                } icon: {
                    Image(systemName: "exclamationmark.triangle")
                }
                .font(.system(size: 14))
                .foregroundStyle(Color.WARNING_TEXT)
                .padding(.leading, 16)
            }
        }
    }

    private var disconnectSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            detailCard {
                SettingsActionRow(title: "연결 해제", color: .DANGER) {
                    viewModel.isDisconnectConfirmPresented = true
                }
                .padding(.leading, 2)
            }
            .padding(.top, 4)

            SettingsFootnote("연결을 해제하면 키가 키체인에서 지워지고 외부 전송 동의도 철회돼요. 일기는 그대로 남아요.")
                .padding(.top, 2)
        }
    }

    /// Device AI on with a saved key: provider and key are shown dimmed, only "연결 해제" works (4.4).
    private func standbyKeySection(_ connection: AIKeyConnection) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionLabel(title: "내 API 키로 연결 · 대기 중", isRegular: isRegular)

            detailCard {
                infoRow(label: "제공자", labelColor: .TEXT_TERTIARY) {
                    SettingsRowValue(text: connection.provider.displayName, color: .TEXT_TERTIARY)
                }
                infoDivider
                infoRow(label: "API 키", labelColor: .TEXT_TERTIARY) {
                    Text(connection.maskedKey)
                        .font(.system(size: 15, design: .monospaced))
                        .foregroundStyle(Color.TEXT_TERTIARY)
                        .lineLimit(1)
                }
                infoDivider
                SettingsActionRow(title: "연결 해제", color: .DANGER) {
                    viewModel.isDisconnectConfirmPresented = true
                }
                .padding(.leading, 2)
            }

            SettingsFootnote("연결을 해제하면 키가 키체인에서 지워지고 외부 전송 동의도 철회돼요. 일기는 그대로 남아요.")
                .padding(.top, 2)
        }
    }

    private func infoRow<Value: View>(
        label: String,
        labelColor: Color = .TEXT_PRIMARY,
        @ViewBuilder value: () -> Value
    ) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 16))
                .foregroundStyle(labelColor)
            Spacer(minLength: 12)
            value()
        }
        .padding(.horizontal, 16)
        .frame(minHeight: SettingsLayout.rowHeight)
    }

    private var infoDivider: some View {
        Rectangle()
            .fill(Color.HAIRLINE)
            .frame(height: 1)
            .padding(.leading, 16)
    }

    // MARK: - Helpers

    private var deviceName: String {
        UIDevice.current.userInterfaceIdiom == .pad ? "iPad" : "iPhone"
    }

    private func detailCard<Content: View>(@ViewBuilder content: @escaping () -> Content) -> some View {
        DetailCard(isRegular: isRegular, content: content)
    }

    private func relativeTime(_ date: Date) -> String {
        guard Date.now.timeIntervalSince(date) >= 60 else { return "방금" }
        let formatter = RelativeDateTimeFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        return formatter.localizedString(for: date, relativeTo: .now)
    }

    private func formattedDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        formatter.dateFormat = "M월 d일"
        return formatter.string(from: date)
    }
}

// MARK: - Sub-views

private struct KeyIssuePage: Identifiable {
    let url: URL
    var id: URL { url }
}

private struct SafariView: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> SFSafariViewController {
        SFSafariViewController(url: url)
    }

    func updateUIViewController(_ uiViewController: SFSafariViewController, context: Context) {}
}

private struct SectionLabel: View {
    let title: String
    let isRegular: Bool

    var body: some View {
        Text(title)
            .font(.system(size: 13, weight: isRegular ? .bold : .regular))
            .foregroundStyle(Color.TEXT_SECONDARY)
            .padding(.leading, isRegular ? 4 : 16)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct DetailCard<Content: View>: View {
    let isRegular: Bool
    @ViewBuilder var content: () -> Content

    private var shape: RoundedRectangle {
        RoundedRectangle(cornerRadius: isRegular ? SettingsLayout.tabletCardRadius : SettingsLayout.phoneCardRadius)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.SURFACE, in: shape)
        .overlay {
            if isRegular {
                shape.stroke(Color.HAIRLINE, lineWidth: 1)
            }
        }
    }
}

private struct StatusCard: View {
    enum Kind {
        /// "연결 안 됨" chosen by the user: no icon (4.1).
        case warning, success, plain
    }

    let kind: Kind
    let title: String
    let detail: String
    let caption: String?
    let isRegular: Bool

    var body: some View {
        DetailCard(isRegular: isRegular) {
            Group {
                if kind == .plain {
                    VStack(alignment: .leading, spacing: 4) {
                        titleText
                            .foregroundStyle(Color.TEXT_PRIMARY)
                        bodyText
                    }
                } else if isRegular {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 10) {
                            Image(systemName: kind == .warning ? "exclamationmark.triangle" : "checkmark.circle")
                                .font(.system(size: 18, weight: .semibold))
                                .accessibilityHidden(true)
                            titleText
                        }
                        .foregroundStyle(kind == .warning ? Color.WARNING_TEXT : Color.BRAND_PRIMARY)
                        bodyText
                    }
                } else {
                    HStack(alignment: .top, spacing: 12) {
                        Image(kind == .warning ? "status_disconnected" : "status_connected")
                            .resizable()
                            .frame(width: 36, height: 36)
                            .accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 4) {
                            titleText
                                .foregroundStyle(Color.TEXT_PRIMARY)
                            bodyText
                        }
                    }
                }
            }
            .padding(16)
        }
    }

    private var titleText: some View {
        Text(title)
            .font(.system(size: 17, weight: .bold))
    }

    private var bodyText: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(detail)
                .font(.system(size: 15))
                .lineSpacing(3)
                .foregroundStyle(Color.TEXT_PRIMARY)
                .fixedSize(horizontal: false, vertical: true)
            if let caption {
                Text(caption)
                    .font(.system(size: 14))
                    .foregroundStyle(Color.TEXT_SECONDARY)
            }
        }
    }
}

// MARK: - Consent sheet

struct SettingsAIConsentSheet: View {
    let provider: AIProvider
    let onAgree: () -> Void
    let onCancel: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Image("consent_tile")
                    .resizable()
                    .frame(width: 48, height: 48)
                    .padding(.bottom, 4)
                    .accessibilityHidden(true)

                Text("일기 내용이 \(provider.companyName) 서버로 전송돼요")
                    .font(.system(size: 22, weight: .semibold, design: .serif))
                    .foregroundStyle(Color.TEXT_PRIMARY)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier(AccessibilityID.AIConsentSheet.title)

                Text("AI 분석을 위해 일기 내용이 선택한 제공자(\(provider.companyName)) 서버로 전송됩니다. 요금과 데이터 처리는 입력한 키의 계정 정책을 따릅니다.")
                    .font(.system(size: 15))
                    .lineSpacing(5)
                    .foregroundStyle(Color.TEXT_PRIMARY)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityIdentifier(AccessibilityID.AIConsentSheet.message)

                VStack(alignment: .leading, spacing: 12) {
                    ConsentRow(isSent: true, text: "가능하면 기기에서 줄인 **요약·키워드**만 보내요")
                        .accessibilityIdentifier(AccessibilityID.AIConsentSheet.scopeItem(1))
                    ConsentRow(isSent: true, text: "조언에 꼭 필요할 때만 본문 일부를 보내요")
                        .accessibilityIdentifier(AccessibilityID.AIConsentSheet.scopeItem(2))
                    ConsentRow(isSent: false, text: "사진과 사진 캡션은 보내지 않아요")
                        .accessibilityIdentifier(AccessibilityID.AIConsentSheet.scopeItem(3))
                    ConsentRow(isSent: false, text: "개발자 서버는 거치지 않아요")
                        .accessibilityIdentifier(AccessibilityID.AIConsentSheet.scopeItem(4))
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color.SURFACE, in: .rect(cornerRadius: 20))
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier(AccessibilityID.AIConsentSheet.scope)
                .padding(.top, 8)

                Text("동의는 설정 › AI 연결의 ‘연결 해제’로 언제든 철회할 수 있어요.")
                    .font(.system(size: 13))
                    .lineSpacing(3)
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 4)
                    .accessibilityIdentifier(AccessibilityID.AIConsentSheet.withdrawNote)
            }
            .padding(.horizontal, 22)
            .padding(.top, 32)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaInset(edge: .bottom, spacing: 12) {
            VStack(spacing: 8) {
                Button(action: onAgree) {
                    Text("동의하고 연결")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(Color.BRAND_ON_PRIMARY)
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .background(Color.BRAND_PRIMARY, in: .capsule)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier(AccessibilityID.AIConsentSheet.agree)

                Button(action: onCancel) {
                    Text("취소")
                        .font(.system(size: 17))
                        .foregroundStyle(Color.BRAND_PRIMARY)
                        .frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier(AccessibilityID.AIConsentSheet.cancel)
            }
            .padding(.horizontal, 22)
            .padding(.bottom, 8)
        }
        .background(Color.CANVAS.ignoresSafeArea())
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.AIConsentSheet.screen)
    }
}

private struct ConsentRow: View {
    let isSent: Bool
    let text: LocalizedStringKey

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(isSent ? "consent_send" : "consent_not_send")
                .resizable()
                .frame(width: 20, height: 20)
                .accessibilityLabel(isSent ? "보내는 것" : "보내지 않는 것")

            Text(text)
                .font(.system(size: 15))
                .foregroundStyle(Color.TEXT_PRIMARY)
                .fixedSize(horizontal: false, vertical: true)
        }
        .accessibilityElement(children: .combine)
    }
}
