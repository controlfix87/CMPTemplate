# Creating a new Compose Multiplatform project

How to start a ControlFix app from this template (Android and iOS; desktop only with `--with-desktop`) and what to change before
the first release. The lessons behind these rules are in [INSIGHTS.md](INSIGHTS.md).

## 1. Generate

```bash
cd ~/data/develop/kmp/CMPTemplate && git pull --rebase
python3 scripts/new_project.py --name MyApp --destination ../MyApp   # package net.controlfix.myapp
# add --without-onboarding when the app needs no first-run setup
```

- `--name`: PascalCase, becomes the root project, theme (`MyAppTheme`), Application class and app name.
- `--package` (optional): lowercase reverse DNS, default `net.controlfix.<name>`; ControlFix apps never start
  with `com.`. It is exactly the Android `applicationId` and iOS bundle id, and so the app id of the reports
  service and the config server.
- The destination must not exist and must be outside the template. Nothing secret or machine-local
  is copied (`local.properties`, keys, build output, `.git`).
- Then: `git init`, first commit, create the GitHub repo `controlfix87/<Name>` (private unless the
  owner says otherwise), push to `main`.

## 2. Make it the product (first commit after generating)

| What | Where |
|---|---|
| App name in every language | `common/core/designsystem/.../composeResources/values*/strings.xml` `app_name` (+ Android `androidApp/src/main/res/values/strings.xml`, `translatable="false"` unless the launcher name is translated) |
| About line | `about_body` in all six languages |
| Privacy policy link | `ControlFixLinks.PRIVACY` (`common/feature/about/.../Links.kt`); stores require a real page |
| App mark and launcher icon | Replace `AppMark` (drawn in code) and `androidApp/src/main/res/drawable/ic_launcher_*`; keep the mark inside the launcher safe zone |
| Splash screen | Official SplashScreen API (`core-splashscreen`): replace the placeholder `androidApp/src/main/res/drawable/ic_splash_icon.xml` (mark inside the centre 192dp of 288dp) and, only if the brand differs, `splash_background`/`splash_icon` in `res/values{,-night}/colors.xml`. No splash Activity, no timed delay |
| Wordmark accent | `Wordmark(name, highlight = "Control")`-style highlight of part of the name, if the brand has one |
| Onboarding product step | `OnboardingStep.APP` + `AppStep()`; only what the app cannot work without (permission, account, first choice) |
| Desktop identity | `desktopApp`: `AppInfo` id = the Android package, window title, `packageName`/`packageVersion` |
| iOS identity | `iosApp/project.yml` bundle id = the Android package; display name |
| Ad places | `core:model` `BannerLocations`: one per screen that shows an ad (never the main, lock or sign-in screen); call `AdPlace(key)` there; `ONE_PER_SCREEN` = what a minor sees |
| AdMob | `admob.appId`, `admob.unit.banner` in `~/.gradle/gradle.properties` or `-P`; debug builds use Google's test ids and a release refuses them |
| iOS update button | `IOS_APP_STORE_ID` (`common/feature/update/.../UpdateRequiredScreen.kt`) |
| Privacy points | [PRIVACY.md](PRIVACY.md) into the privacy page, in all six languages |
| Terms | [TERMS.md](TERMS.md) published; `ControlFixLinks.TERMS` |
| Feature tour | The three pages in `common/feature/onboarding/.../FeatureTour.kt`: the product's own features |
| Remove ads, Play-only check | Play Console products, `play.licenceKey`, `signing.certs`, the worker's app entry: [security/HARDENING.md](security/HARDENING.md) |
| Usage statistics (optional) | `androidApp/google-services.json` (package and `.debug`); without it there is no analytics |
| Signing | `~/.gradle/gradle.properties` on the build machine: `controlfix.signing.<app>=<assets repo>/…/keystore.properties` (default ControlFix key; never copy the password into the repo) |
| Targets | Drop iOS (and/or desktop) when the core feature cannot exist there (GameController, LockdownControl): remove the target from the conventions and the host module, say why in the README |

Keep: the ControlFix palette and Exo 2, the language stack (en/he/ru/fr/es, never the device
language), Settings with the feedback menu (Suggest an idea / Report a bug) and the About sheet with support e-mail, the reports service app id = package.

### Config server (owner, admin UI)

Create the app with id = the package (`net.controlfix.<app>`). AdMob shows at every declared place from the first
start. In the admin UI, approve the places that should carry your own banners, remove the ones that should show no
ad, and set a minimum version only once that version is fully rolled out in the store.

## 3. Build features the template's way

- **Module per feature** under `common/feature/<name>` with the `cmptemplate.cmp.feature` convention
  (renamed to your project). Features never depend on each other; shared code goes to `common/core`.
  `scripts/check_project.py` enforces the boundaries and `commonMain` purity.
- **Screen = Root + Screen + ViewModel**: the ViewModel exposes one `StateFlow<UiState>` via
  `stateIn(viewModelScope, WhileSubscribed(5_000), initial)` and takes a sealed `Action`; `Screen`
  is stateless (`state`, `onAction`) and screenshot-testable; `Root` only does `koinViewModel()` +
  `collectAsStateWithLifecycle()`. Screens never inject repositories or managers.
- **State**: typed input and position in `SavedStateHandle`; settings in DataStore
  (`UserPreferencesRepository`, add keys there; renaming a key is a migration); data in a database
  per [PERSISTENCE.md](PERSISTENCE.md). Navigation results are state (e.g. `finished`), not events.
- **Koin**: one module per feature (`viewModelOf(::X)`, `parametersOf` for route arguments),
  platform pieces as `expect fun xModule()`, host facts (`AppInfo`, Android `Context`) from the host.
  Register the module in `appModules` and extend `KoinModulesTest`.
- **Navigation 3**: `@Serializable` keys, registered in `App.kt`'s `SerializersModule`; push guards
  against duplicate destinations; keep the back stack above `AppLocaleProvider`.
- **Strings**: only in `core:designsystem` resources, all six languages (en, he, ru, fr, es, am), same placeholders
  (checked). Hebrew: edit `values-he` only.
- **UI**: `ScreenHeader` (48dp back), `SectionCard`, `ContentMaxWidth` for wide screens,
  `safeDrawing` insets, a `testTag` on every control, `brandOutlinedButtonColors()` for outlined
  buttons, `primary` for accent text (readable on light and dark).
- **Network**: one `createHttpClient(base)` per service (HTTPS only), errors mapped to typed
  results, cancellation rethrown, `MockEngine` tests.
- **Security**: apply AgentsHub `skills/vibesec/CHECKLIST.md`; no secret in the app (the reports
  endpoint is public by design); redact before anything leaves the device.

## 4. Test (once, at the end of a round)

1. `python3 scripts/check_project.py && python3 -m unittest discover -s scripts/tests`
2. One build, through the queue (Mac lane builds the pushed commit, iOS targets on):
   `gw --host mac --pull 'androidApp/build/outputs/**' --pull 'desktopApp/build/outputs/roborazzi/**' :common:core:model:allTests :common:core:common:allTests testAndroidHostTest desktopTest :androidApp:recordRoborazziDebug :androidApp:lintDebug :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :desktopApp:recordRoborazziDesktop :common:sharedApp:linkDebugFrameworkIosSimulatorArm64 --continue`
3. **Look at every screenshot** (`*/build/outputs/roborazzi/`): contrast, RTL, overflow, Fold size.
   Add a shot for every new screen (stateless `Screen` with fixed state; one `setContent` per test).
4. Device run via `device-queue` with the debug + androidTest APKs, then `am instrument`; release
   the device the moment tests end. Device tests wait for the first screen (settings load first)
   and skip onboarding.
5. Record what ran and what did not in `docs/VALIDATION.md`.

## 5. Before the first release

- Real icon, about line, privacy page; signing property set; `:androidApp:assembleRelease` (R8)
  passes (`-Padmob.allowTestAds=true -Pallow.unpinned=true` only for a build that is never published; it also needs
  `-Pallow.sideload=true` to start outside Google Play) and the app starts from the
  release build. Check [security/HARDENING.md](security/HARDENING.md).
- A real report from a debug build lands in `~/data/tickets/<package>.debug/` and the ticket
  e-mail arrives (reports service, AgentsHub `tools/reports`).
- iOS (if kept): simulator run on the Mac; desktop: `:desktopApp:packageDistributionForCurrentOS`.
