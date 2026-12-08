import ShiftCalCore
import SwiftUI

@main
struct ShiftCalApp: App {
    @StateObject private var store = CalendarStore()
    @Environment(\.scenePhase) private var scenePhase

    private var preferredScheme: ColorScheme? {
        switch store.preferences.themeMode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .tint(ShiftPalette.brandPrimaryLight)
                .preferredColorScheme(preferredScheme)
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active {
                        store.refreshAll()
                    }
                }
        }
    }
}
