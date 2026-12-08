# Validation report

Evidence gathered on this ARM64 Linux host, JDK 21, Android SDK platform 37, on
2026-09-17. This records what was actually executed, not what compiled or what a
script claims. See `TESTING.md` for the full required matrix and `TASKS.md` for
task status.

## Clean-branch reconciliation, 2026-09-18

The template was rechecked from a clean branch created from `main` at commit
`8f9fd6e`. The original checkout was not modified. `android init` completed
successfully, `./gradlew --version` confirmed Gradle 9.6.1 on JDK 21, and the
dependency-free project checker plus its nine Python regression tests passed.

The Gradle verification gate could not start on this clean clone because the
execution environment did not expose an Android SDK (`ANDROID_HOME` and
`ANDROID_SDK_ROOT` were unset and no `local.properties` was present). Gradle
stopped with the expected SDK-location error while resolving
`:sharedApp:testAndroidHostTest`; this is an environment prerequisite failure,
not a source or test assertion failure. Re-run `./scripts/verify.sh` after
copying `local.properties.example` to `local.properties` and setting `sdk.dir`
to an installed SDK 37 path. No Android device or macOS/M2 host was available,
so TPL-013 and TPL-014 remain external validation tasks.

## Executed and passing

| Check | Command | Result |
|---|---|---|
| Static project checks (purity, localization, module boundaries, manifest) | `python3 scripts/check_project.py` | Pass |
| Generator/checker unit tests | `python3 -m unittest discover -s scripts/tests -v` | 6 tests, pass |
| Shared/common tests | `./gradlew :common:core:model:allTests :common:core:common:allTests` | Pass |
| Feature ViewModel/HTTP/DI host tests | `./gradlew testAndroidHostTest` | Pass |
| Android app unit tests (Koin module resolution) | `./gradlew :androidApp:testDebugUnitTest` | Pass |
| Lint | `./gradlew :androidApp:lintDebug` | 1 informational warning only (`DataExtractionRules` attribute is a no-op below API 31, by design since minSdk is 28); no actionable findings |
| Debug APK + instrumentation APK assembly | `./gradlew :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest` | Pass |
| Release build with R8 + resource shrinking | `./gradlew :androidApp:assembleRelease` | Pass, unsigned release APK produced |
| 16 KB page / ZIP alignment check | `python3 scripts/check_apk.py androidApp/build/outputs/apk/debug/androidApp-debug.apk` | Pass, 2 native 64-bit libraries checked |
| Renamed-project generation | `python3 scripts/new_project.py --name SmokeApp --package com.example.smokeapp --destination <tmp>` | Generated project has no leftover `cmptemplate`/`CMPTemplate` identifiers outside the generator script/tests themselves |
| Renamed-project full verification gate | `./scripts/verify.sh` in the generated `SmokeApp` copy | Pass end-to-end (static checks, generator tests, Gradle unit tests, lint, debug + androidTest APK assembly), then deleted |

## Language stack (TPL-016), executed 2026-09-18

| Check | Command | Result |
|---|---|---|
| Locale unit tests | `./gradlew :common:core:designsystem:testAndroidHostTest` | `AppLocaleTest`, 11 tests, 0 failures (shipped-language set, code round-trip, RTL set, legacy `iw`→`he` normalisation, and `LocaleManager` repairing **and persisting** a missing/unrecognised preference) |
| Locale in the production DI graph | `./gradlew :androidApp:testDebugUnitTest` | `KoinModulesTest`, 2 tests, 0 failures — `LocaleManager` now resolves from `appModules` |
| Required-locale + string parity | `python3 scripts/check_project.py` | Pass, with `REQUIRED_LOCALES = ('he', 'iw', 'ru', 'fr', 'es')` enforced alongside the existing key/placeholder parity |
| Checker tests, including the new required-locale case | `python3 -m unittest discover -s scripts/tests` | 9 tests, pass (`test_missing_required_locale_fails` deletes a locale directory and asserts the checker reports it) |
| Full gate after the change | `./scripts/verify.sh` | Pass end-to-end |

**Not executed here.** Everything about this feature that needs a device is unexecuted on this
host: no device is attached, so the `docs/TESTING.md` "Locale stability" row — rotation, dark-mode
toggle, font scale, split screen, background-and-return, reinstall, system-language change, each on
a device whose system language differs from the app's — has not been run against this template.
Likewise the API ≤ 33 Hebrew check that the generated `values-iw` mirror exists to satisfy.

The same fix *was* validated on real hardware in the sibling FreeStore app it was derived from: a
`he-IL` Samsung SM-S938B, where the app's reported configuration went from `[he_IL,en_US…] ldrtl`
to `[en,he_IL,…] ldltr`, held through both dark-mode toggle directions and a force-stop relaunch,
and reverted an externally-set per-app locale. That is evidence for the approach, **not** for this
template's build of it. Rotation was not covered even there — the phone was locked throughout, so
`user_rotation` never took effect.

**iOS `CFBundleLocalizations` (en, he, ru, fr, es): declared, never built or run.** Open: whether iOS
shows a per-app language setting and how it interacts with the in-app picker.

**iOS: written, never compiled, never run.** `common/core/designsystem/src/iosMain/.../i18n/` has no
compilation on this ARM64 Linux host (iOS targets are off unless `cmptemplate.enableIos=true` or
macOS). Beyond compilation it carries a documented CMP 1.11.1 limitation — see
[LOCALIZATION.md](LOCALIZATION.md).

## Earlier findings

Two real bugs were found and fixed while running the original gate, not by source review alone:

- `androidApp/build.gradle.kts` mipmap-anydpi adaptive icon appeared to be missing from
  AAPT (`resource mipmap/ic_launcher ... not found`) on a fresh `processDebugResources`
  run; a stale local Gradle build-cache entry from before the icon files were added was
  the actual cause. Clearing `androidApp/build` and the build cache and rerunning with
  `--rerun-tasks` fixed it; no source change was needed. Kept here because it looked
  like a resource-authoring bug until reproduced with a clean cache.
- `androidApp/src/main/kotlin/com/cmptemplate/app/di/AppModule.kt` used Koin's `onClose`
  infix without importing `org.koin.dsl.onClose`, which failed `compileDebugKotlin`
  with unresolved-reference errors. Fixed by adding the import.

## Not executed here (explicitly external validation)

The CI workflow retains the shrunk Android release APK/mapping outputs and
the macOS framework/host build outputs as review artifacts when those lanes
pass. Artifact retention makes the platform acceptance evidence inspectable
without copying build output into the repository.

- **TPL-013 — Android instrumentation on real hardware/emulators (API 28/35/37):** no
  device or emulator is attached to this host. `assembleDebugAndroidTest` compiling is
  evidence of compilation only, not of `connectedDebugAndroidTest` passing. Real phone
  rotation, foldable/tablet, process-death (`adb shell am kill`), IME, font-scale, and
  RTL checks from `TESTING.md`'s required release matrix are unexecuted.
- **TPL-014 — Apple platform build/tests:** this host is ARM64 Linux, not macOS. Darwin
  Kotlin/Native compilation, `scripts/ios-project.sh` (`xcodegen generate`), the Xcode
  build of `iosApp`, and an iOS Simulator search/detail/rotation journey are unexecuted.
  macOS CI is defined in `.github/workflows/ci.yml` but its actual run is not evidence
  gathered on this host.

Do not infer either of the above passed from a green Gradle build, a compiled test APK,
or a workflow YAML file existing. They require the stated hardware/OS and are separate
acceptance gates from this report.

## Physical device validation (2026-09-19)

Using Android SDK `/home/mobihen87/data/develop/sdk/sdk` and USB device `ce031713c28ccc130d` (Samsung SM-G950F, API 28):

- `:androidApp:assembleDebug` passed.
- `:androidApp:connectedDebugAndroidTest` produced the debug and test APKs.
- Direct instrumentation run passed all 3 tests (`RestorationTest`): activity recreation state restoration, safe-drawing-area layout, and phone rotation query preservation.
- The debug APK launched successfully on the physical device.

## CMPTemplate update — 2026-11-14 (commits b3a21cc..a473384)

Executed on the Mac build lane (macOS, JDK 21, iOS targets on), commit b17fc22, one combined run:
`:common:core:model:allTests :common:core:common:allTests testAndroidHostTest desktopTest
:androidApp:recordRoborazziDebug :androidApp:lintDebug :androidApp:assembleDebug
:androidApp:assembleDebugAndroidTest :desktopApp:recordRoborazziDesktop
:common:sharedApp:linkDebugFrameworkIosSimulatorArm64` — **BUILD SUCCESSFUL**. Static checks and
the 12 Python generator/checker tests pass on Linux. 12 Android (Robolectric) and 3 desktop
screenshots were recorded and reviewed; the review found an unreadable label on the report screen,
fixed in a473384 and re-recorded.

Not executed: device instrumentation (`connectedDebugAndroidTest`), the iOS simulator app run,
a Gradle build of a generated project (CI defines it), and a live report to reports.controlfix.net
(the sender is covered by MockEngine tests only).

## Follow-ups — 2026-11-14 (commits 6dee8c0..927c069)

- Mac lane, one combined run at 6dee8c0: tests, lint, APKs, Android + desktop screenshot recording,
  iOS simulator framework link — BUILD SUCCESSFUL. Screenshots reviewed (Hebrew now RTL, About
  buttons in the brand colour).
- Device: `connectedDebugAndroidTest` equivalent (`am instrument`) on Samsung SM-G950F (s8, API 28)
  at 927c069 — **OK (3 tests)**. The first attempt failed 2/3 (setup ran before the DataStore read
  drew a screen); fixed in 927c069.
- Generated projects at 927c069 on the Mac: `SmokeNotes` (assembleDebug, desktop compile, about
  desktop tests) and `BareNotes --without-onboarding` (assembleDebug, desktop compile, unit +
  screenshot tests) both build.
- Still not executed: the iOS app on a simulator, API 35/37 device lanes, a live report to
  reports.controlfix.net.

## AdMob on by default — 2026-12-08 (146b8a7)

- Mac lane, one run: the same tasks and flags as the 10d09bd run below — **BUILD SUCCESSFUL**, 336 tests, 0 failed.
- `python3 scripts/check_project.py` and the 20 script tests pass on Linux.
- Device: Android 9 emulator (`mac-phone-small`), `am instrument` — **OK (3 tests)**, no crash. With no server answer
  the app asked Google's consent service, so the ad place is reached by default.
- Not executed: a loaded ad. This emulator's network resolves Google's ad hosts to localhost, so Settings showed
  only the reserved, empty ad space.

## net.controlfix packages, gates, ads, Play features — 2026-12-08 (up to 10d09bd)

- Mac lane at 10d09bd, one run: `:common:core:model:allTests :common:core:common:allTests testAndroidHostTest
  desktopTest :androidApp:testDebugUnitTest :androidApp:recordRoborazziDebug :androidApp:lintDebug
  :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :androidApp:assembleRelease
  :desktopApp:recordRoborazziDesktop :common:sharedApp:linkDebugFrameworkIosSimulatorArm64
  compileTestKotlinIosSimulatorArm64 -Padmob.allowTestAds=true -Pallow.unpinned=true` — **BUILD SUCCESSFUL**,
  334 tests, 0 failed, no lint errors. Screenshots reviewed (phone, Fold, tablet; light, dark, Hebrew).
- After 10d09bd: tests marked for `--without-onboarding` and the statistics "off" fix, checked by one more Mac run
  (`:androidApp:testDebugUnitTest :androidApp:lintDebug :androidApp:assembleRelease`, test ads and no pins allowed) before the merge to main.
- A project generated with `--without-onboarding` compiles, unit and device tests included (Linux).
- `python3 scripts/check_project.py` and the 20 script tests pass on Linux.
- Device: Android 9 emulator (`mac-phone-small`), `am instrument` — **OK (3 tests)**; a normal first launch walked
  through age question, feature tour, setup, home, Settings and the ads-off dialog without a crash.
- Found and fixed on the way: the device tests hung forever behind the held splash screen (since the splash was
  added), onboarding icons black on navy, language names broken mid-word, and a `--without-onboarding` project
  whose screenshot tests named removed classes.
- Not executed: anything that needs Google Play (a purchase, an update, the Play-only block on a release, Play
  Integrity), a release APK on a device (it is unsigned and unpinned here), the worker routes live, Firebase with a
  real config, the iOS app on a simulator, API 35/37 devices.
