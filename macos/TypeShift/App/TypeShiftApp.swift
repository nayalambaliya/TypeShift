import SwiftUI

@main
struct TypeShiftApp: App {
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @State private var model = AppModel.shared

    var body: some Scene {
        Window("TypeShift", id: WindowID.main) {
            MainWindow()
                .environment(model)
                .preferredColorScheme(model.settings.appearance.colorScheme)
                .tint(Tokens.Palette.accent)
        }
        .defaultSize(width: 1000, height: 680)
        .windowResizability(.contentMinSize)
        .windowToolbarStyle(.unified)
        .defaultLaunchBehavior(.suppressed)
        .commands { AppCommands(model: model) }

        Window("Welcome to TypeShift", id: WindowID.onboarding) {
            OnboardingView()
                .environment(model)
                .preferredColorScheme(model.settings.appearance.colorScheme)
                .tint(Tokens.Palette.accent)
        }
        .windowStyle(.hiddenTitleBar)
        .windowResizability(.contentSize)
        .defaultPosition(.center)
        .defaultLaunchBehavior(.suppressed)

        Settings {
            SettingsView()
                .environment(model)
                .preferredColorScheme(model.settings.appearance.colorScheme)
                .tint(Tokens.Palette.accent)
        }

        MenuBarExtra {
            MenuBarPanel()
                .environment(model)
                .preferredColorScheme(model.settings.appearance.colorScheme)
                .tint(Tokens.Palette.accent)
        } label: {
            MenuBarLabel()
                .environment(model)
        }
        .menuBarExtraStyle(.window)
    }
}

/// Menu bar commands and keyboard shortcuts for the main window.
struct AppCommands: Commands {
    let model: AppModel

    var body: some Commands {
        CommandGroup(replacing: .newItem) {
            Button("New Command") {
                model.show(.commands)
                NotificationCenter.default.post(name: .newCustomCommand, object: nil)
            }
            .keyboardShortcut("n")
        }
        CommandMenu("Go") {
            ForEach(AppSection.allCases) { section in
                Button(section.title) { model.show(section) }
                    .keyboardShortcut(section.shortcut, modifiers: .command)
            }
        }
        CommandMenu("Engine") {
            Button(model.settings.engineEnabled ? "Pause TypeShift" : "Resume TypeShift") {
                model.settings.engineEnabled.toggle()
            }
            .keyboardShortcut("p", modifiers: [.command, .shift])
            Button("Transform Selection") {
                model.engine.transformSelection(commandID: nil, source: .menu)
            }
        }
    }
}

extension Notification.Name {
    static let newCustomCommand = Notification.Name("TypeShift.newCustomCommand")
}
