# Changelog

- Android modernisation finished: fold hinge/tabletop-aware two-pane (androidx.window), headings, large-font fixes (option cards, onboarding buttons), settings category saved across process death, predictive back enabled, screenshot tests for hinge and 200% font scale.

## [Unreleased]

### Added
- Age screen shows circles: <14, 14, 15, 16, 17, 18, >18; only under 18 / 18+ is stored. Build and s8 look passed; instrumented test not run. (T1680)
- Amharic (am) is the sixth shipped language: full strings, AppLocale, checks, Android filters, iOS list, docs, am screenshot (T1662)
- Added remove-ads purchase with VIP, ad level, Play-only release block, in-app updates, settings backup, feature tour, opt-in usage statistics and terms page (T1641)
- Template apps use net.controlfix.<appname> packages and ship the minimum-version block, age screen, ad places with owner banners, remote config and release hardening (T1639)
- Remote About content: the About sheet's texts, "Made by" logo (light/dark) and links come from the ControlFix RemoteConfig server (`GET /v1/about`, per app and language), cached per language in its own DataStore file, each field falling back to the built-in one; shared `RemoteConfigClient` (core:network) and `RemoteConfigCache` (core:datastore); tests and LTR/RTL screenshots written; unbuilt, not run on a device; server side not deployed yet (T0005)
- Spanish (es) ships as the fifth default language (T1493)
- Generator makes Android + iOS by default; desktop with --with-desktop; 17 generator tests pass; a generated app builds (debug) and its Android host tests pass; iOS host not built (T1396)
- Device pass on Mac emulators (tablet, big phone, API 28 phone): launch, rotation, 200% font, dark, back, no crashes; recorded in docs/ANDROID-MODERNIZE.md (T1286)
- Tabletop/deep-link already in place, tests green on Mac (T1254)
- Two-pane example/settings/onboarding, tests added, dialog shot fix; unbuilt (T1234)
- Two-pane layouts from 600dp (foldable inner screen, tablet, landscape): Example list+detail with persisted selection, settings categories+content, two-column onboarding welcome; Roborazzi shots for Fold inner and tablet; feedback dialog shot made idle-safe (T1234)
- Merged audit/architecture-infrastructure into main (a152322; stricter boundary checks, verify.sh via gw, iOS CI path, audit docs; AGENTS.md left out); deleted dev + audit branches (local and remote); check_project + 15 script tests pass (T1136)
- About/reports per feedback-report skill: Settings screen with feedback menu + About sheet, two-state popup (consent off, reply e-mail), snackbars, mail fallback; tests pass (about 15x2, Koin 3); verified on s25 light+dark (fixed black action icons in dark); pushed 648563e (T1130)
- Official SplashScreen API (core-splashscreen 1.2.0), placeholder ic_splash_icon, light/dark brand colours, held until first settings read; verified on s25 (API 37, light+dark) and s8 (API 28); pushed 042d58d. Host note: ~/.gradle aapt2 override points to missing ~/bin/aapt2 (T1078)
- Android splash on the official SplashScreen API (`core-splashscreen` 1.2.0): `Theme.CMPTemplate.Starting`, placeholder `ic_splash_icon`, light/dark brand colours, held only until the first settings read (`App(onFirstScreenReady)`) (T1078)
- CMPTemplate: Compose Multiplatform (Android, iOS, desktop), Roborazzi screenshots, ControlFix branding, About + reports to reports.controlfix.net with e-mail fallback, optional onboarding, DataStore settings, ViewModel-owned state; repo and folder renamed to CMPTemplate (T0978)

### Fixed
- Ads: AdMob now shows by default at every ad place; the server's off list is what empties one and an owner banner still wins (from Lockie) (T1647)
- Brand-coloured outlined buttons, system back in onboarding, RTL/locale screenshots, device tests wait for first screen; validated on s8 and generated projects; reports worker can e-mail tickets (deploy pending owner OK) (T0996)

### Changed
- Five app languages enforced for every module's strings and declared in the iOS bundle (iOS not built) (T1594)
- Device checks on mac-phone-big pass (onboarding, two-pane, Settings); fixed pane selection reset in widened detail route; mac-tablet did not boot (T1312)
- Device pass on mac-tablet, mac-phone-big, mac-phone-small: no crash/ANR, rotation/font/dark/fold-size ok; only onboarding step 1 exercised (T1286)
- Modernisation finished, recordRoborazzi green (T1244)
- SDK/edge-to-edge already compliant; a11y semantics fixes pushed; unverified, awaiting combined round (T1218)
- minSdk 28 (Android 9) instead of 26; CI device matrix API 28/35/37 (T1177)
- Merged audit/architecture-infrastructure: layer import and nested-module boundary checks in check_project.py, verify.sh runs Gradle through the build queue when present, iOS CI derived-data path, audit docs (not copied into generated projects); AGENTS.md left out (T1136)
- About and reports follow the feedback-report skill: About route is Settings with a feedback menu (Suggest an idea / Report a bug, one two-state popup, log consent off by default, reply e-mail, snackbar results, mail fallback) and the About bottom sheet; report screen and crash kind removed (T1130)
- docs/NEW_PROJECT.md: how to create and ship a new app from the template; AgentsHub skill cmp-project (T1009)
- Docs: CMP-APP-PROMPT.md, the brief for building a CMP app for Android and iOS (architecture, Android CLI, edge-to-edge, rotation, Roborazzi and device tests) (T1006)

