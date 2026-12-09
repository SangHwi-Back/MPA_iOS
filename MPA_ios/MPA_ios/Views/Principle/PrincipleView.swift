//
//  [NO AC] Spec: specs/principle/SCREEN_SPEC.md
//
//  PrincipleView.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SwiftUI

/// Where the 원칙 tab can push.
enum PrincipleRoute: Hashable {
    case detail(String)
    case entry(UUID)
    case keyword(String)
}

/// 원칙 tab (spec 3). "지나간 원칙" needs the rank history of a later step, so it stays hidden for now (3.3).
struct PrincipleView: View {
    @Bindable var journalViewModel: JournalViewModel

    @Environment(PrincipleStore.self) private var store
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.journalCommentGenerator) private var journalCommentGenerator

    @State private var path: [PrincipleRoute] = []
    @State private var isHiddenListPresented = false
    @State private var isPinLimitAlertPresented = false

    private var entries: [Journal] { journalViewModel.entries }
    private var principles: [Principle] { entries.principleList(preferences: store.preferences) }
    private var hiddenNames: [String] { entries.hiddenPrincipleNames(preferences: store.preferences) }
    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        NavigationStack(path: $path) {
            content
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier(AccessibilityID.Principle.screen)
                .background(Color.CANVAS)
                .navigationTitle("원칙")
                .navigationSubtitle(entries.count >= Principle.minimumEntries ? subtitle : "")
                .toolbar { moreMenu }
                .navigationDestination(for: PrincipleRoute.self, destination: destination)
        }
        .overlay(alignment: .bottom) { undoToast }
        .animation(.easeInOut(duration: 0.2), value: store.pendingHide)
        .sheet(isPresented: $isHiddenListPresented) {
            PrincipleHiddenListView(names: hiddenNames)
        }
        .alert("고정은 2개까지 할 수 있어요", isPresented: $isPinLimitAlertPresented) {
            Button("확인", role: .cancel) {}
                .accessibilityIdentifier(AccessibilityID.Principle.pinLimitAlertConfirm)
        } message: {
            Text("다른 원칙의 고정을 풀고 다시 시도해 주세요.")
        }
    }

    /// "일기 12개에서 찾았어요 · 10월 30일 갱신". Counted live for now, so the date is the newest entry (3.1).
    private var subtitle: String {
        let latest = entries.map(\.day).max() ?? .now
        return "일기 \(entries.count)개에서 찾았어요 · \(Principle.dayText(latest)) 갱신"
    }

    @ViewBuilder
    private var content: some View {
        if entries.count < Principle.minimumEntries {
            ScrollView {
                PrincipleProgressView(entryCount: entries.count)
                    .padding(.horizontal, isRegular ? 48 : 20)
                    .padding(.top, 16)
            }
        } else if isRegular {
            regularList
        } else {
            compactList
        }
    }

    // MARK: - iPhone: List with swipe actions (3.2)

    private var compactList: some View {
        List {
            Section {
                ForEach(Array(principles.enumerated()), id: \.element.id) { index, principle in
                    Button { path.append(.detail(principle.name)) } label: {
                        PrincipleRowView(principle: principle, maxCount: principles.first?.count ?? 1, showsChevron: false)
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier(AccessibilityID.Principle.currentItem(index + 1))
                    .listRowInsets(EdgeInsets(top: 0, leading: 20, bottom: 0, trailing: 20))
                    .listRowBackground(Color.CANVAS)
                    .listRowSeparatorTint(Color.HAIRLINE)
                    .alignmentGuide(.listRowSeparatorLeading) { _ in -20 }
                    .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                        Button { store.hide(principle.name) } label: {
                            Label("숨기기", systemImage: "eye.slash")
                        }
                        .tint(Color.TEXT_SECONDARY)
                        .accessibilityIdentifier(AccessibilityID.Principle.currentItemHide(index + 1))
                        Button { togglePin(principle.name) } label: {
                            Label(principle.isPinned ? "고정 해제" : "고정", systemImage: principle.isPinned ? "pin.slash" : "pin")
                        }
                        .tint(Color.BRAND_PRIMARY)
                        .accessibilityIdentifier(AccessibilityID.Principle.currentItemPin(index + 1))
                    }
                    .contextMenu { rowMenu(principle, index: index + 1) }
                }
            } header: {
                sectionLabel("지금의 원칙")
                    .listRowInsets(EdgeInsets(top: 16, leading: 20, bottom: 8, trailing: 20))
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .animation(.easeInOut(duration: 0.2), value: principles.map(\.name))
    }

    // MARK: - iPad: list card + bubbles

    /// Wide (iPad landscape): list and bubbles side by side, clear of the right tab bar.
    /// Narrower regular widths (iPad portrait, large iPhone landscape): bubbles go under the list.
    private var regularList: some View {
        GeometryReader { proxy in
            let isWide = proxy.size.width >= 1000
            ScrollView {
                let layout = isWide
                    ? AnyLayout(HStackLayout(alignment: .top, spacing: 40))
                    : AnyLayout(VStackLayout(alignment: .center, spacing: 32))
                layout {
                    principleCard
                    bubbles
                        .frame(width: isWide ? 420 : nil)
                        .frame(maxWidth: 420)
                }
                .padding(.leading, isWide ? 74 : 24)
                .padding(.trailing, isWide ? 112 : 24)
                .padding(.vertical, 24)
                .animation(.easeInOut(duration: 0.2), value: principles.map(\.name))
            }
        }
    }

    private var principleCard: some View {
                VStack(alignment: .leading, spacing: 0) {
                    sectionLabel("지금의 원칙")
                        .padding(.horizontal, 30)
                        .frame(height: 88, alignment: .center)
                    ForEach(Array(principles.enumerated()), id: \.element.id) { index, principle in
                        Divider().overlay(Color.HAIRLINE)
                        Button { path.append(.detail(principle.name)) } label: {
                            PrincipleRowView(principle: principle, maxCount: principles.first?.count ?? 1, showsChevron: true)
                                .padding(.horizontal, 30)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier(AccessibilityID.Principle.currentItem(index + 1))
                        .contextMenu { rowMenu(principle, index: index + 1) }
                    }
                }
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier(AccessibilityID.Principle.current)
                .background(RoundedRectangle(cornerRadius: 28, style: .continuous).fill(Color.SURFACE))
                .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(Color.HAIRLINE, lineWidth: 1))
                .frame(maxWidth: 1000)
    }

    private var bubbles: some View {
        VStack(spacing: 20) {
            HomeBubbleCloud(
                principles: entries.principles(preferences: store.preferences),
                onOpenEntry: { path.append(.entry($0.id)) }
            )
            .padding(12)
            .background(RoundedRectangle(cornerRadius: 28, style: .continuous).fill(Color.SUNKEN.opacity(0.5)))
            HomeBubbleLegend()
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Principle.bubbles)
    }

    // MARK: - Pieces

    private func sectionLabel(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(Color.TEXT_SECONDARY)
    }

    @ViewBuilder
    private func rowMenu(_ principle: Principle, index: Int) -> some View {
        Button { togglePin(principle.name) } label: {
            Label(principle.isPinned ? "고정 해제" : "고정", systemImage: principle.isPinned ? "pin.slash" : "pin")
        }
        .accessibilityIdentifier(AccessibilityID.Principle.currentItemPin(index))
        Button { store.hide(principle.name) } label: {
            Label("숨기기", systemImage: "eye.slash")
        }
        .accessibilityIdentifier(AccessibilityID.Principle.currentItemHide(index))
    }

    private func togglePin(_ name: String) {
        if !store.togglePin(name) { isPinLimitAlertPresented = true }
    }

    @ToolbarContentBuilder
    private var moreMenu: some ToolbarContent {
        ToolbarItem(placement: .topBarTrailing) {
            Menu {
                Button { isHiddenListPresented = true } label: {
                    Label("숨긴 원칙 보기(\(hiddenNames.count))", systemImage: "eye.slash")
                }
                .disabled(hiddenNames.isEmpty)
                .accessibilityIdentifier(AccessibilityID.Principle.moreHidden)
            } label: {
                Image(systemName: "ellipsis")
                    .foregroundStyle(Color.TEXT_PRIMARY)
            }
            .accessibilityLabel("더보기")
            .accessibilityIdentifier(AccessibilityID.Principle.more)
        }
    }

    @ViewBuilder
    private func destination(_ route: PrincipleRoute) -> some View {
        switch route {
        case .detail(let name):
            PrincipleDetailView(
                name: name,
                journalViewModel: journalViewModel,
                onOpenEntry: { path.append(.entry($0)) },
                onOpenAll: { path.append(.keyword(name)) },
                onHidden: { path.removeAll() }
            )
        case .entry(let id):
            if let entry = entries.first(where: { $0.id == id }) {
                JournalDetailView(
                    journal: entry,
                    generator: journalCommentGenerator,
                    onOpenEntry: { path.append(.entry($0.id)) },
                    onDelete: { deleted in
                        path.removeAll()
                        journalViewModel.delete(deleted)
                    },
                    onOpenPrinciple: { keyword in path.append(.detail(keyword)) }
                )
            }
        case .keyword(let keyword):
            JournalCollectionView(
                viewModel: journalViewModel,
                keyword: keyword,
                onOpenEntry: { path.append(.entry($0.id)) }
            )
        }
    }

    @ViewBuilder
    private var undoToast: some View {
        if let name = store.pendingHide {
            PrincipleUndoToast(text: "\(Principle.withObjectParticle(store.preferences.displayName(for: name))) 숨겼어요") { store.undoHide() }
        }
    }
}

// MARK: - Row (3.2)

/// Rank, recency dot, name with pin / "새로", "N편 · 마지막 …", and the frequency bar (iOS only).
struct PrincipleRowView: View {
    let principle: Principle
    let maxCount: Int
    let showsChevron: Bool

    var body: some View {
        HStack(spacing: 0) {
            Text("\(principle.rank)")
                .font(.system(size: 22, weight: .semibold, design: .serif))
                .foregroundStyle(Color.TEXT_SECONDARY)
                .frame(width: 30, alignment: .leading)
            Circle()
                .fill(principle.color)
                .frame(width: 30, height: 30)
                .padding(.leading, 12)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 8) {
                    Text(principle.displayName)
                        .font(.system(size: 19, weight: .bold))
                        .foregroundStyle(Color.TEXT_PRIMARY)
                        .lineLimit(1)
                    if principle.isPinned && !showsChevron {
                        Image(systemName: "pin.fill")
                            .font(.system(size: 12))
                            .foregroundStyle(Color.BRAND_PRIMARY)
                            .accessibilityLabel("고정됨")
                    }
                }
                Text(principle.rowSubtitle)
                    .font(.system(size: 14))
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .lineLimit(1)
            }
            .padding(.leading, 12)
            .layoutPriority(1)
            Spacer(minLength: 16)
            frequencyBar
            if showsChevron {
                // The card layout puts the pin between the bar and › (tablet/principle.png).
                Image(systemName: "pin.fill")
                    .font(.system(size: 14))
                    .foregroundStyle(Color.BRAND_PRIMARY)
                    .opacity(principle.isPinned ? 1 : 0)
                    .accessibilityHidden(true)
                    .padding(.leading, 16)
                Image(systemName: "chevron.right")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .padding(.leading, 16)
            }
        }
        .frame(height: 64)
        .padding(.vertical, 6)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(principle.rank)위 \(principle.displayName), \(principle.rowSubtitle), \(principle.recencyText)")
        .accessibilityHint("상세 보기")
    }

    /// Ratio to the first place (3.2).
    private var frequencyBar: some View {
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.SUNKEN)
                Capsule()
                    .fill(showsChevron ? principle.color : Color.TEXT_SECONDARY.opacity(0.8))
                    .frame(width: proxy.size.width * CGFloat(principle.count) / CGFloat(max(maxCount, 1)))
            }
        }
        .frame(minWidth: showsChevron ? 64 : 48, maxWidth: showsChevron ? 160 : 64)
        .frame(height: 6)
        .accessibilityHidden(true)
    }
}

// MARK: - Empty state (3.4)

/// Fewer than 3 entries: the same progress and words as the home (Home 3.9).
private struct PrincipleProgressView: View {
    let entryCount: Int

    var body: some View {
        HStack(spacing: 24) {
            ZStack {
                Circle().stroke(Color.PRINCIPLE1, lineWidth: 2).frame(width: 40, height: 40).offset(x: -10, y: 6)
                Circle().stroke(Color.PRINCIPLE3, lineWidth: 2).frame(width: 22, height: 22).offset(x: 16, y: -14)
                Circle().stroke(Color.TEXT_TERTIARY, style: StrokeStyle(lineWidth: 1.5, dash: [3, 3]))
                    .frame(width: 16, height: 16).offset(x: 20, y: 22)
            }
            .frame(width: 64, height: 64)
            .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 12) {
                Text("일기가 3개 이상 쌓이면\n원칙을 찾아드려요")
                    .font(.system(size: 16))
                    .lineSpacing(4)
                    .foregroundStyle(Color.TEXT_PRIMARY)
                HStack(spacing: 8) {
                    ForEach(0..<Principle.minimumEntries, id: \.self) { index in
                        Capsule()
                            .fill(index < entryCount ? Color.BRAND_PRIMARY : Color.SUNKEN)
                            .frame(width: 28, height: 6)
                    }
                    Text("\(entryCount) / \(Principle.minimumEntries)")
                        .font(.system(size: 14))
                        .foregroundStyle(Color.TEXT_SECONDARY)
                        .padding(.leading, 4)
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("원칙 분석까지 \(entryCount) / \(Principle.minimumEntries)")
                .accessibilityIdentifier(AccessibilityID.Principle.emptyProgress)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay {
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(Color.HAIRLINE, style: StrokeStyle(lineWidth: 1, dash: [5, 4]))
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Principle.empty)
    }
}

// MARK: - Hidden list (spec 2 "숨김")

private struct PrincipleHiddenListView: View {
    let names: [String]

    @Environment(PrincipleStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                ForEach(Array(names.enumerated()), id: \.element) { index, name in
                    HStack {
                        Text(store.preferences.displayName(for: name))
                            .font(.system(size: 17))
                            .foregroundStyle(Color.TEXT_PRIMARY)
                        Spacer()
                        Button("다시 보이기") { store.unhide(name) }
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(Color.BRAND_PRIMARY)
                            .buttonStyle(.plain)
                            .accessibilityIdentifier(AccessibilityID.Principle.hiddenListItemUnhide(index + 1))
                    }
                    .accessibilityElement(children: .contain)
                    .accessibilityIdentifier(AccessibilityID.Principle.hiddenListItem(index + 1))
                }
            }
            .overlay {
                if names.isEmpty {
                    Text("숨긴 원칙이 없어요")
                        .font(.system(size: 15))
                        .foregroundStyle(Color.TEXT_SECONDARY)
                        .accessibilityIdentifier(AccessibilityID.Principle.hiddenListEmpty)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier(AccessibilityID.Principle.hiddenList)
            .navigationTitle("숨긴 원칙")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("완료") { dismiss() }
                        .accessibilityIdentifier(AccessibilityID.Principle.hiddenListDone)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Undo toast (3.2, 4.1)

struct PrincipleUndoToast: View {
    let text: String
    let onUndo: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Text(text)
                .font(.system(size: 15))
                .foregroundStyle(.white)
                .lineLimit(1)
            Spacer(minLength: 0)
            Button("실행 취소", action: onUndo)
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(Color.TOAST_ACTION)
                .buttonStyle(.plain)
                .accessibilityIdentifier(AccessibilityID.Principle.undoToastUndo)
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Principle.undoToast)
        .padding(.horizontal, 18)
        .frame(height: 52)
        .background(Capsule().fill(Color.TOAST_BACKGROUND))
        .padding(.horizontal, 20)
        .padding(.bottom, 96)
        .transition(.move(edge: .bottom).combined(with: .opacity))
    }
}

// MARK: - Previews

@MainActor
private func principlePreviewModel(_ journals: [Journal] = Journal.listSamples) -> JournalViewModel {
    JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: journals)))
}

@MainActor
private func principlePreviewStore() -> PrincipleStore {
    PrincipleStore(defaults: UserDefaults(suiteName: "principle.preview") ?? .standard)
}

#Preview("principle") {
    PrincipleView(journalViewModel: principlePreviewModel())
        .environment(principlePreviewStore())
}

#Preview("principle-empty") {
    PrincipleView(journalViewModel: principlePreviewModel(Array(Journal.listSamples.prefix(2))))
        .environment(principlePreviewStore())
}

#Preview("tablet-principle", traits: .fixedLayout(width: 1194, height: 834)) {
    PrincipleView(journalViewModel: principlePreviewModel())
        .environment(principlePreviewStore())
        .environment(\.horizontalSizeClass, .regular)
}
