import Foundation

/// The language of the app's own screens (what the contractor reads). Separate from each customer's language.
/// Applied right away through the SwiftUI locale (RootView); also written to AppleLanguages so system text and
/// String(localized:) follow from the next launch. iOS Settings → Contractor Office Pro → Language edits the same thing.
enum AppLanguageSetting {
    static let key = "appLanguage"

    static var current: AppLanguage {
        if let stored = UserDefaults.standard.string(forKey: key), let language = AppLanguage(rawValue: stored) { return language }
        let preferred = Bundle.main.preferredLocalizations.first ?? Locale.current.language.languageCode?.identifier
        return preferred?.hasPrefix("es") == true ? .es : .en
    }

    static func set(_ language: AppLanguage, defaults: UserDefaults = .standard) {
        defaults.set(language.rawValue, forKey: key)
        defaults.set([language.rawValue], forKey: "AppleLanguages")
    }

    /// Language names are shown in their own language, so anyone can find theirs.
    static func nativeName(_ language: AppLanguage) -> String { language == .es ? "Español" : "English" }
}
