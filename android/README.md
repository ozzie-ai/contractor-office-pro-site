# Contractor Office Pro — Android (field test)

Native Kotlin + Jetpack Compose app (ADR 0007). Same backend (`contractorofficepro-api.fly.dev`) and Supabase project
as the iPhone app; same rules (AI drafts, code computes, labeled AI ballparks, private stays private, offline-first).

**Features (same as the iPhone app):** guided New estimate (trade → client → talk / quick picks / photos), AI draft with
ballpark prices, tap-to-answer questions, line editing with "This price looks right" and "Save to my price book",
English/Spanish customer PDF via the share sheet, materials list with store links and "Use it" from the truck, leftovers,
tools inventory (bulk from photos, "who has it"), clients (call/text/email), job editing with schedule, job photos,
business settings, Bigger text, offline storage + sync.
**Look:** matches the iPhone app: Inter font (close to SF), large titles, inset-grouped lists, floating pill tab bar,
round nav buttons, Cancel/Save sheet headers, animated splash, slide-in navigation (`ui/IosKit.kt`, `ui/Forms.kt`).
**Not yet on Android:** splash/AI glow fine-tuning, haptics everywhere, iPad-style layouts.

## Setup (this Mac)
- Android Studio + SDK at `~/Library/Android/sdk` (API 37 to compile, API 36 emulator `Field_Test_Phone`).
- `android/config.properties` (gitignored): `SUPABASE_URL`, `SUPABASE_ANON_KEY` (publishable key only), `BACKEND_URL`,
  `KEYSTORE_PASSWORD`. Never put the Supabase secret key or the OpenAI key here.
- `android/field-test.keystore` (gitignored) signs release builds. **Back it up**: without it, updates can't install
  over the current app (the tester would have to uninstall and lose local data).

## Commands
```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ANDROID_HOME=$HOME/Library/Android/sdk
cd android
./gradlew :app:testDebugUnitTest          # unit tests (math, questions, sync rules, inventory, column names vs migrations)
./gradlew :app:assembleDebug              # debug APK
./gradlew :app:assembleRelease            # signed APK for testers → app/build/outputs/apk/release/app-release.apk
python3 scripts/sync_strings.py           # regenerate EN/ES strings from the iOS String Catalog
$ANDROID_HOME/emulator/emulator -avd Field_Test_Phone   # run the emulator
```
Bump `versionCode`/`versionName` in `app/build.gradle.kts` for each build you send.

## Strings
`res/values*/strings.xml` are **generated** from `ios/ContractorOfficePro/Resources/Localizable.xcstrings`. Add text to
the catalog (EN + ES), then run `scripts/sync_strings.py`. Keys map `estimate.badge.ai_ballpark` → `R.string.estimate_badge_ai_ballpark`.

## Installing on a tester's phone (sideload)
Send the APK (text, email, Google Drive). On the phone: open it → allow "Install unknown apps" for that app once →
Install. New versions install over the old one (same keystore). Each phone signs in anonymously and gets its own
business on first launch.
