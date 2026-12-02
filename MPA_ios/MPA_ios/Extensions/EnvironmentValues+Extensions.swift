//
//  EnvironmentValues+Extensions.swift
//  MPA_ios
//
//  Created by 백상휘 on 7/27/25.
//

import SwiftUI

extension EnvironmentValues {
    @Entry var hingeStatus: DeviceHingeStatus? = nil
    // MARK: - EnvironmentValues + Journal
    @Entry var editorRequest: Binding<JournalEditorRequest?> = .constant(nil)
    /// Writes "AI 한마디" in the journal detail. The app sets the one that follows the AI connection.
    @Entry var journalCommentGenerator: any JournalCommentGenerating = StubJournalCommentGenerator()
    /// From the AI connection (settings 4): device AI in use or a key connected. Set by ContentView.
    @Entry var isAIConnected: Bool = true
}

enum DeviceHingeStatus {
    case closed
    case partiallyOpen
    case fullyOpen
}
