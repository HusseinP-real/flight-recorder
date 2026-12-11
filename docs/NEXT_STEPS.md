# flyRecorder — handoff for the next session

Read this first, then `docs/PRD.md` (product spec, in Chinese).

flyRecorder is a Flighty-like Android flight logbook in Kotlin/Compose.
- The owner is the only user for now. Friends sideload it for usability tests.
- The UI is in English, with a Simplified Chinese option (Settings → Units & language). "Domestic" means Australia. Chinese strings live in `values-zh-rCN` and must be kept up to date.
- Repo: `https://github.com/HusseinP-real/flight-recorder` (branch `main`).
- Figma file: `0uuJeKUdYrujI1rQMekWLU`. The design skill is at `.agents/skills/material-3-expressive-flight`.

## State (2026-12-11)

- Latest release: **0.8.0** (versionCode 13), with frosted surfaces (step 5). The APK is on Drive.
- 0.6.1: step 1 of "Designed, ready to build" (import from a picture, no AI), first built in Antigravity and committed under the 0.6.0 version by mistake, then reviewed and released as 0.6.1. Fixed in review: the entity-extraction model download no longer gets cut off by the 2.5 s scan timeout (it keeps going in the background and is used on the next scan). APK size: OCR and barcode now use the Play services ML Kit variants (models fetched at install through `com.google.mlkit.vision.DEPENDENCIES`), the APK ships arm64-v8a only, and native libs and dex are compressed. This took it from 86 MB to 5 MB; the Drive upload refuses files around 10 MB. Not yet tried on a phone.
- 0.6.0: Year in review, a story of 6–7 full-screen pages opened from a banner on Stats when a year chip is chosen (Figma section "EN · Year in review v2 (proposal)", Material 3 Expressive colour blocks). The last page shares or saves a picture card.
- 0.5.0: Stats redesign with drill-down pages (Figma section "EN · Stats v2 (proposal)" on the Screens page), and Map tab speed-ups. The owner has not yet tried 0.5.0 on a phone, so the map speed-up is not yet confirmed on real hardware: the emulator's GPU is too slow and noisy to measure it.
- 0.4.1 added a second map style (countries with visited countries highlighted) behind a toggle on the Map tab. The owner has not yet said which style to keep.
- The owner has run usability tests on 0.4.0 and found no major problems.
- Everything on the old to-do list is done: edit/delete, more flight fields, Stats, Map, Settings (theme, dark mode, units, 12/24h, language), JSON backup/restore and CSV export, Flighty PNR import, "Load sample flights", flight-number lookup and the share card.

## Working rules (from the owner)

- **Commit/push only when the owner asks.** They usually say "commit and push" after a feature.
- **Every new release APK goes to Google Drive.** Use the Drive connector `create_file` and put it in the folder "flyRecorder builds", folder id `1KKP32A60dgi2ZVlDwOOSIUv7So6HdR-K`. Settings:
  - `contentMimeType: application/vnd.android.package-archive`
  - `disableConversionToGoogleType: true`
  - `base64Content: "sha256:<hash>:<abs path>"`
  - Check that the uploaded size matches the local file, then give the owner the link.
- **Release build:**
  1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
  2. Run `./gradlew testDebugUnitTest assembleRelease`.
  3. Copy `app/build/outputs/apk/release/app-release.apk` to `dist/flyRecorder-<version>.apk` (`dist/` is gitignored). The release build is minified and signed with the debug key.
- Reply to the owner in Chinese if they write in Chinese.

## Architecture and conventions

- **Toolchain:** AGP 9 with built-in Kotlin, Compose BOM, Room + KSP, Coil 3. minSdk 31, targetSdk 36, compileSdk 37.
- **Manual DI:** `FlyApplication.container` provides `flights` (`FlightRepository`), `clock`, settings and the flight lookup. ViewModels use `viewModelFactory { initializer { … APPLICATION_KEY … } }`.
- **Pure state builders:** screen state comes from pure functions (`buildHomeState`, `buildDetailState`, `buildStatsState`, map state, `routeSuggestions`…) that are unit-tested on the JVM. Follow the same pattern for new screens.
- **Text fields:** state must stay synchronous (`MutableStateFlow.asStateFlow()`), or keystrokes get dropped. Put derived data in a separate flow with `.flowOn(Dispatchers.Default)`.
- **Airports:** `Airports[iata]` returns an `Airport` (city, name, country, lat/lon, `zone`). Search with `Airports.search(q)`. The data is 4k airports from `assets/airports.tsv`, lazy-loaded.
- **Airlines:** `Airlines.name(iata)`. The logo is `AirlineMark(code)`, a circle filled by a logo from pics.avs.io with a letter fallback.
- **Times:** stored as `Instant`, shown in each airport's own zone. `zoneLabel()` gives "AEDT"-style labels.
- **Distance:** `greatCircleKm(a, b)` in `data/Geo.kt`.
- **Navigation:** type-safe `@Serializable` routes in `ui/AppRoot.kt`. The tabs are Flights / Stats / Map, with a floating nav bar and FAB.
- **Settings:** DataStore in `data/Settings.kt` (`SettingsRepository`, `UserPrefs`). Language is applied in `attachBaseContext` and recreates the activity.
- **Map:** drawn offline, no Google Maps dependency. Projection and arcs are in `ui/map/MapGeometry.kt`. The stats panel is a bottom sheet.
  - Two styles, `MapStyle { Dots, Countries }`, saved in Settings (`map_style`) and switched by the fourth button on the Map tab.
  - Dots: `data/LandMask.kt`, generated by `design/map/gen-dotmap.mjs`.
  - Countries: `assets/countries.bin` (Natural Earth 50m, simplified to ~82k points by `design/map/gen-countries.mjs`), read by `data/CountryShapes.kt` and loaded only when that style is first shown. Drawn through one matrix with ±2π copies so shapes across the antimeridian stay whole.
- **Stats:** the overview (`ui/stats/StatsScreen.kt`) opens a list per kind (`StatsListRoute`) and a detail page per airport, airline, route, country or aircraft type (`StatsDetailRoute`); both carry the chosen year. Logic is in `StatsState.kt` (`buildStatsState`) and `Breakdown.kt` (`breakdown`, `buildStatsDetail`). Route keys are "MEL-SYD" (airports sorted); aircraft keys are the name in upper case.
- **Year in review:** `ui/review/`. `buildYearReview` (pure, tested) computes the year; `RouteMap` draws a still map of routes (country outlines from the shared `MapAssets` cache, fitted to the space). Pages are in `YearReviewScreen.kt`; the airline page is skipped when no airline is known. The app-wide status-bar scrim in `AppRoot` is skipped on this route because the pages are full-bleed colours.
- **Map performance:** the viewport is read only in the draw phase (panning doesn't recompose the screen). Country outlines come in 4 detail levels (`CountryDetailTolerances`), merged into two paths per level (visited / not), because hundreds of small paths drew much slower. Dots are computed per row/column by `landDots`.
- **Backup:** `data/backup/Backup.kt`, through the Storage Access Framework.
- **Flight lookup:** `data/lookup/FlightLookup.kt`, AviationStack real-time `/v1/flights`.
  - Free plan: 100 calls/month, plain HTTP only (`network_security_config.xml`), returns only roughly the last day or two of flights.
  - The key is **built into the APK** from `local.properties` (`aviationstack.key=…`) as `BuildConfig.AVIATIONSTACK_KEY`. The owner decided on 2026-12-06 to keep it built in for the tester group. A release built without that line has no lookup.
  - Results are cached per app session. The lookup runs only in Add flight, **once**. Saved flights are never refreshed.
- **Import from a picture:** `data/scan/`. `FlightScanner` runs ML Kit: barcode → `BcbpParser` (IATA 792), else Latin + Chinese OCR merged by `ScreenshotParser.mergeOcrLines`, plus entity extraction, then `ScreenshotParser.parse`. Both parsers are pure and tested. The scanner never calls the network; it fills missing times only from `FlightLookup.peekCached` and saved flights. UI is in `ui/scan/`: `BoardingPassScanScreen` (CameraX), `PictureImportScreen` / `PictureImportViewModel`, and `ScanReviewState` (pure). Entries are the activity-aliases `.ShareImageAlias` (share an image) and `.ProcessTextAlias` (text selection menu), handled in `MainActivity.handleImportIntent`. "Fill in by hand" opens AddFlight prefilled through `AddFlightPrefillRoute`.
- **Gemini Nano (step 2):** `data/scan/OnDeviceModel.kt` wraps `com.google.mlkit:genai-prompt` (status, download, warm-up, `structure()` with an 8 s timeout; quota errors pause it for `retryDelay` or 1 h). `NanoStructuring.kt` is pure and tested: `NanoPrompt` (asks for `{"flights":[…]}` JSON only), `NanoResultValidator` (the whole answer is dropped if it isn't that JSON; a flight number, date, time, seat or booking ref is kept only if the OCR text shows it; airports must be in `Airports`), and `NanoMerge` (rules win; the model fills gaps and replaces only times the rules guessed; what it adds stays marked uncertain with `UncertaintyKind.ReadByModelCheck`). `FlightScanner` runs it alongside entity extraction for screenshots and selected text, never for barcodes. Foreground only: AICore blocks background use, so step 6 can't use it.
- **Online AI (step 3):** `data/online/`. `OnlineAi.kt` is pure and tested: providers and default models (Claude `claude-haiku-5-5`, OpenAI `gpt-6-luna`, Gemini `gemini-3.5-flash-lite`, Custom has none), `OnlinePolicy` (when to ask: "only when needed" = the phone found no flight or none with a route; https-only base URL; key masking), `PrivacyNote` (the Add flight line and Settings footer switch with on/off, mode and key), and `OnlineProtocol` (one JSON schema for all; OpenAI/Custom `chat/completions` and Gemini `generateContent` bodies and parsers; Custom gets no `response_format`). `OnlineReader` sends straight from the phone: Claude through the official `anthropic-java` SDK (effort low, `output_config.format` json_schema), the rest through OkHttp; "Test" uses each provider's free get-model endpoint. `KeyVault` encrypts keys with an AES-GCM Android Keystore key into `online_ai_keys.xml`, which `backup_rules.xml` / `data_extraction_rules.xml` exclude; keys are never in the JSON backup or logs (no OkHttp logging). `FlightScanner` asks online after the phone is done; pictures are scaled to a 1568 px long edge and re-encoded as JPEG (drops EXIF); barcodes are never sent. Online answers use `NanoResultValidator` with `requireEvidence = false` (format and range checks only) and `NanoMerge` with `UncertaintyKind.ReadOnlineCheck`, so everything they add is yellow on the review page. Release builds need the ML Kit `nl` keep rules (entity extraction crashed without them once `mlkit.common` was kept). The SDK adds about 1.2 MB (release APK 6.8 MB). Verified on the emulator with a fake key: settings page, masking, 401 → "密钥无效" for both Test and a real `messages.create` in the release build; real answers from Claude, OpenAI, Gemini and a custom server still need the owner's keys.
- **Airline colours (step 4):** Settings → Appearance (new page; the theme part moved there from Settings). `ui/theme/AirlineScheme.kt` makes a full scheme plus status colours from a brand colour with `com.materialkolor:material-color-utilities` (SchemeExpressive, SPEC_2025); `AirlineSchemeTest` checks Qantas and Sky, light and dark, colour for colour against `gen-colors.mjs` (fixture `app/src/test/resources/airline-scheme-reference.json`). The Kotlin port picks a darker dark-mode primaryContainer than the script's JS 0.4.0, so the four dark primary roles are pinned to the script's rule in `ScriptDarkPrimary`; if the token script ever moves to a newer library, regenerate the fixture and drop that class. Brand colours: `data/brand/AirlineBrandColors.kt` (about 50 airlines, approximate; correct freely), else the logo's colour via androidx Palette, remembered per IATA in `airline_colours` prefs (`AirlineColors`). `AirlineTheming` (pure, tested) picks the airline: Flight pages = the detail and share routes (wrapped in `FlightPageTheme` in AppRoot, so their sheets and dialogs follow), Whole app = the next flight's airline at the root plus each flight page its own; chroma < 16 keeps the user's theme.
- **Frosted surfaces (step 5):** Settings → Appearance → Surfaces (`surfaces` in DataStore, default Solid). Pure rules in `ui/theme/Surfaces.kt` (`effectiveSurfaceStyle`, `solidReason`, `GlassRole` opacities 62/68/70%, `contrastRatio`), tested in `SurfacesTest`, including a contrast check of `onSurface` on glass over the worst flat backdrops in every preset plus Qantas and Jetstar. `onSurfaceVariant` on glass would need ~82% opacity in dark themes, so secondary text and icons on glass switch to `onSurface` (`chromeVariantColor()`, `LocalOnGlass`). `rememberSurfaceConditions()` (`SurfaceConditionsUi.kt`) watches Battery Saver, high-contrast text (API 36) and the system contrast level (API 34, medium or high = solid); `HazeBlurDefaults.isBlurEnabledByDefault()` stands for "device supports it". MainActivity provides `LocalSurfaceStyle` and `LocalSurfaceConditions`. Glass is `Modifier.chrome(role, shape, solid, haze)` in `ui/components/Glass.kt` (Haze 2.2 `haze-blur`, 28dp, half-resolution input via `HazePerformanceMode.Performance`, no noise, 1dp outlineVariant 50%); in Solid it is the old `clip + background`, so Solid looks exactly as before. Blur sources: the NavHost (`rootHaze` in AppRoot, for the nav bar and a masked status-bar strip that replaces the gradient scrim), each page under a pinned top bar (`GlassTopBarPage`: detail and both stats drill-down pages; Solid keeps the bar scrolling with the content, Frosted pins it and leaves an invisible stand-in so the layout doesn't move), and the map canvas (header and stats sheet). Frosted drops the halftone dissolve. The camera page keeps the solid scrim. No menus or modal sheets exist yet; dialogs stay solid per §9.
  - Map speed: the emulator (SwiftShader) measured 0.2–1.8 s a frame for both Solid and Frosted, with host load around 8, so it can't tell them apart. Check panning on a real phone.
  - The emulator has no AICore, so it always shows "Not on this phone" and uses rules. Nano needs a real Pixel 9/10 (no unlocked bootloader).
  - Release builds need `-keep class com.google.mlkit.common.** { *; }` (in `proguard-rules.pro`): without it R8 breaks the ML Kit component registry and `Generation.getClient()` throws a NullPointerException.
  - Settings → Import from pictures: "Spot flights in new screenshots" is shown off and disabled until step 6. "Selected text" enables or disables the `.ProcessTextAlias` component. "Boarding pass scanner" (`boarding_pass_scanner` in DataStore) hides the camera tile in Add flight.
- **Share card:** `ui/share/` renders the Figma "Share" card to a PNG, shared via FileProvider or saved to Pictures/flyRecorder.
- **Emulator:** AVD `Pixel_10_Pro`. If it's down, start it with `nohup ~/Library/Android/sdk/emulator/emulator -avd Pixel_10_Pro -no-snapshot-save &`. Drive it with `adb shell input tap` and `uiautomator dump`. The screen is 1280×2856.
- **Tests:** about 113 JVM unit tests in `app/src/test`. Keep them green and add tests for new pure logic.

## Designed, ready to build (2026-12-11)

The owner approved these designs in Figma and wants them built one step at a time, each in its own session. A ready-to-paste prompt for each step is in `docs/BUILD_PROMPTS.md`. Finish and commit a step before starting the next one: steps 1–3 and 4–5 all touch the Settings screen and `strings.xml`.

Figma sections on the Screens page (rows: light EN / dark EN / light zh-CN):
- **"EN · Import from screenshot (proposal)"** (node `73:1123`). Entry `73:1124`, share sheet `74:1150`, reading `74:1223`, review `73:1180`, no flight found `75:1151`, screenshot notification `75:1187`, settings `75:1235`, Online AI `77:1276`, Online AI with Custom provider `78:1318`, entry with online AI on `78:1396`, reading with online AI `78:1453`.
- **"EN · Frosted & airline colours (proposal)"** (node `82:1426`, rows light / dark). Appearance settings `82:1427`, detail frosted `82:1548`, detail solid `82:1643`, home in Qantas colours `82:1737`, map frosted `82:1894`. The Color variable collection has example modes `Qantas Light` / `Qantas Dark`, generated by the same algorithm as the presets.
- Rules for airline colours and frosted surfaces are in the design skill, §1.5 and §9.

| # | Step | Needs |
|---|---|---|
| 1 | ✅ Done in 0.6.1. Import from a picture, no AI: boarding pass barcode (BCBP), screenshot OCR + entity extraction, share target and text selection menu entries, review page, no-flight page | — |
| 2 | ✅ Built 2026-12-11, not yet released or tried on a phone. Gemini Nano on the phone (ML Kit GenAI Prompt API) to structure OCR text; falls back to rules when unavailable | 1 |
| 3 | ✅ Built 2026-12-11, not yet released or tried with a real key. Online AI with the user's own key: Claude / OpenAI / Gemini / Custom (OpenAI-compatible base URL); key in Android Keystore, never in backups or logs; no server in between | 2 |
| 4 | ✅ Built 2026-12-11, not yet released. Airline colours: Off / Flight pages / Whole app; seed from the airline brand colour through SchemeExpressive + SPEC_2025; fall back to the theme colour when chroma < 16 | — |
| 5 | ✅ Built 2026-12-12, not yet released or tried on a phone. Frosted surfaces: Solid / Frosted, Haze backdrop blur on bars, sheets and menus only; solid when Battery Saver or high contrast is on (Android has no public "reduce transparency" switch) | 4 |
| 6 | Spot flights in new screenshots (default off): WorkManager content-URI trigger, notification, on-device only | 2, last |

## Ideas the owner is weighing (not decided)

1. **Which map style to keep.** Both are built (0.4.1). The owner may keep the toggle, pick one, or still try a tile map (MapLibre + a tile provider: richest look, but adds a dependency, network use and possibly an API key).
2. **Live flight card on the lock screen / AOD / status bar.**
   - Android 16 "Live Updates": an ongoing notification with `Notification.ProgressStyle`, asking to be promoted (`EXTRA_REQUEST_PROMOTED_ONGOING`, permission `POST_PROMOTED_NOTIFICATIONS`). On Pixel it shows at the top of the shade, on the lock screen and AOD, and as a status-bar chip.
   - Needs `POST_NOTIFICATIONS`, a scheduler that starts it before departure (WorkManager / exact alarm) and updates progress through the flight.
   - Without live data it can still run from the scheduled times (countdown to departure, progress in the air, landing time).
3. **Live status updates (delay, gate change).** Not built today: nothing refreshes a saved flight.
   - Needs periodic refresh for flights in the next ~24 h (WorkManager), a diff against the saved flight, and a notification on change.
   - The AviationStack free plan (100 calls/month, HTTP only, recent-days data) is too small for polling. Real polling needs a paid plan or another provider (AeroDataBox, FlightAware AeroAPI…), behind the `FlightLookup` interface.
   - Ideas 2 and 3 work best together; 2 can ship first on schedule data alone.

## Deferred (don't start without the owner)

- **Dedicated release keystore** before any wider distribution.
- Widgets: v2 per the PRD.
