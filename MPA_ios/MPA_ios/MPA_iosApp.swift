//
//  MPA_iosApp.swift
//  MPA_ios
//
//  Created by 백상휘 on 6/3/25.
//

import SwiftUI
import SwiftData

@main
struct MPA_iosApp: App {
    @State private var isLaunchProcessing: Bool = true
    @State private var hingeStatus: DeviceHingeStatus?
    
    @State private var journalViewModel: JournalViewModel
    @State private var homeViewModel: HomeViewModel
    @State private var settingsViewModel: SettingsViewModel
    @State private var principleStore = PrincipleStore()
    private let journalCommentGenerator: any JournalCommentGenerating

    init() {
        let journalRepository = SwiftDataJournalRepository(context: Persistence.shared.container.mainContext)
        // The one source of the AI connection; settings changes it, the generators route through it.
        let connection = AIConnectionStore()
        let settingsViewModel = SettingsViewModel(connection: connection)
        let routing = connection.routing
        
        _settingsViewModel = State(initialValue: settingsViewModel)
        _journalViewModel = State(initialValue: JournalViewModel(
            repository: journalRepository,
            keywordGenerator: RoutedJournalKeywordGenerator(
                routing: routing,
                device: FoundationModelsJournalKeywordGenerator()
            )
        ))
        let lookup: AIJournalLookup = { [journalRepository] ids in
            ids.compactMap { id in
                journalRepository.journals.first { $0.id == id }.map(AIJournalSource.init)
            }
        }
        _homeViewModel = State(initialValue: HomeViewModel(
            repository: journalRepository,
            ai: HomeAIUseCase(
                generator: RoutedHomeAIGenerator(
                    routing: routing,
                    lookup: lookup,
                    device: FoundationModelsHomeAIGenerator(lookup: lookup)
                ),
                textStore: SwiftDataHomeAITextStore(context: Persistence.shared.container.mainContext)
            )
        ))
        journalCommentGenerator = RoutedJournalCommentGenerator(routing: routing)
    }
    
    var body: some Scene {
        WindowGroup {
            if isLaunchProcessing {
                Image("LaunchScreenAfter")
                    .resizable()
                    .scaledToFill()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .ignoresSafeArea()
                    .transition(.opacity)
                    .onAppear {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                            self.isLaunchProcessing = false
                        }
                    }
            } else if #available(anyAppleOS 27.1, *) {
                contents.onHingeChange { _, newContext in
                    self.hingeStatus = getHingeStatus(from: newContext.hinge?.status)
                }
            } else {
                contents
            }
        }
        .modelContainer(Persistence.shared.container)
    }
    
    var contents: some View {
        ContentView()
            .environment(journalViewModel)
            .environment(homeViewModel)
            .environment(settingsViewModel)
            .environment(principleStore)
            .environment(\.hingeStatus, hingeStatus)
            .environment(\.journalCommentGenerator, journalCommentGenerator)
            .transition(.opacity)
    }
    
    @available(anyAppleOS 27.1, *)
    private func getHingeStatus(from status: DeviceHinge.Status?) -> DeviceHingeStatus? {
        switch status {
        case .closed: return .closed
        case .fullyOpen: return .fullyOpen
        case .partiallyOpen: return .partiallyOpen
        default: return nil
        }
    }
}
