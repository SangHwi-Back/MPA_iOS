// [NO AC]
package com.example.mpa_android.ui

import java.time.LocalDate
import java.time.YearMonth

/** UI test tags. The strings must match iOS `AccessibilityID.swift` exactly. */
object TestTags {
    /** AI cards shared by several screens (`ai.card.<kind>`). */
    object AICard {
        const val HOME_ADVICE = "ai.card.homeAdvice"
        const val HOME_WEEKLY = "ai.card.homeWeekly"
        const val JOURNAL_COMMENT = "ai.card.journalComment"

        fun text(card: String) = "$card.text"
        fun sourceLabel(card: String) = "$card.sourceLabel"
        fun retry(card: String) = "$card.retry"
        fun checkKey(card: String) = "$card.checkKey"
        fun feedbackUp(card: String) = "$card.feedbackUp"
        fun feedbackDown(card: String) = "$card.feedbackDown"
        fun regenerate(card: String) = "$card.regenerate"
        fun moreAdvice(card: String) = "$card.moreAdvice"
        /** Header that expands or collapses a card. */
        fun toggle(card: String) = "$card.toggle"
        /** Source chip, numbered from 1 in display order. */
        fun source(card: String, index: Int) = "$card.source.$index"
    }

    object AI {
        const val HELP_CARD = "ai.helpCard"
        const val HELP_CARD_CALL = "ai.helpCard.call"
        const val HELP_CARD_RESOURCES = "ai.helpCard.resources"
    }

    object Home {
        const val SCREEN = "home.screen"
        const val GREETING = "home.greeting"
        const val DATE = "home.date"
        const val NEW_JOURNAL_BUTTON = "home.newJournalButton"
        const val AI_WARNING_BUTTON = "home.aiWarningButton"

        const val PROMPT = "home.prompt"
        const val PROMPT_TEXT = "home.prompt.text"
        const val PROMPT_WRITE = "home.prompt.write"
        const val PROMPT_ANOTHER = "home.prompt.another"

        const val TODAY_PREVIEW = "home.todayPreview"

        const val PRINCIPLES = "home.principles"
        const val PRINCIPLES_SEE_ALL = "home.principles.seeAll"
        const val PRINCIPLES_LEGEND = "home.principles.legend"
        const val PRINCIPLES_PROGRESS = "home.principles.progress"
        fun principlesBubble(name: String) = "home.principles.bubble.$name"

        const val WEEKLY_SUMMARY_LINE = "home.weekly.summaryLine"

        const val EMPTY = "home.empty"
        fun emptyExample(index: Int) = "home.empty.example.$index"
        const val PRIVACY_NOTE = "home.privacyNote"

        const val TODAY_CARD = "home.todayCard"
        const val TODAY_CARD_WRITE = "home.todayCard.write"

        const val WEEK_STRIP = "home.weekStrip"
        const val WEEK_STRIP_CALENDAR = "home.weekStrip.calendar"
        fun weekStripDay(date: LocalDate) = "home.weekStrip.day.$date"

        const val RECENT = "home.recent"
        const val RECENT_SEE_ALL = "home.recent.seeAll"
        fun recentItem(index: Int) = "home.recent.item.$index"

        // iPad drawer (iOS only; kept so both files list the same names)
        const val DRAWER = "home.drawer"
        const val DRAWER_CALENDAR_TOGGLE = "home.drawer.calendarToggle"
        const val DRAWER_SEE_ALL = "home.drawer.seeAll"
        fun drawerItem(index: Int) = "home.drawer.item.$index"
        const val DRAWER_CALENDAR_MONTH = "home.drawer.calendar.month"
        const val DRAWER_CALENDAR_PREV = "home.drawer.calendar.prev"
        const val DRAWER_CALENDAR_NEXT = "home.drawer.calendar.next"
        fun drawerCalendarDay(date: LocalDate) = "home.drawer.calendar.day.$date"
        const val DRAWER_CALENDAR_SELECTED_HEADER = "home.drawer.calendar.selectedHeader"
        fun drawerCalendarEntry(index: Int) = "home.drawer.calendar.entry.$index"
    }

    // Journal › 기록 (리스트 / 캘린더 / 검색)
    object Journal {
        const val SCREEN = "journal.screen"
        /** iPad header only (iOS); kept so both files list the same names. */
        const val TITLE = "journal.title"
        const val NEW_JOURNAL_BUTTON = "journal.newJournalButton"

        const val SEARCH = "journal.search"
        const val SEARCH_FIELD = "journal.search.field"
        const val SEARCH_CLEAR = "journal.search.clear"
        const val SEARCH_CANCEL = "journal.search.cancel"
        fun searchRecent(index: Int) = "journal.search.recent.$index"
        fun searchRecentRemove(index: Int) = "journal.search.recent.$index.remove"
        fun searchKeyword(index: Int) = "journal.search.keyword.$index"
        const val SEARCH_RESULTS_HEADER = "journal.search.resultsHeader"
        fun searchResult(index: Int) = "journal.search.result.$index"
        const val SEARCH_NO_RESULTS = "journal.search.noResults"

        const val MODE_TOGGLE = "journal.modeToggle"
        const val MODE_TOGGLE_LIST = "journal.modeToggle.list"
        const val MODE_TOGGLE_CALENDAR = "journal.modeToggle.calendar"

        /** Month section header. */
        fun listMonth(month: YearMonth) = "journal.list.$month"
        /** Entry in a month section, numbered from 1 within that month. */
        fun listItem(month: YearMonth, index: Int) = "${listMonth(month)}.item.$index"
        /** iOS swipe button; Android deletes by the swipe itself. */
        fun listItemDelete(month: YearMonth, index: Int) = "${listItem(month, index)}.delete"

        const val ENTRY_MENU_EDIT = "journal.entryMenu.edit"
        const val ENTRY_MENU_SHARE = "journal.entryMenu.share"
        const val ENTRY_MENU_DELETE = "journal.entryMenu.delete"

        const val UNDO_TOAST = "journal.undoToast"
        const val UNDO_TOAST_UNDO = "journal.undoToast.undo"

        const val CALENDAR = "journal.calendar"
        const val CALENDAR_MONTH = "journal.calendar.month"
        const val CALENDAR_PREV = "journal.calendar.prev"
        const val CALENDAR_NEXT = "journal.calendar.next"
        const val CALENDAR_MONTH_PICKER = "journal.calendar.monthPicker"
        const val CALENDAR_MONTH_PICKER_PREV_YEAR = "journal.calendar.monthPicker.prevYear"
        const val CALENDAR_MONTH_PICKER_NEXT_YEAR = "journal.calendar.monthPicker.nextYear"
        fun calendarMonthPickerMonth(month: YearMonth) = "journal.calendar.monthPicker.month.$month"
        fun calendarDay(date: LocalDate) = "journal.calendar.day.$date"
        const val CALENDAR_SELECTED_HEADER = "journal.calendar.selectedHeader"
        fun calendarEntry(index: Int) = "journal.calendar.entry.$index"
        const val CALENDAR_DAY_EMPTY = "journal.calendar.dayEmpty"
        const val CALENDAR_DAY_EMPTY_WRITE = "journal.calendar.dayEmpty.write"
        const val CALENDAR_MONTH_EMPTY = "journal.calendar.monthEmpty"

        const val EMPTY = "journal.empty"
        const val EMPTY_TITLE = "journal.empty.title"
        const val EMPTY_WRITE = "journal.empty.write"
    }

    // Journal › 일기 상세
    object Detail {
        const val SCREEN = "detail.screen"
        const val BACK = "detail.back"
        const val EDIT = "detail.edit"
        const val MORE = "detail.more"
        const val MENU_SHARE = "detail.menu.share"
        const val MENU_CHANGE_DAY = "detail.menu.changeDay"
        const val MENU_DELETE = "detail.menu.delete"
        const val KEYWORDS = "detail.keywords"
        const val KEYWORDS_LOADING = "detail.keywords.loading"
        const val KEYWORDS_RELOAD = "detail.keywords.reload"
        const val KEYWORDS_FAILED = "detail.keywords.failed"
        const val KEYWORDS_NOTICE = "detail.keywords.notice"
        fun keyword(index: Int) = "detail.keyword.$index"
        const val DATE = "detail.date"
        const val TITLE = "detail.title"
        const val BODY = "detail.body"
        const val PHOTOS = "detail.photos"
        fun photo(index: Int) = "detail.photo.$index"
        const val EDITED_AT = "detail.editedAt"
        const val KEYWORD_SHEET = "detail.keywordSheet"
        const val KEYWORD_SHEET_TITLE = "detail.keywordSheet.title"
        const val KEYWORD_SHEET_SUMMARY = "detail.keywordSheet.summary"
        const val KEYWORD_SHEET_PRINCIPLE = "detail.keywordSheet.principle"
        const val KEYWORD_SHEET_OUT_OF_RANK = "detail.keywordSheet.outOfRank"
        const val KEYWORD_SHEET_CLOSE = "detail.keywordSheet.close"
        fun keywordSheetItem(index: Int) = "detail.keywordSheet.item.$index"
        const val DATE_PICKER = "detail.datePicker"
        const val DATE_PICKER_CALENDAR = "detail.datePicker.calendar"
        const val DATE_PICKER_CANCEL = "detail.datePicker.cancel"
        const val DATE_PICKER_CONFIRM = "detail.datePicker.confirm"
    }

    // Journal › 에디터
    object Editor {
        const val SCREEN = "editor.screen"
        const val CLOSE = "editor.close"
        const val DONE = "editor.done"
        const val DATE = "editor.date"
        const val PROMPT = "editor.prompt"
        const val PROMPT_REMOVE = "editor.prompt.remove"
        const val TITLE = "editor.title"
        const val BODY = "editor.body"
        const val KEYWORDS = "editor.keywords"
        fun keyword(index: Int) = "editor.keyword.$index"
        const val KEYWORDS_RELOAD = "editor.keywords.reload"
        const val KEYWORDS_FAILED = "editor.keywords.failed"
        const val DISCARD_ALERT = "editor.discardAlert"
        const val DISCARD_ALERT_LEAVE = "editor.discardAlert.leave"
        const val DISCARD_ALERT_KEEP_WRITING = "editor.discardAlert.keepWriting"
        const val TOOLBAR = "editor.toolbar"
        const val TOOLBAR_PHOTO = "editor.toolbar.photo"
        const val TOOLBAR_MIC = "editor.toolbar.mic"
        const val TOOLBAR_PROMPT = "editor.toolbar.prompt"
        const val DATE_PICKER = "editor.datePicker"
        const val DATE_PICKER_CALENDAR = "editor.datePicker.calendar"
        const val DATE_PICKER_CANCEL = "editor.datePicker.cancel"
        const val DATE_PICKER_CONFIRM = "editor.datePicker.confirm"
        // Shared day picker (JournalDayPickerScreen) — also used by detail's "날짜 변경".
        // Month, prev, next and day are Android only: UICalendarView draws these itself.
        const val DATE_PICKER_MONTH = "editor.datePicker.month"
        const val DATE_PICKER_PREV = "editor.datePicker.prev"
        const val DATE_PICKER_NEXT = "editor.datePicker.next"
        fun datePickerDay(date: LocalDate) = "editor.datePicker.day.$date"
        const val DATE_PICKER_HINT = "editor.datePicker.hint"
    }

    // Settings › 설정 목록
    object Settings {
        const val SCREEN = "settings.screen"
        /** iOS only; Android shows the title in the shared top app bar. */
        const val TITLE = "settings.title"
        /** [key]: "ai", "privacy", "record", "help". */
        fun section(key: String) = "settings.section.$key"
        const val AI_CONNECTION = "settings.aiConnection"
        const val AI_CONNECTION_VALUE = "settings.aiConnection.value"
        const val BIOMETRIC_LOCK = "settings.biometricLock"
        const val BIOMETRIC_LOCK_TOGGLE = "settings.biometricLock.toggle"
        const val PRIVACY_DESCRIPTION = "settings.privacyDescription"
        const val DAILY_REMINDER = "settings.dailyReminder"
        const val DAILY_REMINDER_VALUE = "settings.dailyReminder.value"
        const val EXPORT = "settings.export"
        /** iOS only; Android has no 앱 정보 row. */
        const val APP_INFO = "settings.appInfo"
        const val APP_INFO_VALUE = "settings.appInfo.value"
        const val HELP_NOTE = "settings.helpNote"
        const val AI_DISCLAIMER = "settings.aiDisclaimer"
    }

    // Settings › AI 연결 › 외부 전송 동의 시트
    object AIConsentSheet {
        const val SCREEN = "aiConsentSheet.screen"
        const val TITLE = "aiConsentSheet.title"
        const val MESSAGE = "aiConsentSheet.message"
        const val SCOPE = "aiConsentSheet.scope"
        /** Sent / not-sent line, numbered from 1 in display order. */
        fun scopeItem(index: Int) = "aiConsentSheet.scope.$index"
        const val WITHDRAW_NOTE = "aiConsentSheet.withdrawNote"
        const val AGREE = "aiConsentSheet.agree"
        const val CANCEL = "aiConsentSheet.cancel"
    }

    // Settings › 데이터는 어디에 저장되나요?
    object InformationPrivacyDescription {
        const val SCREEN = "informationPrivacyDescription.screen"
        const val BACK = "informationPrivacyDescription.back"
        const val TITLE = "informationPrivacyDescription.title"
        const val STORAGE = "informationPrivacyDescription.storage"
        const val READERS = "informationPrivacyDescription.readers"
        const val DELETION = "informationPrivacyDescription.deletion"
        /** [key]: "onDevice", or an [com.example.mpa_android.model.AIProvider] name in lower case ("gemini"). */
        fun reader(key: String) = "informationPrivacyDescription.reader.$key"
        fun readerInUse(key: String) = "informationPrivacyDescription.reader.$key.inUse"
    }

    // Settings › 매일 쓰기 알림
    object AlertDailyWriteDatePicker {
        const val SCREEN = "alertDailyWriteDatePicker.screen"
        const val CANCEL = "alertDailyWriteDatePicker.cancel"
        const val CONFIRM = "alertDailyWriteDatePicker.confirm"
        const val TOGGLE = "alertDailyWriteDatePicker.toggle"
        const val TIME_PICKER = "alertDailyWriteDatePicker.timePicker"
        const val INPUT_MODE_TOGGLE = "alertDailyWriteDatePicker.inputModeToggle"
    }

    // Settings › 기록 내보내기
    object AlertExportJournals {
        const val SCREEN = "alertExportJournals.screen"
        const val MESSAGE = "alertExportJournals.message"
        const val OPTION_MARKDOWN = "alertExportJournals.option.markdown"
        const val OPTION_JSON = "alertExportJournals.option.json"
        const val CONFIRM = "alertExportJournals.confirm"
        const val CANCEL = "alertExportJournals.cancel"
    }

    // 원칙 탭
    object Principle {
        const val SCREEN = "principle.screen"
        const val MORE = "principle.more"
        const val MORE_HIDDEN = "principle.more.hidden"
        const val CURRENT = "principle.current"
        fun currentItem(index: Int) = "principle.current.item.$index"
        fun currentItemMenu(index: Int) = "principle.current.item.$index.menu"
        fun currentItemPin(index: Int) = "principle.current.item.$index.pin"
        fun currentItemHide(index: Int) = "principle.current.item.$index.hide"
        const val BUBBLES = "principle.bubbles"
        const val EMPTY = "principle.empty"
        const val EMPTY_PROGRESS = "principle.empty.progress"
        const val UNDO_TOAST = "principle.undoToast"
        const val UNDO_TOAST_UNDO = "principle.undoToast.undo"
        const val HIDDEN_LIST = "principle.hiddenList"
        fun hiddenListItem(index: Int) = "principle.hiddenList.item.$index"
        fun hiddenListItemUnhide(index: Int) = "principle.hiddenList.item.$index.unhide"
        const val HIDDEN_LIST_EMPTY = "principle.hiddenList.empty"
        const val HIDDEN_LIST_DONE = "principle.hiddenList.done"
        const val PIN_LIMIT_ALERT = "principle.pinLimitAlert"
        const val PIN_LIMIT_ALERT_CONFIRM = "principle.pinLimitAlert.confirm"
    }

    // 원칙 상세
    object PrincipleDetail {
        const val SCREEN = "principleDetail.screen"
        const val BACK = "principleDetail.back"
        const val PIN = "principleDetail.pin"
        const val MORE = "principleDetail.more"
        const val MORE_RENAME = "principleDetail.more.rename"
        const val MORE_HIDE = "principleDetail.more.hide"
        const val NOT_FOUND = "principleDetail.notFound"
        const val HEADER = "principleDetail.header"
        const val STATS = "principleDetail.stats"
        const val STATS_FIRST_SEEN = "principleDetail.stats.firstSeen"
        const val STATS_COUNT = "principleDetail.stats.count"
        const val STATS_LAST_SEEN = "principleDetail.stats.lastSeen"
        const val CHART = "principleDetail.chart"
        fun chartBar(weekStart: LocalDate) = "principleDetail.chart.bar.$weekStart"
        const val RELATED = "principleDetail.related"
        fun relatedItem(index: Int) = "principleDetail.related.item.$index"
        const val RELATED_EMPTY = "principleDetail.related.empty"
        const val RELATED_SEE_ALL = "principleDetail.related.seeAll"
        const val RENAME_ALERT = "principleDetail.renameAlert"
        const val RENAME_ALERT_FIELD = "principleDetail.renameAlert.field"
        const val RENAME_ALERT_SAVE = "principleDetail.renameAlert.save"
        const val RENAME_ALERT_CANCEL = "principleDetail.renameAlert.cancel"
        const val PIN_LIMIT_ALERT = "principleDetail.pinLimitAlert"
        const val PIN_LIMIT_ALERT_CONFIRM = "principleDetail.pinLimitAlert.confirm"
    }
}
