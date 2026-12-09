//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  JournalView.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SwiftUI

/*
 # uitest
 ## 개요
 - JournalView 는 일기를 쉽게 검색하고 생성하는 뷰 역할을 한다
 - 기기에 상관없이 같은 테스트를 진행한다
 ## 용어 정리
 - 준비 상태 (테스트 실행 인자로 만든다)
   - `[빈 상태]` : 일기 0개
 - `<오늘 yyyy-MM>`, `<오늘 yyyy-MM-dd>` : 테스트를 실행하는 날짜를 그 형식으로 쓴 값
 ## 테스트할 요소
 - 공통: `journal.screen` 이 보인다
 - [빈 상태] 공통: 시나리오 "일기 작성 후 목록·캘린더·상세"
   1. `journal.newJournalButton` 을 누르면 `editor.screen` 이 보인다
   2. `editor.title`, `editor.body` 에 아무 내용이나 입력하고, 입력한 내용과 `editor.date` 내용을 기억해 놓은 뒤 `editor.done` 을 누른다
   3. `journal.modeToggle.list` 를 누르면 `journal.list.<오늘 yyyy-MM>.item.1` 이 보이고 `journal.list.<오늘 yyyy-MM>.item.2` 는 없다
   4. `journal.list.<오늘 yyyy-MM>.item.1` 을 누르면 `detail.screen` 이 보인다
   5. `detail.edit` 을 누르면 `editor.screen` 이 보인다. 기억해 놓은 내용이 `editor.title`, `editor.body`, `editor.date` 에 정확히 들어있는지 확인한다
   6. `editor.close` 를 누르면 `journal.screen` 이 보인다
   7. `journal.modeToggle.calendar` 를 누르면 `journal.calendar`, `journal.calendar.month`, `journal.calendar.prev`, `journal.calendar.next`, `journal.calendar.day.<오늘 yyyy-MM-dd>` 가 보인다
   8. `journal.calendar.day.<오늘 yyyy-MM-dd>` 를 눌렀을 경우 `journal.calendar.entry.1` 이 보이거나 `detail.screen` 이 보인다. `detail.screen` 이 보이지 않을 경우 `journal.calendar.day.<오늘 yyyy-MM-dd>` 을 한번 더 누른다.
   9. `detail.back` 을 누르면 `journal.screen` 이 보인다
 - [빈 상태] 공통: 시나리오 "검색"
   1. `journal.newJournalButton` 을 누르면 `editor.screen` 이 보인다
   2. `editor.title`, `editor.body` 에 아무 내용이나 입력하고, 입력한 `editor.title` 내용을 기억해 놓은 뒤 `editor.done` 을 누른다
   3. `journal.search.field` 를 누르면 `journal.search.recent.1`, `journal.search.keyword.1`, `journal.search.result.1` 이 모두 없다
   4. `journal.search.field` 에 "aaaaaaaa" 를 입력하면 `journal.search.noResults` 가 보인다
   5. `journal.search.clear` 를 누르고 `journal.search.field` 를 탭하여 키보드를 호출한 뒤 기억해 놓은 제목을 입력하고 키보드 내 Search 버튼을 누른다. `journal.search.result.1` 이 보인다
   6. `journal.search.result.1` 을 누르면 `detail.screen` 이 보인다
   7. `detail.back` 을 누르면 `journal.screen` 이 보인다
   8. `journal.search.cancel` 을 누른 뒤 `journal.search.field` 를 누르면 `journal.search.recent.1` 이 보인다
   9. `journal.search.recent.1` 의 내용을 기억해 놓은 뒤 누르면, 기억해 놓은 내용이 `journal.search.field` 에 정확히 들어있는지 확인한다
   10. `journal.search.result.1` 이 보이고, 누르면 `detail.screen` 이 보인다
 */
struct JournalView: View {
    @Bindable var viewModel: JournalViewModel
    
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.journalCommentGenerator) private var journalCommentGenerator
    @State private var showFullscreenEntryRequest: JournalEditorRequest?
    @State private var openSwipeRowID: UUID?
    @State private var scrollPosition = ScrollPosition(edge: .top)
    /// Pushed entry details, by id. The keyword sheet can push another entry on top.
    @State private var detailPath: [JournalNavigationPath] = []
    
    /// Starts with this row swiped open. Used by previews.
    var initialOpenSwipeRowID: UUID? = nil

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        NavigationStack(path: $detailPath) {
            JournalContentsView(
                viewModel: viewModel,
                openSwipeRowID: $openSwipeRowID,
                scrollPosition: $scrollPosition,
                onOpenEntry: onOpenEntry,
                onEditEntry: onEditEntry,
                onOpenKeyword: onOpenKeyword,
                onOpenEditor: openEditor(on:)
            )
            .navigationDestination(for: JournalNavigationPath.self) { path in
                switch path {
                case .keyword(let keyword):
                    JournalCollectionView(
                        viewModel: viewModel,
                        keyword: keyword,
                        onOpenEntry: onOpenEntry
                    )
                case .detail(let journal):
                    detail(journal.id)
                case .editor(let journal):
                    JournalEditorView(
                        initialDate: journal.day,
                        onClose: { detailPath.removeLast() }
                    )
                }
            }
            .environment(\.editorRequest, $showFullscreenEntryRequest)
        }
        .overlay(alignment: .bottom) { undoToast }
        .animation(.easeInOut(duration: 0.2), value: viewModel.pendingDeletion?.journal.id)
        .navigationDestination(for: UUID.self) { id in
            detail(id)
        }
        .onAppear { openSwipeRowID = initialOpenSwipeRowID }
        .fullScreenCover(item: $showFullscreenEntryRequest) { request in
            JournalEditorView(
                initialDate: request.day,
                onClose: { showFullscreenEntryRequest = nil }
            )
        }
    }

    @ViewBuilder
    private func detail(_ id: UUID) -> some View {
        if let entry = viewModel.entries.first(where: { $0.id == id }) {
            JournalDetailView(
                journal: entry,
                generator: journalCommentGenerator,
                onOpenEntry: { detailPath.append(.detail($0)) },
                onEdit: onEditEntry,
                onDelete: { deleted in
                    // Back to the list first, then the undo toast (Part A 3.8).
                    detailPath.removeAll()
                    
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    viewModel.delete(deleted)
                }
            )
        }
    }
    
    /// Opens the entry detail (Part B).
    private func onOpenEntry(_ entry: Journal) {
        detailPath.append(.detail(entry))
    }
    
    private func openEditor(on day: Date) {
        showFullscreenEntryRequest = JournalEditorRequest(day: day)
    }
    
    /// Opens the editor for an existing entry (Part C).
    ///
    /// When detail view that using same entry exist, dismiss.
    private func onEditEntry(_ entry: Journal) {
        detailPath.append(.editor(entry))
        detailPath.removeAll { path in
            if case .detail(let _entry) = path, _entry == entry {
                return true
            }
            return false
        }
    }
    
    /// Opens the list of entries for a keyword. When nil, the list is pushed inside this tab.
    private func onOpenKeyword(_ keyword: String) {
        detailPath.append(.keyword(keyword))
    }

    @ViewBuilder
    private var undoToast: some View {
        if let deletion = viewModel.pendingDeletion {
            HStack(spacing: 12) {
                Text("‘\(deletion.journal.displayTitle)’을 삭제했어요")
                    .font(.system(size: 15))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                Spacer(minLength: 0)
                Button("실행 취소") { viewModel.undoDeletion() }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(Color.TOAST_ACTION)
                    .buttonStyle(.plain)
                    .accessibilityIdentifier(AccessibilityID.Journal.undoToastUndo)
            }
            .padding(.horizontal, 18)
            .frame(height: 52)
            .background(Capsule().fill(Color.TOAST_BACKGROUND))
            .padding(.horizontal, JournalLayout.phoneGutter)
            .padding(.bottom, 16)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier(AccessibilityID.Journal.undoToast)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        }
    }
}

// MARK: - List parts
enum JournalNavigationPath: Hashable {
    case keyword(String)
    case detail(Journal)
    case editor(Journal)
}


// MARK: - Previews

@MainActor
private func journalPreviewModel(
    mode: JournalViewMode = .list,
    entries: [Journal] = Journal.listSamples
) -> JournalViewModel {
    let calendar = Calendar(identifier: .gregorian)
    let october = { (day: Int) in calendar.date(from: DateComponents(year: 2026, month: 10, day: day))! }
    // An entry in an earlier month keeps the "previous month" arrow active, as in the design.
    let september = calendar.date(from: DateComponents(year: 2026, month: 9, day: 15))!
    let journals = mode == .calendar ? entries + [Journal(day: september, createdAt: september, title: "9월의 기록")] : entries
    let viewModel = JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: journals)))
    viewModel.today = october(30)
    viewModel.viewMode = mode
    viewModel.displayedMonth = october(1)
    viewModel.selectedDate = october(27)
    viewModel.keywordStageOverride = ["휴식": 0, "경청": 1, "솔직함": 2, "꾸준함": 3, "감사": 4]
    return viewModel
}

@MainActor
private func journalSwipePreviewModel() -> JournalViewModel {
    let deleted = Journal(title: "퇴근길 산책")
    let viewModel = journalPreviewModel(entries: Journal.listSamples + [deleted])
    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
    viewModel.delete(deleted, autoCommit: false)
    return viewModel
}

@MainActor
private func journalSearchPreviewModel() -> JournalViewModel {
    let viewModel = journalPreviewModel(entries: Journal.searchSamples)
    viewModel.isSearchActive = true
    viewModel.applySearch("경청")
    return viewModel
}

/// `JournalView` takes the view model directly; the detail and editor it opens read it from the environment.
private func journalPreview(_ viewModel: JournalViewModel, initialOpenSwipeRowID: UUID? = nil) -> some View {
    JournalView(viewModel: viewModel, initialOpenSwipeRowID: initialOpenSwipeRowID)
        .environment(viewModel)
}

private extension View {
    func journalTabletPreview() -> some View {
        environment(\.horizontalSizeClass, .regular)
    }
}

#Preview("listSegment") {
    journalPreview(journalPreviewModel())
}

#Preview("calendarSegment") {
    journalPreview(journalPreviewModel(mode: .calendar, entries: Journal.calendarSamples))
}

#Preview("emptyJournals") {
    journalPreview(journalPreviewModel(entries: []))
}

#Preview("listSwipe") {
    let viewModel = journalSwipePreviewModel()
    journalPreview(viewModel, initialOpenSwipeRowID: viewModel.entries[1].id)
}

#Preview("searching") {
    journalPreview(journalSearchPreviewModel())
}

#Preview("tablet-listSegment", traits: .fixedLayout(width: 1194, height: 834)) {
    journalPreview(journalPreviewModel())
        .journalTabletPreview()
}

#Preview("tablet-calendarSegment", traits: .fixedLayout(width: 1194, height: 834)) {
    journalPreview(journalPreviewModel(mode: .calendar))
        .journalTabletPreview()
}
