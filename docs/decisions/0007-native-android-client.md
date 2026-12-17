# 0007 — Native Android client for field testing

Date: 2026-11-25 · Status: accepted (Derek)

## Context
Derek's uncle (newer Samsung) will field test. ADR 0003 chose native Swift for iOS and ruled out cross-platform UI
frameworks; the backend and Supabase are client-agnostic.

## Decision
- A native Android app in `android/`: Kotlin, Jetpack Compose (Material 3, olive theme tokens matching iOS), minSdk 26.
- Talks to the same hosted backend and Supabase project; supabase-kt for auth/data (counterpart of supabase-swift).
- Local storage is one JSON file per table (`data/LocalStore`), no database library, because a contractor's data is
  small and it avoids code generation; records use the Supabase column names so sync is a direct copy. The sync engine
  ports the iOS rules (push dirty, pull since cursor with 5 s overlap, LWW with 1 ms tolerance).
- Strings are generated from the iOS String Catalog so both apps share one EN/ES source.
- Stage 1 covers the field workflow; materials, leftovers, tools and clients come next.
- Distribution: signed APK sideloaded to testers; Google Play internal testing later if more testers join.

## Consequences
- Features are built twice on the client; shared logic (AI, pricing, rules) stays on the server.
- Switch LocalStore to Room if data grows large or queries get complex.
