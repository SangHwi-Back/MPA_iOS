//
//  HomeCalendarDayCell.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/26/26.
//

import SwiftUI

struct HomeCalendarDayCell: View {
    @Environment(HomeViewModel.self) private var viewModel
    @Binding var selectedDay: Date
    let date: Date
    
    var isSelected: Bool {
        viewModel.calendar.isDate(date, inSameDayAs: selectedDay)
    }
    var isToday: Bool {
        viewModel.calendar.isDate(date, inSameDayAs: viewModel.today)
    }
    var hasEntry: Bool {
        viewModel.entries.contains {
            viewModel.calendar.isDate($0.day, inSameDayAs: date)
        }
    }
    var isFuture: Bool {
        date > viewModel.today
    }
    
    var body: some View {
        Button {
            selectedDay = date
        } label: {
            VStack(spacing: 2) {
                Text("\(viewModel.calendar.component(.day, from: date))")
                    .font(.system(size: 17, weight: isSelected || isToday ? .bold : .regular))
                Circle()
                    .fill(hasEntry ? (isSelected ? Color.BRAND_ON_PRIMARY : Color.BRAND_PRIMARY) : .clear)
                    .frame(width: 5, height: 5)
            }
            .foregroundStyle(isSelected ? Color.BRAND_ON_PRIMARY : (isFuture ? Color.TEXT_TERTIARY : (isToday ? Color.BRAND_PRIMARY : Color.TEXT_PRIMARY)))
            .frame(width: 44, height: 44)
            .background { if isSelected { Circle().fill(Color.BRAND_PRIMARY) } }
            .overlay { if isToday && !isSelected { Circle().stroke(Color.BRAND_PRIMARY, lineWidth: 1.5) } }
        }
        .buttonStyle(.plain)
        .disabled(isFuture)
        .accessibilityIdentifier(AccessibilityID.Home.drawerCalendarDay(date))
    }
}
