//
//  [NO AC] Spec: specs/principle/SCREEN_SPEC.md
//
//  PrincipleDetailView.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SwiftUI

/// 원칙 상세 (spec 4). The AI definition card (4.3) and "다시 분석" come with the nightly analysis step.
struct PrincipleDetailView: View {
    /// Keyword name of the principle.
    let name: String
    @Bindable var journalViewModel: JournalViewModel
    var onOpenEntry: (UUID) -> Void
    var onOpenAll: () -> Void
    /// Called after "숨기기", which goes back to the list (4.1).
    var onHidden: () -> Void

    @Environment(PrincipleStore.self) private var store
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    /// Index into `weeklyCounts` of the week the chart filters by (4.5).
    @State private var selectedWeek: Int?
    @State private var isRenamePresented = false
    @State private var renameText = ""
    @State private var isPinLimitAlertPresented = false

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var principle: Principle? {
        journalViewModel.entries.principleList(preferences: store.preferences).first { $0.name == name }
    }

    var body: some View {
        Group {
            if let principle {
                GeometryReader { proxy in
                ScrollView {
                    if isRegular {
                        // Two columns only when wide (iPad landscape), clear of the right tab bar.
                        // Narrower regular widths stack the same cards in one column.
                        let isWide = proxy.size.width >= 1000
                        let layout = isWide
                            ? AnyLayout(HStackLayout(alignment: .top, spacing: 48))
                            : AnyLayout(VStackLayout(alignment: .leading, spacing: 32))
                        layout {
                            VStack(alignment: .leading, spacing: 32) {
                                header(principle)
                                stats(principle)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            VStack(spacing: 32) {
                                chart(principle)
                                    .padding(30)
                                    .background(cardBackground)
                                related(principle)
                                    .background(cardBackground)
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .padding(.leading, isWide ? 74 : 32)
                        .padding(.trailing, isWide ? 112 : 32)
                        .padding(.vertical, 24)
                    } else {
                        VStack(alignment: .leading, spacing: 28) {
                            header(principle)
                            stats(principle)
                            chart(principle)
                            related(principle)
                        }
                        .padding(.horizontal, 20)
                        .padding(.top, 8)
                        .padding(.bottom, 32)
                    }
                }
                }
                .toolbar { toolbar(principle) }
            } else {
                // Hidden or no longer in the list.
                ContentUnavailableView("원칙을 찾을 수 없어요", systemImage: "circle.dashed")
                    .accessibilityIdentifier(AccessibilityID.PrincipleDetail.notFound)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.PrincipleDetail.screen)
        .background(Color.CANVAS)
        .navigationBarTitleDisplayMode(.inline)
        .alert("이름 바꾸기", isPresented: $isRenamePresented) {
            TextField(name, text: $renameText)
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.renameAlertField)
            Button("취소", role: .cancel) {}
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.renameAlertCancel)
            Button("저장") { store.rename(name, to: renameText) }
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.renameAlertSave)
        } message: {
            Text("비우면 원래 이름(\(name))으로 돌아가요.")
        }
        .alert("고정은 2개까지 할 수 있어요", isPresented: $isPinLimitAlertPresented) {
            Button("확인", role: .cancel) {}
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.pinLimitAlertConfirm)
        } message: {
            Text("다른 원칙의 고정을 풀고 다시 시도해 주세요.")
        }
    }

    private var cardBackground: some View {
        RoundedRectangle(cornerRadius: 28, style: .continuous)
            .fill(Color.SURFACE)
            .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(Color.HAIRLINE, lineWidth: 1))
    }

    // MARK: - 4.1 Pin + more in one glass capsule

    @ToolbarContentBuilder
    private func toolbar(_ principle: Principle) -> some ToolbarContent {
        ToolbarItemGroup(placement: .topBarTrailing) {
            Button {
                if !store.togglePin(name) { isPinLimitAlertPresented = true }
            } label: {
                Image(systemName: principle.isPinned ? "pin.fill" : "pin")
                    .foregroundStyle(principle.isPinned ? Color.BRAND_PRIMARY : Color.TEXT_PRIMARY)
            }
            .accessibilityLabel(principle.isPinned ? "고정 해제" : "고정")
            .accessibilityIdentifier(AccessibilityID.PrincipleDetail.pin)
            Menu {
                Button {
                    renameText = principle.displayName
                    isRenamePresented = true
                } label: {
                    Label("이름 바꾸기", systemImage: "pencil")
                }
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.moreRename)
                Button(role: .destructive) {
                    onHidden()
                    store.hide(name)
                } label: {
                    Label("숨기기", systemImage: "eye.slash")
                }
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.moreHide)
            } label: {
                Image(systemName: "ellipsis")
                    .foregroundStyle(Color.TEXT_PRIMARY)
            }
            .accessibilityLabel("더보기")
            .accessibilityIdentifier(AccessibilityID.PrincipleDetail.more)
        }
    }

    // MARK: - 4.2 Header

    private func header(_ principle: Principle) -> some View {
        HStack(spacing: 22) {
            Circle()
                .fill(principle.color)
                .frame(width: 56, height: 56)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 6) {
                Text(principle.displayName)
                    .font(.system(size: 34, weight: .bold, design: .serif))
                    .foregroundStyle(Color.TEXT_PRIMARY)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                Text(principle.detailSubtitle)
                    .font(.system(size: 16))
                    .foregroundStyle(Color.TEXT_SECONDARY)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(AccessibilityID.PrincipleDetail.header)
    }

    // MARK: - 4.4 Three numbers (no action)

    @ViewBuilder
    private func stats(_ principle: Principle) -> some View {
        let items = [
            (Principle.dayText(principle.firstSeen), "처음 등장"),
            ("\(principle.count)편", "관련 일기"),
            (Principle.dayText(principle.lastSeen), "마지막"),
        ]
        let ids = [AccessibilityID.PrincipleDetail.statsFirstSeen, AccessibilityID.PrincipleDetail.statsCount, AccessibilityID.PrincipleDetail.statsLastSeen]
        if isRegular {
            HStack(spacing: 16) {
                ForEach(Array(items.enumerated()), id: \.element.1) { index, item in
                    statCell(value: item.0, label: item.1, alignment: .leading)
                        .padding(.horizontal, 22)
                        .padding(.vertical, 20)
                        .background(cardBackground)
                        .accessibilityIdentifier(ids[index])
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier(AccessibilityID.PrincipleDetail.stats)
        } else {
            HStack(spacing: 0) {
                ForEach(Array(items.enumerated()), id: \.offset) { index, item in
                    if index > 0 { Divider().overlay(Color.HAIRLINE) }
                    statCell(value: item.0, label: item.1, alignment: .center)
                        .padding(.vertical, 16)
                        .accessibilityIdentifier(ids[index])
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Color.SURFACE))
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(Color.HAIRLINE, lineWidth: 1))
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier(AccessibilityID.PrincipleDetail.stats)
        }
    }

    private func statCell(value: String, label: String, alignment: HorizontalAlignment) -> some View {
        VStack(alignment: alignment, spacing: 4) {
            Text(value)
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(Color.TEXT_PRIMARY)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(label)
                .font(.system(size: 14))
                .foregroundStyle(Color.TEXT_SECONDARY)
        }
        .frame(maxWidth: .infinity, alignment: alignment == .leading ? .leading : .center)
        .accessibilityElement(children: .combine)
    }

    // MARK: - 4.5 Last 8 weeks

    private func chart(_ principle: Principle) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            Text("최근 8주 등장 횟수")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(isRegular ? Color.TEXT_PRIMARY : Color.TEXT_SECONDARY)
            PrincipleWeekChart(
                counts: principle.weeklyCounts,
                weekStarts: Principle.weekStarts(),
                isLarge: isRegular,
                selectedWeek: $selectedWeek
            )
        }
    }

    // MARK: - 4.6 Related entries

    private func related(_ principle: Principle) -> some View {
        let entries = relatedEntries(principle)
        return VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("관련 일기")
                    .font(.system(size: isRegular ? 19 : 16, weight: .semibold))
                    .foregroundStyle(isRegular ? Color.TEXT_PRIMARY : Color.TEXT_SECONDARY)
                Spacer()
                Button("\(principle.count)편 모두 보기", action: onOpenAll)
                    .font(.system(size: 16))
                    .foregroundStyle(Color.BRAND_PRIMARY)
                    .buttonStyle(.plain)
                    .accessibilityIdentifier(AccessibilityID.PrincipleDetail.relatedSeeAll)
            }
            .padding(.horizontal, isRegular ? 30 : 0)
            .padding(.vertical, isRegular ? 20 : 12)
            ForEach(Array(entries.enumerated()), id: \.element.id) { index, entry in
                Divider().overlay(Color.HAIRLINE)
                Button { onOpenEntry(entry.id) } label: {
                    relatedRow(entry)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier(AccessibilityID.PrincipleDetail.relatedItem(index + 1))
            }
            if entries.isEmpty {
                Divider().overlay(Color.HAIRLINE)
                Text("이 주에는 관련 일기가 없어요")
                    .font(.system(size: 15))
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .padding(.vertical, 20)
                    .padding(.horizontal, isRegular ? 30 : 0)
                    .accessibilityIdentifier(AccessibilityID.PrincipleDetail.relatedEmpty)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.PrincipleDetail.related)
    }

    @ViewBuilder
    private func relatedRow(_ entry: Journal) -> some View {
        let date = Principle.dayText(entry.day)
        Group {
            if isRegular {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(date).font(.system(size: 15)).foregroundStyle(Color.TEXT_SECONDARY)
                        Text(entry.displayTitle).font(.system(size: 19, weight: .semibold)).foregroundStyle(Color.TEXT_PRIMARY)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(Color.TEXT_SECONDARY)
                }
                .padding(.horizontal, 30)
                .padding(.vertical, 16)
            } else {
                HStack(spacing: 20) {
                    Text(date)
                        .font(.system(size: 15))
                        .foregroundStyle(Color.TEXT_SECONDARY)
                        .frame(width: 76, alignment: .leading)
                    Text(entry.displayTitle)
                        .font(.system(size: 17))
                        .foregroundStyle(Color.TEXT_PRIMARY)
                        .lineLimit(1)
                    Spacer(minLength: 0)
                }
                .padding(.vertical, 18)
            }
        }
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }

    /// The newest 3, or only the selected week's entries (4.5, 4.6).
    private func relatedEntries(_ principle: Principle) -> [Journal] {
        let byID = Dictionary(uniqueKeysWithValues: journalViewModel.entries.map { ($0.id, $0) })
        let all = principle.relatedEntryIDs.compactMap { byID[$0] }
        guard let selectedWeek else { return Array(all.prefix(3)) }
        let starts = Principle.weekStarts()
        let start = starts[selectedWeek]
        let end = Calendar.current.date(byAdding: .weekOfYear, value: 1, to: start) ?? start
        return all.filter { $0.day >= start && $0.day < end }
    }
}

// MARK: - Week chart (4.5)

/// 8 weekly bars. This week is brand color, an empty week is a 2pt floor line. Tapping a bar filters the
/// related entries; tapping it again clears the filter.
struct PrincipleWeekChart: View {
    let counts: [Int]
    let weekStarts: [Date]
    /// iPad card: larger bars. iPhone: 18pt wide, 48pt tall at most (ios/detail.png).
    var isLarge = false
    @Binding var selectedWeek: Int?

    private var height: CGFloat { isLarge ? 96 : 48 }
    private var barWidth: CGFloat { isLarge ? 36 : 18 }

    var body: some View {
        let maxCount = max(counts.max() ?? 1, 1)
        HStack(alignment: .bottom, spacing: 0) {
            ForEach(counts.indices, id: \.self) { index in
                let isThisWeek = index == counts.count - 1
                let isDimmed = selectedWeek != nil && selectedWeek != index
                VStack(spacing: 8) {
                    Group {
                        if counts[index] == 0 {
                            Capsule().fill(Color.HAIRLINE).frame(width: barWidth, height: 2)
                        } else {
                            UnevenRoundedRectangle(topLeadingRadius: 6, topTrailingRadius: 6, style: .continuous)
                                .fill(isThisWeek ? Color.BRAND_PRIMARY : Color.TEXT_TERTIARY.opacity(0.45))
                                .frame(width: barWidth, height: height * CGFloat(counts[index]) / CGFloat(maxCount))
                        }
                    }
                    .frame(height: height, alignment: .bottom)
                    Text(isThisWeek ? "이번 주" : label(weekStarts[safe: index]))
                        .font(.system(size: 14, weight: isThisWeek ? .bold : .regular))
                        .foregroundStyle(isThisWeek ? Color.BRAND_PRIMARY : Color.TEXT_SECONDARY)
                        .lineLimit(1)
                        .fixedSize()
                }
                .opacity(isDimmed ? 0.35 : 1)
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
                .onTapGesture {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        selectedWeek = selectedWeek == index ? nil : index
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(isThisWeek ? "이번 주" : label(weekStarts[safe: index])) \(counts[index])번")
                .accessibilityAddTraits(selectedWeek == index ? [.isButton, .isSelected] : .isButton)
                .accessibilityIdentifier(weekStarts[safe: index].map(AccessibilityID.PrincipleDetail.chartBar) ?? "")
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.PrincipleDetail.chart)
        .accessibilityLabel("최근 8주 동안 \(counts.reduce(0, +))번, 이번 주 \(counts.last ?? 0)번")
    }

    private func label(_ date: Date?) -> String {
        guard let date else { return "" }
        let parts = Calendar.current.dateComponents([.month, .day], from: date)
        return "\(parts.month ?? 0)/\(parts.day ?? 0)"
    }
}

private extension Array {
    subscript(safe index: Int) -> Element? { indices.contains(index) ? self[index] : nil }
}

// MARK: - Previews

@MainActor
private func detailPreviewModel() -> JournalViewModel {
    JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: Journal.listSamples)))
}

#Preview("detail") {
    let model = detailPreviewModel()
    let name = model.entries.principleList().first?.name ?? "경청"
    NavigationStack {
        PrincipleDetailView(name: name, journalViewModel: model, onOpenEntry: { _ in }, onOpenAll: {}, onHidden: {})
    }
    .environment(PrincipleStore(defaults: UserDefaults(suiteName: "principle.preview") ?? .standard))
}

#Preview("tablet-detail", traits: .fixedLayout(width: 1194, height: 834)) {
    let model = detailPreviewModel()
    let name = model.entries.principleList().first?.name ?? "경청"
    NavigationStack {
        PrincipleDetailView(name: name, journalViewModel: model, onOpenEntry: { _ in }, onOpenAll: {}, onHidden: {})
    }
    .environment(PrincipleStore(defaults: UserDefaults(suiteName: "principle.preview") ?? .standard))
    .environment(\.horizontalSizeClass, .regular)
}
