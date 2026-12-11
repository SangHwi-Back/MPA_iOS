//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  JournalDayPickerView.swift
//  MPA_ios
//

import SwiftUI
import UIKit

/// Part C 3.10 — the day picker shared by the editor's date button and detail's "날짜 변경".
///
/// One entry per day: a day that holds another entry cannot be picked. The day of the entry
/// being edited (`ownDay`) keeps its dot and stays selectable.
struct JournalDayPickerView: View {
    let selection: Date
    let today: Date
    /// Every day that holds an entry, the edited entry's own day included.
    let entryDays: Set<Date>
    /// The day of the entry being edited. Nil for an entry that is not stored yet.
    let ownDay: Date?
    let onPick: (Date) -> Void

    init(
        selection: Date,
        today: Date = Calendar.current.startOfDay(for: .now),
        entryDays: Set<Date>,
        ownDay: Date?,
        onPick: @escaping (Date) -> Void
    ) {
        let cal = Calendar.current
        self.selection = cal.startOfDay(for: selection)
        self.today = cal.startOfDay(for: today)
        self.entryDays = Set(entryDays.map { cal.startOfDay(for: $0) })
        self.ownDay = ownDay.map { cal.startOfDay(for: $0) }
        self.onPick = onPick
    }

    var body: some View {
        // In a short window (iPhone landscape) the calendar scrolls and the hint stays on screen.
        ViewThatFits(in: .vertical) {
            content { JournalCalendar(picker: self) }
            content { ScrollView { JournalCalendar(picker: self) } }
        }
        .frame(minWidth: 340)
    }

    private func content(@ViewBuilder calendar: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            calendar()
            Rectangle()
                .fill(Color.HAIRLINE)
                .frame(height: 1)
            hint
        }
        .padding(16)
    }

    /// Says in words what the dot means, so meaning does not rest on color alone.
    private var hint: some View {
        HStack(spacing: 6) {
            Circle().fill(Color.TEXT_SECONDARY).frame(width: 5, height: 5)
            Text("점이 있는 날은 이미 일기가 있어 고를 수 없어요")
                .font(.system(size: 13))
                .foregroundStyle(Color.TEXT_SECONDARY)
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(AccessibilityID.Editor.datePickerHint)
    }
}

/// SwiftUI's `DatePicker` can neither block single days nor draw dots, so this wraps `UICalendarView`.
private struct JournalCalendar: UIViewRepresentable {
    let picker: JournalDayPickerView

    func makeCoordinator() -> Coordinator { Coordinator(picker: picker) }

    func makeUIView(context: Context) -> UICalendarView {
        let cal = Calendar.current
        let view = UICalendarView()
        view.calendar = cal
        view.locale = Locale(identifier: "ko_KR")
        view.tintColor = UIColor(Color.BRAND_PRIMARY)
        // Future days cannot be picked.
        view.availableDateRange = DateInterval(start: .distantPast, end: picker.today)
        view.delegate = context.coordinator
        let selection = UICalendarSelectionSingleDate(delegate: context.coordinator)
        selection.selectedDate = cal.dateComponents([.year, .month, .day], from: picker.selection)
        view.selectionBehavior = selection
        // Lets the SwiftUI container decide the width.
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        return view
    }

    func updateUIView(_ view: UICalendarView, context: Context) {
        context.coordinator.picker = picker
    }

    final class Coordinator: NSObject, UICalendarViewDelegate, UICalendarSelectionSingleDateDelegate {
        var picker: JournalDayPickerView

        init(picker: JournalDayPickerView) { self.picker = picker }

        private func day(_ components: DateComponents) -> Date? {
            Calendar.current.date(from: DateComponents(
                year: components.year, month: components.month, day: components.day
            ))
        }

        func calendarView(
            _ calendarView: UICalendarView,
            decorationFor dateComponents: DateComponents
        ) -> UICalendarView.Decoration? {
            guard let day = day(dateComponents), picker.entryDays.contains(day) else { return nil }
            let color: Color = day == picker.ownDay ? .TEXT_TERTIARY : .DISABLE
            return .default(color: UIColor(color), size: .small)
        }

        func dateSelection(
            _ selection: UICalendarSelectionSingleDate,
            canSelectDate dateComponents: DateComponents?
        ) -> Bool {
            guard let dateComponents, let day = day(dateComponents) else { return true }
            return day == picker.ownDay || !picker.entryDays.contains(day)
        }

        /// Tapping the selected day again reports nil: the day stays as it was.
        func dateSelection(
            _ selection: UICalendarSelectionSingleDate,
            didSelectDate dateComponents: DateComponents?
        ) {
            picker.onPick(dateComponents.flatMap(day) ?? picker.selection)
        }
    }
}

#Preview("showCalendar") {
    let cal = Calendar.current
    let today = cal.startOfDay(for: .now)
    let days: Set<Date> = Set([-1, -3, -8].compactMap { cal.date(byAdding: .day, value: $0, to: today) })
    JournalDayPickerView(selection: today, today: today, entryDays: days, ownDay: nil, onPick: { _ in })
}
