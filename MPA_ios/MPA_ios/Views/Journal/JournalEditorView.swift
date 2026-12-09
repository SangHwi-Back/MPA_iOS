//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  JournalEditorView.swift
//  MPA_ios
//

import SwiftUI

/// 일기 작성/저장 화면. 디자인 시안(1.png = 새 일기, 2.png = 저장됨, 3.png = 날짜 선택)을 따른다.
/// 저장 전에는 "완료" 버튼으로 `JournalViewModel.addJournal`을 1회 호출해 저장하고,
/// 저장 후에는 저장 시각을 보여주는 상태로 전환된다 (서버/DB가 없어 이후 수정은 반영되지 않음).
struct JournalEditorView: View {
    private var onClose: () -> Void
    
    @State private var day: Date
    @State private var pendingDate: Date
    @State private var title: String = ""
    @State private var bodyText: String = ""
    @State private var prompt: String?
    @State private var showDatePicker = false
    @State private var journal: Journal
    @State private var mode: JournalEditorViewMode = .write
    /// Keywords reloaded from the text being edited. Applied on save, dropped on leaving without saving.
    @State private var draftKeywords: [JournalKeyword]?
    @State private var isReloadingKeywords = false
    /// Why the last reload failed (3.11). Nil while there is no failure.
    @State private var keywordReloadFailure: AIChatError.Reason?
    @State private var isDiscardAlertPresented = false
    
    @Environment(JournalViewModel.self) private var journalViewModel
    
    init(initialDate: Date? = nil, initialPrompt: String? = nil, onClose: @escaping () -> Void) {
        self.onClose = onClose
        let startDay = Calendar.current.startOfDay(for: initialDate ?? .now)
        _day = State(initialValue: startDay)
        _pendingDate = State(initialValue: startDay)
        _prompt = State(initialValue: initialPrompt)
        _journal = State(initialValue: Journal(day: startDay, prompt: initialPrompt))
    }
    
    private var isEmpty: Bool {
        title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        && bodyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    /// A new entry with something written, or an edit that differs from what is stored.
    private var hasUnsavedChanges: Bool {
        switch mode {
        case .write:
            return !isEmpty
        case .edit:
            return title != journal.title
                || bodyText != journal.body
                || day != journal.day
                || prompt != journal.prompt
                || draftKeywords != nil
        }
    }

    /// Keywords are shown only while editing a saved entry, never while writing a new one.
    private var showsKeywords: Bool {
        mode == .edit && journal.analysisState != .unavailable
    }

    private var editorKeywords: [JournalKeyword] {
        draftKeywords ?? journal.visibleKeywords
    }
    
    var body: some View {
        VStack(spacing: 0) {
            topBar
            
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    dateField
                    
                    if let prompt {
                        promptChip(prompt)
                    }
                    
                    titleField
                    bodyField
                    
                    if showsKeywords {
                        keywordsSection(editorKeywords)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
            }
            
            bottomToolbar
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Editor.screen)
        .background(Color.CANVAS)
        .toolbarVisibility(.hidden, for: .navigationBar)
        .onAppear {
            // A journal already written on this day opens in edit mode.
            if let existing = journalViewModel.journal(on: day) {
                journal = existing
                title = existing.title
                bodyText = existing.body
                prompt = existing.prompt ?? prompt
                mode = .edit
            }
        }
        .sheet(isPresented: $showDatePicker) {
            datePickerSheet
        }
        .interactiveDismissDisabled(hasUnsavedChanges)
        .navigationBarBackButtonHidden(hasUnsavedChanges)
        .alert("저장하지 않고 나갈까요?", isPresented: $isDiscardAlertPresented) {
            Button("나가기", role: .destructive, action: onClose)
                .accessibilityIdentifier(AccessibilityID.Editor.discardAlertLeave)
            Button("계속 쓰기", role: .cancel) {}
                .accessibilityIdentifier(AccessibilityID.Editor.discardAlertKeepWriting)
        } message: {
            Text("작성한 내용은 저장되지 않아요.")
        }
    }
    
    // MARK: - Top bar
    
    private var topBar: some View {
        HStack {
            closeButton
            Spacer()
            doneButton
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
    }

    private var closeButton: some View {
        Button {
            if hasUnsavedChanges {
                isDiscardAlertPresented = true
            } else {
                onClose()
            }
        } label: {
            Image(systemName: "xmark")
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(Color.TEXT_PRIMARY)
                .frame(width: 44, height: 44)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier(AccessibilityID.Editor.close)
    }

    private var doneButton: some View {
        Button {
            save()
            onClose()
        } label: {
            Text("완료")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(isEmpty ? Color.TEXT_TERTIARY : Color.BRAND_ON_PRIMARY)
                .padding(.horizontal, 20)
                .padding(.vertical, 10)
                .background(Capsule().fill(isEmpty ? Color.SUNKEN : Color.BRAND_PRIMARY))
        }
        .buttonStyle(.plain)
        .disabled(isEmpty)
        .accessibilityIdentifier(AccessibilityID.Editor.done)
    }
    
    /// Copies the edits into `journal` and stores it.
    private func save() {
        journal.day = day
        journal.title = title
        journal.body = bodyText
        journal.prompt = prompt
        switch mode {
        case .write:
            journalViewModel.saveNew(journal)
        case .edit:
            journal.editedAt = .now
            if let draftKeywords {
                journal.replaceKeywords(draftKeywords)
            }
            journalViewModel.save(journal)
        }
    }

    /// Extracts keywords from the text as it is now. Stored only when the entry is saved.
    private func reloadKeywords() async {
        isReloadingKeywords = true
        keywordReloadFailure = nil
        do {
            draftKeywords = try await journalViewModel.keywords(title: title, body: bodyText)
        } catch {
            keywordReloadFailure = AIChatError.Reason(error)
        }
        isReloadingKeywords = false
    }
    
    // MARK: - Date field
    
    private var dateField: some View {
        Button {
            pendingDate = day
            showDatePicker = true
        } label: {
            HStack(spacing: 4) {
                Text(formattedDate(day))
                    .font(.subheadline.weight(.semibold))
                Image(systemName: "chevron.down")
                    .font(.system(size: 12, weight: .semibold))
            }
            .foregroundStyle(Color.BRAND_PRIMARY)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier(AccessibilityID.Editor.date)
    }
    
    private func formattedDate(_ date: Date) -> String {
        let cal = Calendar.current
        let month = cal.component(.month, from: date)
        let dayNumber = cal.component(.day, from: date)
        let weekdayNames = ["일요일", "월요일", "화요일", "수요일", "목요일", "금요일", "토요일"]
        let idx = cal.component(.weekday, from: date) - 1
        return "\(month)월 \(dayNumber)일 \(weekdayNames[idx % 7])"
    }
    
    // MARK: - AI prompt chip
    
    private func promptChip(_ text: String) -> some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: "sparkles")
                .font(.system(size: 12))
                .foregroundStyle(Color.AI_ACCENT)
            Text(text)
                .font(.subheadline)
                .foregroundStyle(Color.BRAND_ON_CONTAINER)
            Spacer()
            Button {
                prompt = nil
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 14))
                    .foregroundStyle(Color.BRAND_ON_CONTAINER)
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier(AccessibilityID.Editor.promptRemove)
        }
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.BRAND_CONTAINER)
        )
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Editor.prompt)
    }
    
    // MARK: - Title & body
    
    private var titleField: some View {
        TextField("", text: $title, prompt: Text("오늘의 제목").foregroundStyle(Color.TEXT_TERTIARY))
            .font(.title2.weight(.semibold))
            .foregroundStyle(Color.TEXT_PRIMARY)
            .textFieldStyle(.plain)
            .accessibilityIdentifier(AccessibilityID.Editor.title)
    }
    
    private var bodyField: some View {
        ZStack(alignment: .topLeading) {
            if bodyText.isEmpty {
                Text("떠오르는 대로 몇 줄 적어보세요.")
                    .font(.body)
                    .foregroundStyle(Color.TEXT_TERTIARY)
                    .padding(.top, 8)
                    .padding(.leading, 5)
            }
            TextEditor(text: $bodyText)
                .font(.body)
                .foregroundStyle(Color.TEXT_PRIMARY)
                .scrollContentBackground(.hidden)
                .frame(minHeight: 280)
                .accessibilityIdentifier(AccessibilityID.Editor.body)
        }
    }
    
    // MARK: - Keywords (edit mode only)
    
    private func keywordsSection(_ keywords: [JournalKeyword]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 4) {
                Image(systemName: "sparkles")
                    .font(.system(size: 12))
                    .foregroundStyle(Color.AI_ACCENT)
                Text("이 일기에서 발견한 키워드")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(Color.AI_ACCENT)
                Spacer()
                reloadKeywordsButton
            }
            if let keywordReloadFailure {
                Text(Optional(keywordReloadFailure).keywordFailureMessage)
                    .font(.caption)
                    .foregroundStyle(Color.TEXT_SECONDARY)
                    .accessibilityIdentifier(AccessibilityID.Editor.keywordsFailed)
            }
            HStack(spacing: 8) {
                ForEach(Array(keywords.enumerated()), id: \.element.name) { offset, keyword in
                    Text(keyword.name)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(Color.TEXT_PRIMARY)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(Color.SUNKEN))
                        .accessibilityIdentifier(AccessibilityID.Editor.keyword(offset + 1))
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Editor.keywords)
    }
    
    private var reloadKeywordsButton: some View {
        Button {
            Task { await reloadKeywords() }
        } label: {
            Group {
                if isReloadingKeywords {
                    ProgressView()
                } else {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(Color.AI_ACCENT)
                }
            }
            .frame(width: 44, height: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(isReloadingKeywords || isEmpty)
        .accessibilityLabel("키워드 다시 불러오기")
        .accessibilityIdentifier(AccessibilityID.Editor.keywordsReload)
    }
    
    // MARK: - Bottom toolbar
    
    private var bottomToolbar: some View {
        HStack(spacing: 20) {
            Image(systemName: "photo")
                .foregroundStyle(Color.TEXT_SECONDARY)
                .accessibilityIdentifier(AccessibilityID.Editor.toolbarPhoto)
            Image(systemName: "mic")
                .foregroundStyle(Color.TEXT_SECONDARY)
                .accessibilityIdentifier(AccessibilityID.Editor.toolbarMic)
            HStack(spacing: 4) {
                Image(systemName: "sparkles")
                    .font(.system(size: 12))
                Text("글감")
                    .font(.caption.weight(.medium))
            }
            .foregroundStyle(Color.BRAND_ON_CONTAINER)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(Capsule().fill(Color.BRAND_CONTAINER))
            .accessibilityElement(children: .combine)
            .accessibilityIdentifier(AccessibilityID.Editor.toolbarPrompt)
            Spacer()
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(Color.CONTAINER)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(AccessibilityID.Editor.toolbar)
    }
    
    // MARK: - Date picker sheet
    
    private var datePickerSheet: some View {
        NavigationStack {
            DatePicker("날짜 선택", selection: $pendingDate, displayedComponents: .date)
                .datePickerStyle(.graphical)
                .tint(Color.BRAND_PRIMARY)
                .accessibilityIdentifier(AccessibilityID.Editor.datePickerCalendar)
                .padding()
                .navigationTitle("날짜 선택")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("취소") { showDatePicker = false }
                            .accessibilityIdentifier(AccessibilityID.Editor.datePickerCancel)
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("확인") {
                            day = Calendar.current.startOfDay(for: pendingDate)
                            showDatePicker = false
                        }
                        .accessibilityIdentifier(AccessibilityID.Editor.datePickerConfirm)
                    }
                }
        }
        .accessibilityIdentifier(AccessibilityID.Editor.datePicker)
        .presentationDetents([.medium])
    }
}

enum JournalEditorViewMode {
case write, edit
}

#Preview {
    JournalEditorView(onClose: {})
        .environment(JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository())))
}
