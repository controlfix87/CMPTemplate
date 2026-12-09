# Template completion tasks

Review date: 2026-09-17. This file tracks the requested implementation, not tasks in the
other applications. Detailed future migration tasks are in each project's
`docs/MODERNIZATION_PLAN.md` and the workspace `../MODERNIZATION.md` index.

## Current migration status — 2026-09-19

Implementation and available Android validation are complete. The physical API 28 device
passed the three instrumentation cases; the remaining Android matrix and the full Apple
acceptance path remain external validation. No product-specific backlog is marked complete
by this migration update.

| ID | Status | Work and acceptance |
|---|---|---|
| TPL-001 | done | Inventory baseline, preserve local edits, run original host tests before changes |
| TPL-002 | done | Repair fail-open purity checker; test a nested platform import regression |
| TPL-003 | done | Compile/target API 37, retain min 26; explicit edge-to-edge, IME resize, normal recreation |
| TPL-004 | done | Offline runnable sample, working detail/back navigation and duplicate destination guard |
| TPL-005 | done | Nav3 shared serializable back stack, per-entry ViewModels/saveable state |
| TPL-006 | done | Saved search, stable list keys, one initial load and single in-flight retry; behavioral tests |
| TPL-007 | done | HTTP timeout/status/serialization/cancellation handling with MockEngine tests and HTTPS defaults |
| TPL-008 | done | Central production DI module list and resolution test; Android and iOS hosts consume shared UI |
| TPL-009 | done | Darwin engine, Apple Silicon framework and SwiftUI/XcodeGen host; macOS CI definition |
| TPL-010 | done | Generator validates identities, excludes machine files and renames sources; Python tests |
| TPL-011 | done | English/Hebrew resource parity, manifest/XML checks and module boundary guardrails |
| TPL-012 | done | Host/unit/APK tests, lint, release shrinking pass; renamed-project (`SmokeApp`) smoke build passes `scripts/verify.sh` end-to-end |
| TPL-013 | partial / external validation | Physical Samsung SM-G950F API 28 instrumentation passed recreation, safe bounds, and rotation/query restoration. API 28/35/37 matrix plus process-death/tablet/IME/font-scale/RTL/split-screen/predictive-back checks remain. |
| TPL-014 | external validation | Run macOS framework tests, Swift host build and iOS simulator journey on the MacBook Air M2; not executable on the current Linux host. |
| TPL-015 | done | Fixed a missing `onClose` import build bug found while running the gate; final code review pass; `docs/VALIDATION.md` records executed vs. external-validation evidence |
| TPL-016 | done | Language stack in `core:designsystem/i18n`: English/Hebrew/Russian/French/Spanish/Amharic by default (Spanish added T1493, Amharic T1662); one `LocaleManager` and one picker as the only way to change it; the layered Android fix that stops the platform resetting the app to the device language (Application context override, API 33+ per-app locale, config-change/resume re-assert, composition drift heal); `values-he` → `values-iw` build-time mirror so Hebrew resolves on API ≤ 33. `AppLocaleTest` (11 tests) plus a required-locale check in `scripts/check_project.py`; rationale in `docs/LOCALIZATION.md`. **iOS actuals are written but unexecuted** (ARM64 Linux host) and carry a documented CMP 1.11.1 limitation |
| TPL-017 | done (source) / validation pending | Compose Multiplatform template renamed to **CMPTemplate** (packages, plugin ids `cmptemplate.kmp.*` / `cmptemplate.cmp.*`, generator, docs); desktop (JVM) target in every library/UI module and a `desktopApp` host |
| TPL-018 | done (source) / validation pending | Roborazzi screenshot tests: Android (Robolectric, phone + Fold) and desktop |
| TPL-019 | done (source) / validation pending | ControlFix branding (palette, Exo 2, mark, wordmark), light/dark/system theme with bar icons following the app theme, shared components |
| TPL-020 | done (source) / validation pending | `feature:about`: branded About and report/suggestion screen to reports.controlfix.net, e-mail fallback to bugreport@controlfix.net, redaction, crash recorder (Android/desktop), tests |
| TPL-021 | done (source) / validation pending | Optional `feature:onboarding` (language + theme cards, step bar, skip, saved step, run again); `--without-onboarding` generator flag |
| TPL-022 | done (source) / validation pending | Generator `common/` allowlist and boundary-checker fixes (T0021 note), `docs/INSIGHTS.md` |

## Completion policy

Source/configuration implementation and actual platform validation are separate.
Do not mark device/macOS checks complete from a build script or from compiling an APK.
For a new product, add its database/authentication/background tasks only when needed,
with migrations, DI and tests in the same feature change.
