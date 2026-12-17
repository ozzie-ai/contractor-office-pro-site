import SwiftUI

struct OrganizationSetupView: View {
    @Environment(SessionStore.self) private var session
    @State private var businessName = ""
    @State private var ownerName = ""
    @AppStorage(AppLanguageSetting.key) private var appLanguage = ""
    private var language: AppLanguage { AppLanguageSetting.current }
    @State private var isWorking = false
    @State private var failure: SessionStore.Failure?

    private var canContinue: Bool {
        !isWorking && !businessName.trimmingCharacters(in: .whitespaces).isEmpty
            && !ownerName.trimmingCharacters(in: .whitespaces).isEmpty
    }

    var body: some View {
        Form {
            Section {
                AppLanguageButtons()
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
            } header: {
                Text(.orgSetupYourLanguage).font(.headline).textCase(nil).foregroundStyle(.primary)
            }
            Section {
                Text(.orgSetupTitle).font(.title2.bold())
                Text(.orgSetupSubtitle).font(.subheadline).foregroundStyle(.secondary)
            }
            Section {
                TextField(String(localized: .orgSetupBusinessName), text: $businessName)
                    .textContentType(.organizationName)
                TextField(String(localized: .orgSetupYourName), text: $ownerName)
                    .textContentType(.name)
            }
            if let failure {
                Section { Text(failure.message).foregroundStyle(.red) }
            }
            Section {
                Button(action: submit) {
                    HStack {
                        Text(.orgSetupContinue)
                        if isWorking { Spacer(); ProgressView() }
                    }
                }
                .disabled(!canContinue)
            }
        }
        .themedList()
    }

    private func submit() {
        isWorking = true
        failure = nil
        Task {
            defer { isWorking = false }
            do {
                try await session.createOrganization(name: businessName, ownerName: ownerName, language: language)
            } catch {
                failure = error as? SessionStore.Failure ?? .organizationSetup
            }
        }
    }
}

/// Two big buttons, each written in its own language. Tapping one switches the app right away.
struct AppLanguageButtons: View {
    @AppStorage(AppLanguageSetting.key) private var appLanguage = ""

    var body: some View {
        HStack(spacing: 12) {
            ForEach(AppLanguage.allCases, id: \.self) { language in
                let selected = AppLanguageSetting.current == language
                Button {
                    AppLanguageSetting.set(language)
                    appLanguage = language.rawValue
                } label: {
                    Text(verbatim: AppLanguageSetting.nativeName(language))
                        .font(.title3.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .foregroundStyle(selected ? Theme.onAccent : .primary)
                        .background(selected ? Theme.accent : Theme.accentSoft, in: .capsule)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("app-language-\(language.rawValue)")
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
    }
}

#if DEBUG
#Preview {
    let (container, session) = PreviewData.firstLaunch()
    return RootView().environment(session).modelContainer(container)
}
#endif
