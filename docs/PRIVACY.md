# Privacy points of the template's features

Put these in the product's privacy page (`ControlFixLinks.PRIVACY`), in English, Hebrew, Russian, French,
Spanish and Amharic, and remove what the product does not use.

- **Supported version:** the app asks the ControlFix config server, with the app's version only, whether that
  version is still supported.
- **Age question:** the app asks how old you are (one tap: under 14, each age from 14 to 18, or over 18; no birth date). Only whether you are under 18 or not is kept, never the age you picked. The answer stays on this
  device and is used only to choose the kind of ads. Users under 18 see only non-personalised, child-safe ads,
  served without the advertising ID.
- **Own banners:** the app asks the ControlFix config server for banners, with the app id, language and version. It
  sends anonymous per-banner view and tap counts: no identifiers, no personal data.
- **Google AdMob** (Android, where shown): Google's ads SDK; adults in the EEA and UK are asked for consent first
  and can change it in Settings, "Ad privacy choices".
- **Removing ads** (Android, optional): payment is handled by Google Play. To check it, the app sends the ControlFix
  server the purchase token and a Google Play Integrity token; the server keeps what it needs to prove the purchase.
  The app shows a random install id; if you send it to us, we can switch ads off for that install.
- **Genuine copy check** (Android): about once a day a Google Play Integrity token goes to the ControlFix server,
  which answers whether this is the app from Google Play.
- **Usage statistics** (off unless you switch them on, adults only): Google Analytics for Firebase and one anonymous
  count a day (app version, whether ads are removed). No advertising id.
- **Settings backup:** a file you save yourself with your choices (theme, language, ad level, update check). It is
  not sent anywhere.
- **Reports:** what you write, device details and, only if you tick the box, the redacted app log.

Play Data safety: add the app's interactions (banner counts, not linked to the user), purchase history (Remove ads),
what AdMob collects and, with Firebase configured, app activity and the app instance id (optional, user choice).
