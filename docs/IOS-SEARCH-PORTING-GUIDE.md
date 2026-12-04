# iOS Quick Search Porting Guide (Swift / KMP Blueprint)

This guide maps the Android Quick Search implementation (Milestones 4 & 5) to iOS so the pure search core can be ported 1:1 to Swift (or shared via Kotlin Multiplatform Mobile) with platform-specific providers and keyboard UI.

---

## 1. Architecture Parity

The Android module is intentionally split into two layers:

1. **Platform-Independent Core** (`android/app/src/main/java/helium314/keyboard/latin/search/core/`)
   - Zero `android.*` / `androidx.*` imports.
   - Pure value models, Vietnamese folding, query parser, relevance ranker, and Everything HTTP JSON protocol.
2. **Platform Providers & UI** (`android/app/src/main/java/helium314/keyboard/latin/search/android/` + `settings/screens/QuickSearchScreen.kt`)
   - Wraps OS storage (Notes, Macros, Clipboard, Mood Journal, Device Files, HTTP bridge) and keyboard insertion.

---

## 2. 1:1 Core Mapping (Kotlin -> Swift)

| Kotlin Core File | Swift Equivalent | Notes / API Mapping |
|---|---|---|
| `SearchModels.kt` (`SearchSource`, `SearchResultItem`, `SearchProviderResult`, `SearchProvider`) | `SearchModels.swift` | Map `SearchSource` to `enum SearchSource: String, CaseIterable, Codable`, `SearchResultItem` to `struct SearchResultItem: Identifiable, Hashable`, `SearchProvider` to `protocol SearchProvider { var source: SearchSource { get }; func search(parsed: ParsedQuery, limit: Int) async -> SearchProviderResult }`. |
| `VietnameseNormalizer.kt` | `VietnameseNormalizer.swift` | Use `input.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US_POSIX"))` followed by explicit `.replacingOccurrences(of: "đ", with: "d")` and `.replacingOccurrences(of: "Đ", with: "d")`, whitespace collapse, and `.lowercased()`. |
| `QueryParser.kt` | `QueryParser.swift` | Direct port of `tokenizeRespectingQuotes`, source prefixes (`f:`, `a:`/`app:`, `ct:`, `n:`, `m:`, `cb:`, `mood:`, `pc:`), `ext:pdf;md`, `"exact phrase"`, `!exclude`, and `|` OR groups. |
| `SearchRanker.kt` | `SearchRanker.swift` | Direct port of tier constants (`SCORE_RAW_EXACT` ... `SCORE_NORM_SUBTITLE`, `BOOST_PINNED`, recency buckets) and tie-breakers. |
| `EverythingHttpProtocol.kt` | `EverythingHttpProtocol.swift` | Use `URLComponents` + `URLQueryItem` for `/?search=...&json=1&path_column=1&size_column=1&date_modified_column=1&count=<limit>`, `JSONSerialization` / `Codable` (handle both `String` and `Int64` for `size` and `date_modified`), FILETIME epoch offset `116_444_736_000_000_000`, and `Data.base64EncodedString()` for Basic Auth. |

> **Alternative (KMP):** Because `search/core/` has zero Android dependencies (except `java.text.Normalizer` and `java.net.URLEncoder`), moving `core/` into a KMP `commonMain` module only requires `expect/actual` for two small helpers: `nfdDecompose(String)` (`CFStringTransform` / `NSString.decomposedStringWithCanonicalMapping` on iOS) and `urlEncode(String)` (`addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)`).

---

## 3. Provider Mapping on iOS

| Android Provider | iOS Storage / API | iOS Caveats & Permissions |
|---|---|---|
| `NotesSearchProvider` | App Group `UserDefaults` / shared SQLite / JSON file in `FileManager.default.containerURL(forSecurityApplicationGroupIdentifier:)` | Keyboard extension (`UIInputViewController`) runs in a separate process from the container app; both MUST share an App Group so Notes appear inside the keyboard. |
| `MacrosSearchProvider` | App Group shared `VietnameseMacros` JSON | Same App Group sharing as Notes. |
| `ClipboardSearchProvider` | App Group clipboard store + optional `UIPasteboard.general` | Reading `UIPasteboard.general` in iOS 16+ triggers a system paste permission banner unless **Allow Full Access** is enabled or clips are captured inside the keyboard/container app. Keep fallback graceful. |
| `MoodJournalSearchProvider` | App Group `mood_journal.log` | Read-only from keyboard extension if App Group is used; append via file coordinator (`NSFileCoordinator`). |
| `MediaStoreFileProvider` + `LocalFileIndexer` | `UIDocumentPickerViewController` / security-scoped bookmarks stored in App Group + `FileManager` in container app | Android Mức 1 uses `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` + SQLite index over `/storage/emulated/0` (note: Play Store restricts `MANAGE_EXTERNAL_STORAGE`, so Play builds should swap to SAF/MediaStore). On iOS, Apple prohibits global disk scanning; index user-picked folders via security-scoped bookmarks in the container app and save metadata snapshots into the App Group. |
| `InstalledAppsProvider` | *(Not available on iOS)* | iOS sandboxing does not allow enumerating arbitrary installed third-party apps; omit or replace with curated URL-scheme shortcuts. |
| `ContactsSearchProvider` | `CNContactStore` (`Contacts` framework) | Requires `NSContactsUsageDescription` in container app; sync searchable snapshots or query with Contacts permission (avoid blocking keyboard extension startup). |
| `EverythingHttpBridgeProvider` | `URLSession` (`timeoutIntervalForRequest = 2.5`) | Requires **Allow Full Access** (`RequestsOpenAccess = true`) inside the Keyboard Extension (`UIInputViewController`) to make LAN/Tailscale HTTP calls. Also configure `NSAppTransportSecurity` (`NSAllowsLocalNetworking = true`) in `Info.plist` for local `http://192.168.x.x` Everything servers, or prefer HTTPS via Tailscale. |

---

## 4. UI & Text Insertion Mapping

### Container App (`QuickSearchScreen.kt` -> SwiftUI `QuickSearchView`)
- Use `NavigationStack`, `.searchable(text: $query)`, horizontal `ScrollView(.horizontal)` filter chips, and `List` / `LazyVStack` cards.
- Add a sheet for `EverythingBridgeConfig` (toggle, URL, username, password in Keychain, Test Connection button).

### Keyboard Extension (`QuickSearchActivity.kt` -> `UIInputViewController` Overlay)
- On Android, `QuickSearchActivity` uses a transparent Activity above the IME because `InputMethodService` cannot easily focus its own text box without losing host focus.
- On iOS, a `UIInputViewController` extension **cannot launch arbitrary modal Activities/sheets**, AND has a strict ~50–70 MB memory limit:
  - Render an **inline search bar + compact result strip** directly inside the keyboard's `UIInputView` (using a built-in mini key-capture buffer or an in-extension search mode where keystrokes go to the keyboard's local search query instead of `textDocumentProxy`).
  - When the user taps a result with `insertText != nil`, call `textDocumentProxy.insertText(insertText)` directly and switch back to the main keyboard layout.
  - Keep `limitPerProvider` small (e.g., `15`) and debounce `80–120 ms` to stay comfortably within the iOS Keyboard Extension memory ceiling.

---

## 5. Verification Checklist for iOS Port
1. Port `VietnameseNormalizerTest`, `QueryParserTest`, `SearchRankerTest`, and `EverythingHttpProtocolTest` to `XCTest` / `Swift Testing` and verify identical test vectors pass.
2. Verify App Group sync between main app and keyboard extension with Full Access OFF (local Notes/Macros/Mood) and Full Access ON (Everything PC Bridge).
3. Test `UIInputViewController` memory footprint under 30 MB while typing queries into Quick Search.
