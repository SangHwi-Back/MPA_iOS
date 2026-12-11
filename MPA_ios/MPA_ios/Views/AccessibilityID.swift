//
//  [NO AC]
//
//  AccessibilityID.swift
//  MPA_ios
//
//  UI test identifiers. The strings must match Android `TestTags.kt` exactly.
//

import Foundation

enum AccessibilityID {
    /// AI cards shared by several screens (`ai.card.<kind>`).
    enum AICard {
        static let homeAdvice = "ai.card.homeAdvice"
        static let homeWeekly = "ai.card.homeWeekly"
        static let journalComment = "ai.card.journalComment"

        static func text(_ card: String) -> String { "\(card).text" }
        static func sourceLabel(_ card: String) -> String { "\(card).sourceLabel" }
        static func retry(_ card: String) -> String { "\(card).retry" }
        static func checkKey(_ card: String) -> String { "\(card).checkKey" }
        static func feedbackUp(_ card: String) -> String { "\(card).feedbackUp" }
        static func feedbackDown(_ card: String) -> String { "\(card).feedbackDown" }
        static func regenerate(_ card: String) -> String { "\(card).regenerate" }
        static func moreAdvice(_ card: String) -> String { "\(card).moreAdvice" }
        /// Header that expands or collapses a card.
        static func toggle(_ card: String) -> String { "\(card).toggle" }
        /// Source chip, numbered from 1 in display order.
        static func source(_ card: String, _ index: Int) -> String { "\(card).source.\(index)" }
    }

    enum AI {
        static let helpCard = "ai.helpCard"
        static let helpCardCall = "ai.helpCard.call"
        static let helpCardResources = "ai.helpCard.resources"
    }

    enum Home {
        static let screen = "home.screen"
        static let greeting = "home.greeting"
        static let date = "home.date"
        static let newJournalButton = "home.newJournalButton"
        static let aiWarningButton = "home.aiWarningButton"

        static let prompt = "home.prompt"
        static let promptText = "home.prompt.text"
        static let promptWrite = "home.prompt.write"
        static let promptAnother = "home.prompt.another"

        static let todayPreview = "home.todayPreview"

        static let principles = "home.principles"
        static let principlesHeader = "home.principles.header"
        static let principlesSeeAll = "home.principles.seeAll"
        static let principlesLegend = "home.principles.legend"
        static let principlesProgress = "home.principles.progress"
        static func principlesBubble(_ name: String) -> String { "home.principles.bubble.\(name)" }

        static let weeklySummaryLine = "home.weekly.summaryLine"

        static let empty = "home.empty"
        static func emptyExample(_ index: Int) -> String { "home.empty.example.\(index)" }
        static let privacyNote = "home.privacyNote"

        static let todayCard = "home.todayCard"
        static let todayCardWrite = "home.todayCard.write"

        static let weekStrip = "home.weekStrip"
        static let weekStripCalendar = "home.weekStrip.calendar"
        static func weekStripDay(_ date: Date) -> String { "home.weekStrip.day.\(AccessibilityID.dayKey(date))" }

        static let recent = "home.recent"
        static let recentSeeAll = "home.recent.seeAll"
        static func recentItem(_ index: Int) -> String { "home.recent.item.\(index)" }

        // iPad drawer
        static let drawer = "home.drawer"
        static let drawerCalendarToggle = "home.drawer.calendarToggle"
        static let drawerSeeAll = "home.drawer.seeAll"
        static func drawerItem(_ index: Int) -> String { "home.drawer.item.\(index)" }
        static let drawerCalendarMonth = "home.drawer.calendar.month"
        static let drawerCalendarPrev = "home.drawer.calendar.prev"
        static let drawerCalendarNext = "home.drawer.calendar.next"
        static func drawerCalendarDay(_ date: Date) -> String { "home.drawer.calendar.day.\(AccessibilityID.dayKey(date))" }
        static let drawerCalendarSelectedHeader = "home.drawer.calendar.selectedHeader"
        static func drawerCalendarEntry(_ index: Int) -> String { "home.drawer.calendar.entry.\(index)" }
    }

    // Journal › 기록 (리스트 / 캘린더 / 검색)
    enum Journal {
        static let screen = "journal.screen"
        /// iPad header only; the phone uses the navigation bar's Large Title.
        static let title = "journal.title"
        static let newJournalButton = "journal.newJournalButton"

        static let search = "journal.search"
        static let searchField = "journal.search.field"
        static let searchClear = "journal.search.clear"
        static let searchCancel = "journal.search.cancel"
        static func searchRecent(_ index: Int) -> String { "journal.search.recent.\(index)" }
        static func searchRecentRemove(_ index: Int) -> String { "journal.search.recent.\(index).remove" }
        static func searchKeyword(_ index: Int) -> String { "journal.search.keyword.\(index)" }
        static let searchResultsHeader = "journal.search.resultsHeader"
        static func searchResult(_ index: Int) -> String { "journal.search.result.\(index)" }
        static let searchNoResults = "journal.search.noResults"

        static let modeToggle = "journal.modeToggle"
        static let modeToggleList = "journal.modeToggle.list"
        static let modeToggleCalendar = "journal.modeToggle.calendar"

        /// Month section header. `month` is `yyyy-MM`.
        static func listMonth(_ month: Date) -> String { "journal.list.\(AccessibilityID.monthKey(month))" }
        /// Entry in a month section, numbered from 1 within that month.
        static func listItem(_ month: Date, _ index: Int) -> String { "\(listMonth(month)).item.\(index)" }
        static func listItemDelete(_ month: Date, _ index: Int) -> String { "\(listItem(month, index)).delete" }

        static let entryTitle = "journal.entry.title"
        static let entryMenuEdit = "journal.entryMenu.edit"
        static let entryMenuShare = "journal.entryMenu.share"
        static let entryMenuDelete = "journal.entryMenu.delete"

        static let undoToast = "journal.undoToast"
        static let undoToastUndo = "journal.undoToast.undo"

        static let calendar = "journal.calendar"
        static let calendarMonth = "journal.calendar.month"
        static let calendarPrev = "journal.calendar.prev"
        static let calendarNext = "journal.calendar.next"
        static let calendarMonthPicker = "journal.calendar.monthPicker"
        static let calendarMonthPickerPrevYear = "journal.calendar.monthPicker.prevYear"
        static let calendarMonthPickerNextYear = "journal.calendar.monthPicker.nextYear"
        static func calendarMonthPickerMonth(_ month: Date) -> String { "journal.calendar.monthPicker.month.\(AccessibilityID.monthKey(month))" }
        static func calendarDay(_ date: Date) -> String { "journal.calendar.day.\(AccessibilityID.dayKey(date))" }
        static let calendarSelectedHeader = "journal.calendar.selectedHeader"
        static func calendarEntry(_ index: Int) -> String { "journal.calendar.entry.\(index)" }
        static let calendarDayEmpty = "journal.calendar.dayEmpty"
        static let calendarDayEmptyWrite = "journal.calendar.dayEmpty.write"
        static let calendarMonthEmpty = "journal.calendar.monthEmpty"

        static let empty = "journal.empty"
        static let emptyTitle = "journal.empty.title"
        static let emptyWrite = "journal.empty.write"
    }

    // Journal › 일기 상세
    enum Detail {
        static let screen = "detail.screen"
        static let back = "detail.back"
        static let edit = "detail.edit"
        static let more = "detail.more"
        static let menuShare = "detail.menu.share"
        static let menuChangeDay = "detail.menu.changeDay"
        static let menuDelete = "detail.menu.delete"
        static let keywords = "detail.keywords"
        static let keywordsLoading = "detail.keywords.loading"
        static let keywordsReload = "detail.keywords.reload"
        static let keywordsFailed = "detail.keywords.failed"
        static let keywordsNotice = "detail.keywords.notice"
        static func keyword(_ index: Int) -> String { "detail.keyword.\(index)" }
        static let date = "detail.date"
        static let title = "detail.title"
        static let body = "detail.body"
        static let photos = "detail.photos"
        static func photo(_ index: Int) -> String { "detail.photo.\(index)" }
        static let editedAt = "detail.editedAt"
        static let keywordSheet = "detail.keywordSheet"
        static let keywordSheetTitle = "detail.keywordSheet.title"
        static let keywordSheetSummary = "detail.keywordSheet.summary"
        static let keywordSheetPrinciple = "detail.keywordSheet.principle"
        static let keywordSheetOutOfRank = "detail.keywordSheet.outOfRank"
        static let keywordSheetClose = "detail.keywordSheet.close"
        static func keywordSheetItem(_ index: Int) -> String { "detail.keywordSheet.item.\(index)" }
        static let datePicker = "detail.datePicker"
        static let datePickerCalendar = "detail.datePicker.calendar"
        static let datePickerCancel = "detail.datePicker.cancel"
        static let datePickerConfirm = "detail.datePicker.confirm"
    }

    // Journal › 에디터
    enum Editor {
        static let screen = "editor.screen"
        static let close = "editor.close"
        static let done = "editor.done"
        static let date = "editor.date"
        static let prompt = "editor.prompt"
        static let promptRemove = "editor.prompt.remove"
        static let title = "editor.title"
        static let body = "editor.body"
        static let keywords = "editor.keywords"
        static func keyword(_ index: Int) -> String { "editor.keyword.\(index)" }
        static let keywordsReload = "editor.keywords.reload"
        static let keywordsFailed = "editor.keywords.failed"
        static let discardAlert = "editor.discardAlert"
        static let discardAlertLeave = "editor.discardAlert.leave"
        static let discardAlertKeepWriting = "editor.discardAlert.keepWriting"
        static let toolbar = "editor.toolbar"
        static let toolbarPhoto = "editor.toolbar.photo"
        static let toolbarMic = "editor.toolbar.mic"
        static let toolbarPrompt = "editor.toolbar.prompt"
        static let datePicker = "editor.datePicker"
        static let datePickerCalendar = "editor.datePicker.calendar"
        static let datePickerCancel = "editor.datePicker.cancel"
        static let datePickerConfirm = "editor.datePicker.confirm"
        // Shared day picker (JournalDayPickerView) — also used by detail's "날짜 변경".
        // Month, prev, next and day are Android only: UICalendarView draws these itself.
        static let datePickerMonth = "editor.datePicker.month"
        static let datePickerPrev = "editor.datePicker.prev"
        static let datePickerNext = "editor.datePicker.next"
        static func datePickerDay(_ date: Date) -> String { "editor.datePicker.day.\(AccessibilityID.dayKey(date))" }
        static let datePickerHint = "editor.datePicker.hint"
    }

    // Settings › 설정 목록
    enum Settings {
        static let screen = "settings.screen"
        static let title = "settings.title"
        /// `key`: "ai", "privacy", "record", "help".
        static func section(_ key: String) -> String { "settings.section.\(key)" }
        static let aiConnection = "settings.aiConnection"
        static let aiConnectionValue = "settings.aiConnection.value"
        static let biometricLock = "settings.biometricLock"
        static let biometricLockToggle = "settings.biometricLock.toggle"
        static let privacyDescription = "settings.privacyDescription"
        static let dailyReminder = "settings.dailyReminder"
        static let dailyReminderValue = "settings.dailyReminder.value"
        static let export = "settings.export"
        static let appInfo = "settings.appInfo"
        static let appInfoValue = "settings.appInfo.value"
        static let helpNote = "settings.helpNote"
        static let aiDisclaimer = "settings.aiDisclaimer"
    }

    // Settings › AI 연결 › 외부 전송 동의 시트
    enum AIConsentSheet {
        static let screen = "aiConsentSheet.screen"
        static let title = "aiConsentSheet.title"
        static let message = "aiConsentSheet.message"
        static let scope = "aiConsentSheet.scope"
        /// Sent / not-sent line, numbered from 1 in display order.
        static func scopeItem(_ index: Int) -> String { "aiConsentSheet.scope.\(index)" }
        static let withdrawNote = "aiConsentSheet.withdrawNote"
        static let agree = "aiConsentSheet.agree"
        static let cancel = "aiConsentSheet.cancel"
    }

    // Settings › 데이터는 어디에 저장되나요?
    enum InformationPrivacyDescription {
        static let screen = "informationPrivacyDescription.screen"
        static let back = "informationPrivacyDescription.back"
        static let title = "informationPrivacyDescription.title"
        static let storage = "informationPrivacyDescription.storage"
        static let readers = "informationPrivacyDescription.readers"
        static let deletion = "informationPrivacyDescription.deletion"
        /// `key`: "onDevice", or an `AIProvider` raw value ("gemini").
        static func reader(_ key: String) -> String { "informationPrivacyDescription.reader.\(key)" }
        static func readerInUse(_ key: String) -> String { "informationPrivacyDescription.reader.\(key).inUse" }
    }

    // Settings › 매일 쓰기 알림
    enum AlertDailyWriteDatePicker {
        static let screen = "alertDailyWriteDatePicker.screen"
        static let cancel = "alertDailyWriteDatePicker.cancel"
        static let confirm = "alertDailyWriteDatePicker.confirm"
        static let toggle = "alertDailyWriteDatePicker.toggle"
        static let timePicker = "alertDailyWriteDatePicker.timePicker"
        static let inputModeToggle = "alertDailyWriteDatePicker.inputModeToggle"
    }

    // Settings › 기록 내보내기
    enum AlertExportJournals {
        static let screen = "alertExportJournals.screen"
        static let message = "alertExportJournals.message"
        static let optionMarkdown = "alertExportJournals.option.markdown"
        static let optionJSON = "alertExportJournals.option.json"
        static let confirm = "alertExportJournals.confirm"
        static let cancel = "alertExportJournals.cancel"
    }

    // 원칙 탭
    enum Principle {
        static let screen = "principle.screen"
        static let more = "principle.more"
        static let moreHidden = "principle.more.hidden"
        static let current = "principle.current"
        static func currentItem(_ index: Int) -> String { "principle.current.item.\(index)" }
        static func currentItemMenu(_ index: Int) -> String { "principle.current.item.\(index).menu" }
        static func currentItemPin(_ index: Int) -> String { "principle.current.item.\(index).pin" }
        static func currentItemHide(_ index: Int) -> String { "principle.current.item.\(index).hide" }
        static let bubbles = "principle.bubbles"
        static let empty = "principle.empty"
        static let emptyProgress = "principle.empty.progress"
        static let undoToast = "principle.undoToast"
        static let undoToastUndo = "principle.undoToast.undo"
        static let hiddenList = "principle.hiddenList"
        static func hiddenListItem(_ index: Int) -> String { "principle.hiddenList.item.\(index)" }
        static func hiddenListItemUnhide(_ index: Int) -> String { "principle.hiddenList.item.\(index).unhide" }
        static let hiddenListEmpty = "principle.hiddenList.empty"
        static let hiddenListDone = "principle.hiddenList.done"
        static let pinLimitAlert = "principle.pinLimitAlert"
        static let pinLimitAlertConfirm = "principle.pinLimitAlert.confirm"
    }

    // 원칙 상세
    enum PrincipleDetail {
        static let screen = "principleDetail.screen"
        static let back = "principleDetail.back"
        static let pin = "principleDetail.pin"
        static let more = "principleDetail.more"
        static let moreRename = "principleDetail.more.rename"
        static let moreHide = "principleDetail.more.hide"
        static let notFound = "principleDetail.notFound"
        static let header = "principleDetail.header"
        static let stats = "principleDetail.stats"
        static let statsFirstSeen = "principleDetail.stats.firstSeen"
        static let statsCount = "principleDetail.stats.count"
        static let statsLastSeen = "principleDetail.stats.lastSeen"
        static let chart = "principleDetail.chart"
        static func chartBar(_ weekStart: Date) -> String { "principleDetail.chart.bar.\(AccessibilityID.dayKey(weekStart))" }
        static let related = "principleDetail.related"
        static func relatedItem(_ index: Int) -> String { "principleDetail.related.item.\(index)" }
        static let relatedEmpty = "principleDetail.related.empty"
        static let relatedSeeAll = "principleDetail.related.seeAll"
        static let renameAlert = "principleDetail.renameAlert"
        static let renameAlertField = "principleDetail.renameAlert.field"
        static let renameAlertSave = "principleDetail.renameAlert.save"
        static let renameAlertCancel = "principleDetail.renameAlert.cancel"
        static let pinLimitAlert = "principleDetail.pinLimitAlert"
        static let pinLimitAlertConfirm = "principleDetail.pinLimitAlert.confirm"
    }

    /// `yyyy-MM-dd` in the current calendar, independent of the user's locale.
    static func dayKey(_ date: Date) -> String {
        let parts = Calendar.current.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }

    /// `yyyy-MM` in the current calendar, matching Android `YearMonth.toString()`.
    static func monthKey(_ date: Date) -> String {
        let parts = Calendar.current.dateComponents([.year, .month], from: date)
        return String(format: "%04d-%02d", parts.year ?? 0, parts.month ?? 0)
    }
}
