//
//  Persistence.swift
//  MPA_ios
//
//  Created by 백상휘 on 5/27/25.
//

import Foundation
import SwiftData

class Persistence {
    
    /// Launch argument the UI tests pass, so every run starts empty and leaves nothing on disk.
    static let uiTestingArgument = "-uiTesting"
    
    static let shared: Persistence = Persistence()
    
    let container: ModelContainer
    
    init() {
        let schema = Schema([
            Journal.self,
            HomeAIText.self
        ])
        let isUITesting = ProcessInfo.processInfo.arguments.contains(Self.uiTestingArgument)
        let modelConfiguration = ModelConfiguration(schema: schema, isStoredInMemoryOnly: isUITesting)
        
        do {
            self.container = try ModelContainer(
                for: schema,
                configurations: [modelConfiguration])
        } catch {
            fatalError("Could not create ModelContainer: \(error)")
        }
    }
}
