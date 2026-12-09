//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  SettingsView.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SwiftUI

enum SettingsDestination: Hashable {
    case aiConnection
    case privacyDescription
}

enum SettingsLayout {
    static let gutter: CGFloat = 20
    static let phoneCardRadius: CGFloat = 24
    static let tabletCardRadius: CGFloat = 16
    static let rowHeight: CGFloat = 50
    static let tileSize: CGFloat = 30
    static let tabletSidebarWidth: CGFloat = 381
}

struct SettingsView: View {

    var viewModel: SettingsViewModel
    /// True while a pushed detail screen should hide the phone tab bar.
    @Binding var isDetailPresented: Bool

    @State private var path: [SettingsDestination] = []
    /// The screen shown in the tablet's right pane.
    @State private var tabletDestination: SettingsDestination = .aiConnection
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(JournalViewModel.self) private var journalViewModel

    init(viewModel: SettingsViewModel, isDetailPresented: Binding<Bool> = .constant(false)) {
        self.viewModel = viewModel
        self._isDetailPresented = isDetailPresented
    }

    var body: some View {
        @Bindable var viewModel = viewModel
        Group {
            if horizontalSizeClass == .regular {
                tabletLayout
            } else {
                phoneLayout
            }
        }
        .sheet(isPresented: $viewModel.isDailyReminderSheetPresented) {
            SettingsAlertDailyWriteDatePickerView(
                isOn: viewModel.isDailyReminderOn,
                hour: viewModel.dailyReminderHour,
                minute: viewModel.dailyReminderMinute,
                onConfirm: { isOn, hour, minute in
                    Task { await viewModel.updateDailyReminder(isOn: isOn, hour: hour, minute: minute) }
                },
                onCancel: { viewModel.isDailyReminderSheetPresented = false }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
        .exportJournalsAlert(isPresented: $viewModel.isExportAlertPresented, journals: journalViewModel.entries)
    }

    @ViewBuilder
    private func destinationView(_ destination: SettingsDestination) -> some View {
        switch destination {
        case .aiConnection:
            SettingsAIConnectionDetailView(viewModel: viewModel)
        case .privacyDescription:
            SettingsInformationPrivacyDescriptionView(aiConnection: viewModel.aiConnection)
        }
    }

    private var phoneLayout: some View {
        NavigationStack(path: $path) {
            SettingsListContent(viewModel: viewModel, isRegular: false, selection: nil) { destination in
                path.append(destination)
            }
            .background(Color.SUNKEN.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: SettingsDestination.self) { destination in
                destinationView(destination)
            }
        }
        .onChange(of: path) { _, newPath in
            isDetailPresented = !newPath.isEmpty
        }
    }

    private var tabletLayout: some View {
        HStack(spacing: 0) {
            SettingsListContent(viewModel: viewModel, isRegular: true, selection: tabletDestination) { destination in
                tabletDestination = destination
            }
                .frame(width: SettingsLayout.tabletSidebarWidth)
                .background(Color.SUNKEN.ignoresSafeArea())

            Rectangle()
                .fill(Color.HAIRLINE)
                .frame(width: 1)
                .ignoresSafeArea()

            NavigationStack {
                destinationView(tabletDestination)
            }
            .id(tabletDestination)
            .frame(maxWidth: .infinity)
        }
    }
}

// MARK: - List

private struct SettingsListContent: View {

    @Bindable var viewModel: SettingsViewModel
    let isRegular: Bool
    /// The destination highlighted in the tablet list. `nil` on the phone.
    let selection: SettingsDestination?
    let onOpen: (SettingsDestination) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                Text("설정")
                    .font(.system(size: 30, weight: .semibold, design: .serif))
                    .foregroundStyle(Color.TEXT_PRIMARY)
                    .padding(.bottom, isRegular ? 4 : 0)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier(AccessibilityID.Settings.title)

                aiSection
                privacySection
                recordSection
                helpSection
            }
            .padding(.horizontal, SettingsLayout.gutter)
            .padding(.top, isRegular ? 12 : 36)
            .padding(.bottom, 32)
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Settings.screen)
    }

    private var aiSection: some View {
        SettingsSection(title: "AI", isRegular: isRegular, fill: isRegular ? Color.BRAND_CONTAINER : Color.SURFACE, identifier: AccessibilityID.Settings.section("ai")) {
            SettingsRow(
                tile: isRegular ? nil : "settings_tile_ai",
                title: "AI 연결",
                isSelected: selection == .aiConnection,
                action: { onOpen(.aiConnection) },
                identifier: AccessibilityID.Settings.aiConnection
            ) {
                SettingsRowValue(text: connectionValue, color: connectionValueColor)
                SettingsChevron(isSelected: selection == .aiConnection)
            }
        }
    }

    private var privacySection: some View {
        SettingsSection(title: "개인정보", isRegular: isRegular, identifier: AccessibilityID.Settings.section("privacy")) {
            SettingsRow(tile: tile("settings_tile_lock"), title: viewModel.biometricLockTitle, identifier: AccessibilityID.Settings.biometricLock) {
                Toggle(viewModel.biometricLockTitle, isOn: $viewModel.faceIDLocked)
                    .labelsHidden()
                    .tint(Color.BRAND_PRIMARY)
                    .accessibilityIdentifier(AccessibilityID.Settings.biometricLockToggle)
            }
            SettingsRowDivider(isRegular: isRegular)
            SettingsRow(
                tile: tile("settings_tile_data"),
                title: "데이터는 어디에 저장되나요?",
                isSelected: selection == .privacyDescription,
                action: { onOpen(.privacyDescription) },
                identifier: AccessibilityID.Settings.privacyDescription
            ) {
                SettingsChevron(isSelected: selection == .privacyDescription)
            }
        }
    }

    private var recordSection: some View {
        SettingsSection(title: "기록", isRegular: isRegular, identifier: AccessibilityID.Settings.section("record")) {
            SettingsRow(tile: tile("settings_tile_reminder"), title: "매일 쓰기 알림", action: { viewModel.isDailyReminderSheetPresented = true }, identifier: AccessibilityID.Settings.dailyReminder) {
                SettingsRowValue(text: viewModel.dailyReminderTime)
                SettingsChevron()
            }
            SettingsRowDivider(isRegular: isRegular)
            SettingsRow(tile: tile("settings_tile_export"), title: "기록 내보내기", action: { viewModel.isExportAlertPresented = true }, identifier: AccessibilityID.Settings.export) {
                SettingsChevron()
            }
        }
    }

    private var helpSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            SettingsSection(title: "도움말", isRegular: isRegular, identifier: AccessibilityID.Settings.section("help")) {
                SettingsRow(tile: tile("settings_tile_about"), title: "앱 정보", action: {}, identifier: AccessibilityID.Settings.appInfo) {
                    SettingsRowValue(text: viewModel.appVersion)
                    if isRegular {
                        SettingsChevron()
                    }
                }
            }

            SettingsFootnote("도움이 필요할 때는 App Store 혹은 Play Store 에 댓글을 남겨주시기 바랍니다.")
                .accessibilityIdentifier(AccessibilityID.Settings.helpNote)
                .padding(.top, isRegular ? 12 : 0)

            SettingsFootnote("AI가 만든 조언과 요약은 전문적인 상담이나 의료 조언을 대신하지 않아요.")
                .accessibilityIdentifier(AccessibilityID.Settings.aiDisclaimer)
                .padding(.top, isRegular ? 12 : 0)
        }
    }

    private func tile(_ name: String) -> String? {
        isRegular ? nil : name
    }

    private var connectionValue: String {
        switch viewModel.aiConnection {
        case .notConnected(.switchedOff): return "꺼짐"
        case .notConnected: return "연결 안 됨"
        case .deviceAI: return "기기 내장 AI"
        case .connected(let connection), .keyError(let connection):
            return "\(connection.provider.displayName) (내 키)"
        }
    }

    private var connectionValueColor: Color {
        if case .notConnected(let reason) = viewModel.aiConnection, reason != .switchedOff { return Color.WARNING_TEXT }
        return Color.TEXT_SECONDARY
    }
}

// MARK: - Reusable sub-views

/// A label above a white rounded group, shared by the list and the AI connection screen.
struct SettingsSection<Content: View>: View {

    var title: String?
    let isRegular: Bool
    var fill: Color = .SURFACE
    var identifier: String? = nil
    @ViewBuilder var content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title {
                Text(title)
                    .font(.system(size: 13, weight: isRegular ? .semibold : .regular))
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .padding(.leading, isRegular ? 8 : 16)
                    .accessibilityAddTraits(.isHeader)
            }

            VStack(spacing: 0) {
                content()
            }
            .background(fill, in: .rect(cornerRadius: isRegular ? SettingsLayout.tabletCardRadius : SettingsLayout.phoneCardRadius))
        }
        .settingsIdentifier(identifier, contain: true)
    }
}

struct SettingsRow<Trailing: View>: View {

    var tile: String?
    let title: String
    var isSelected = false
    var titleColor: Color = .TEXT_PRIMARY
    var action: (() -> Void)?
    var identifier: String? = nil
    @ViewBuilder var trailing: () -> Trailing

    var body: some View {
        if let action {
            Button {
                action()
            } label: {
                rowContent
            }
            .buttonStyle(.plain)
            .settingsIdentifier(identifier)
        } else {
            rowContent
                .settingsIdentifier(identifier, contain: true)
        }
    }

    private var rowContent: some View {
        HStack(spacing: 12) {
            if let tile {
                Image(tile)
                    .resizable()
                    .frame(width: SettingsLayout.tileSize, height: SettingsLayout.tileSize)
                    .accessibilityHidden(true)
            }

            Text(title)
                .font(.system(size: 16, weight: isSelected ? .bold : .regular))
                .foregroundStyle(isSelected ? Color.BRAND_ON_CONTAINER : titleColor)

            Spacer(minLength: 8)

            trailing()
        }
        .padding(.horizontal, 14)
        .frame(minHeight: SettingsLayout.rowHeight)
        .contentShape(.rect)
    }
}

/// A text-only tappable row, such as "키 변경" or "연결 해제".
struct SettingsActionRow: View {
    let title: String
    let color: Color
    let action: () -> Void

    var body: some View {
        SettingsRow(title: title, titleColor: color, action: action) {
            EmptyView()
        }
    }
}

struct SettingsRowValue: View {
    let text: String
    var color: Color = .TEXT_SECONDARY

    var body: some View {
        Text(text)
            .font(.system(size: 15))
            .foregroundStyle(color)
    }
}

struct SettingsChevron: View {
    var isSelected = false

    var body: some View {
        Image(isSelected ? "chevron_right" : "disclosure")
            .resizable()
            .frame(width: 20, height: 20)
            .accessibilityHidden(true)
    }
}

struct SettingsRowDivider: View {
    let isRegular: Bool

    var body: some View {
        Rectangle()
            .fill(Color.HAIRLINE)
            .frame(height: 1)
            .padding(.leading, isRegular ? 0 : 56)
    }
}

struct SettingsFootnote: View {
    let text: String

    init(_ text: String) {
        self.text = text
    }

    var body: some View {
        Text(text)
            .font(.system(size: 13))
            .lineSpacing(3)
            .foregroundStyle(Color.TEXT_SECONDARY)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 16)
    }
}

extension View {
    /// Adds an identifier only when one is given, so shared rows without one stay unchanged.
    @ViewBuilder
    func settingsIdentifier(_ identifier: String?, contain: Bool = false) -> some View {
        if let identifier {
            if contain {
                accessibilityElement(children: .contain).accessibilityIdentifier(identifier)
            } else {
                accessibilityIdentifier(identifier)
            }
        } else {
            self
        }
    }
}

// MARK: - Preview

#if DEBUG
extension SettingsViewModel {
    /// `deviceUnavailable` nil means the device AI can run, and the switch starts on.
    static func preview(
        deviceUnavailable: AIUnavailableReason?,
        isOnDeviceEnabled: Bool? = nil,
        connection: AIKeyConnection? = nil,
        key: String = ""
    ) -> SettingsViewModel {
        let settings = UserDefaults(suiteName: "preview.\(UUID().uuidString)") ?? .standard
        if let isOnDeviceEnabled {
            settings.set(isOnDeviceEnabled, forKey: "onDeviceEnabled")
            settings.set(true, forKey: "onDeviceDefaultApplied")
        }
        let viewModel = SettingsViewModel(
            keyTester: StubAIKeyTester(),
            keyStore: InMemoryAIKeyStore(stored: connection.map { StoredAIKey(key: "AIzaSyPreview3f9", connection: $0) }),
            settings: settings,
            deviceAvailability: { deviceUnavailable },
            biometricLockTitle: "Face ID로 잠금"
        )
        viewModel.apiKeyInput = key
        return viewModel
    }

    static let previewConnection = AIKeyConnection(
        provider: .gemini,
        maskedKey: "AIza••••••3f9",
        lastTestedAt: .now,
        consentGrantedAt: Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 30)) ?? .now
    )
}
#endif

private struct SettingsDetailPreview: View {
    let viewModel: SettingsViewModel

    var body: some View {
        NavigationStack {
            SettingsAIConnectionDetailView(viewModel: viewModel)
        }
    }
}

private let previewKey = "AIzaSyD00000000"

#if DEBUG
#Preview("settings") {
    SettingsView(viewModel: SettingsViewModel.preview(deviceUnavailable: nil))
        .environment(JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: Journal.homeSamples))))
}
#endif

#if DEBUG
#Preview("aiConnectionDetail") {
    SettingsDetailPreview(viewModel: SettingsViewModel.preview(
        deviceUnavailable: .unsupported,
        key: previewKey
    ))
}
#endif

#Preview("beforeConfirm") {
    SettingsAIConsentSheet(
        provider: AIProvider.gemini,
        onAgree: {},
        onCancel: {}
    )
}

#if DEBUG
#Preview("afterConfirm") {
    SettingsDetailPreview(viewModel: SettingsViewModel.preview(
        deviceUnavailable: nil,
        isOnDeviceEnabled: false,
        connection: SettingsViewModel.previewConnection
    ))
}
#endif

#if DEBUG
#Preview("confirmAIChange") {
    let viewModel = SettingsViewModel.preview(
        deviceUnavailable: nil,
        isOnDeviceEnabled: false,
        connection: SettingsViewModel.previewConnection
    )
    viewModel.requestOnDeviceEnabled(true)
    return SettingsDetailPreview(viewModel: viewModel)
}
#endif

#if DEBUG
#Preview("afterEnableDeviceAIButCloudAIKeyAlsoExist") {
    SettingsDetailPreview(viewModel: SettingsViewModel.preview(
        deviceUnavailable: nil,
        isOnDeviceEnabled: true,
        connection: SettingsViewModel.previewConnection
    ))
}
#endif

#if DEBUG
#Preview("deviceAIOff") {
    SettingsDetailPreview(viewModel: SettingsViewModel.preview(deviceUnavailable: nil, isOnDeviceEnabled: false))
}
#endif

#if DEBUG
#Preview("tablet-settings", traits: .fixedLayout(width: 1194, height: 834)) {
    SettingsView(viewModel: SettingsViewModel.preview(deviceUnavailable: .unsupported))
        .environment(\.horizontalSizeClass, .regular)
        .environment(JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: Journal.homeSamples))))
}
#endif
