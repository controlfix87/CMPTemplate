# Release hardening

What every app from this template ships with. `scripts/check_project.py` fails when one of the checked items is
weakened.

## In the project

| Item | Where | Checked |
|---|---|---|
| R8 and resource shrinking, never debuggable | `androidApp/build.gradle.kts` release | yes |
| No cleartext traffic, system certificate authorities only | manifest, `res/xml/network_security_config.xml` | yes |
| No backup and no device transfer of app data | manifest, `res/xml/data_extraction_rules.xml` | yes |
| Only the launcher is exported without a permission | manifest | yes |
| No signing key in the project | `.gitignore`, generator | yes |
| Release signed only with the ControlFix master key (alias `ControlFix`) | `androidApp/build.gradle.kts` | at build |
| A release refuses Google's test ad ids | `androidApp/build.gradle.kts` | at build |
| No verbose or debug log lines in release | `androidApp/proguard-rules.pro` | |
| HTTPS-only HTTP client; server answers checked field by field | `core:network`, repositories | tests |
| No secrets in the app; reports redacted on the device | `feature:about` | tests |
| No ads SDK call before the age screen is answered | `AdsController` | tests |
| A release runs only as a Google Play install: installer, pinned signing certificate, server answer | `play/PlayInstallCheck.kt`, `GenuineInstallPolicy` | yes + tests |
| A release without `signing.certs` and `play.licenceKey` is refused | `androidApp/build.gradle.kts` | yes |
| Ad removal only with a lease the server signed after checking the purchase with Google and Play Integrity | `billing/`, ControlFix worker | tests |
| Usage statistics off until an adult switches them on | manifest, `UsageStats.kt` | yes |
| A restored settings file is size-capped, checked field by field and never grants anything | `SettingsBackupCodec` | tests |

The Play-only check refuses every other install of a release build, also FreeStore and sideload. For a test build
that is never published: `-Pallow.sideload=true` (and `-Pallow.unpinned=true`). A product that is also given out
outside Google Play has to drop the check. It is on the device, so a patched app can remove it.

The minimum-version block is not a security control: a patched app skips any check on the device. What must really
be refused to old or modified copies is refused by a server (hub skill `server-entitlement`).

## Owner steps (Play Console)

- Play App Signing. Put the app signing certificate's SHA-256 (base64url, no padding) in `signing.certs` and the
  licence key (Monetisation setup) in `play.licenceKey`; both are public and may be committed in `gradle.properties`.
- Protected with Play, Automatic protection: on, and test the build delivered by the internal track.
- Remove ads: create the one-time products `donate_1`, `donate_2`, `donate_3`, `donate_5`; give the worker's Google
  service account access to the app; add the app to the worker's `ENTITLEMENT_APPS` (its products, `consumable: true`,
  certificates) and deploy. Details: hub skill `ads-free`.
- Test purchases with licence testers only.
