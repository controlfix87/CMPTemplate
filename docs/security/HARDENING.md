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

The minimum-version block is not a security control: a patched app skips any check on the device. What must really
be refused to old or modified copies is refused by a server (hub skill `server-entitlement`).

## Owner steps (Play Console)

- Play App Signing.
- Protected with Play, Automatic protection: on, and test the build delivered by the internal track.
- Add a purchase ("Remove ads") only with server verification and Play Integrity (`server-entitlement`).
