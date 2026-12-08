# Privacy points of the template's features

Put these in the product's privacy page (`ControlFixLinks.PRIVACY`), in English, Hebrew, Russian, French and
Spanish, and remove what the product does not use.

- **Supported version:** the app asks the ControlFix config server, with the app's version only, whether that
  version is still supported.
- **Age question:** the app asks whether you are 18 or older (no birth date, no exact age). The answer stays on this
  device and is used only to choose the kind of ads. Users under 18 see only non-personalised, child-safe ads,
  served without the advertising ID.
- **Own banners:** the app asks the ControlFix config server for banners, with the app id, language and version. It
  sends anonymous per-banner view and tap counts: no identifiers, no personal data.
- **Google AdMob** (Android, where shown): Google's ads SDK; adults in the EEA and UK are asked for consent first
  and can change it in Settings, "Ad privacy choices".
- **Reports:** what you write, device details and, only if you tick the box, the redacted app log.

Play Data safety: add the app's interactions (banner counts, not linked to the user) and what AdMob collects.
