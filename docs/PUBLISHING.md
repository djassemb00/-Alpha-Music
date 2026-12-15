# Publishing guide — F-Droid (#33) & Google Play (#34)

## What already exists in the repo

| Piece | Location |
|---|---|
| Signed release APK (CI, every push) | GitHub release `latest` |
| Debug APK (CI) | GitHub release `latest-debug` |
| Android App Bundle (AAB) | CI artifact `alpha-music-apks` |
| Fastlane lanes | `fastlane/Fastfile` (`build`, `play`, `metadata_check`) |
| Store metadata (en, ar) | `fastlane/metadata/android/` |
| F-Droid recipe | `fdroid/com.djassemb00.alphamusic.yml` |
| Privacy policy (en, ar) | `PRIVACY_POLICY.md` |
| Signing | `keystore/release.p12` + `keystore/keystore.properties` (used by Gradle) |
| Baseline profile | `app/src/main/baseline-prof.txt` + `profileinstaller` |

## F-Droid (#33)

1. **Choose a FOSS license** — add a `LICENSE` file at the repo root
   (GPL-3.0-or-later is the usual choice for this kind of app). F-Droid
   rejects submissions without a recognized free-software license.
2. Fork [fdroiddata](https://gitlab.com/fdroid/fdroiddata) and copy
   `fdroid/com.djassemb00.alphamusic.yml` to
   `metadata/com.djassemb00.alphamusic.yml`.
3. Fix the `License:` field to match the LICENSE you chose, set
   `Builds[].commit` to a tagged commit (e.g. `v1.0`), and run the local
   lint: `fdroid lint metadata/com.djassemb00.alphamusic.yml`.
4. Open a merge request. The bot builds the APK from source with
   `gradle=yes` and verifies the checksums.
5. Keep `fastlane/metadata/android/**` up to date — F-Droid mirrors it for
   the app listing (Fastlane-style metadata is natively supported).

## Google Play (#34)

1. Create a Play Console developer account (one-time $25 fee) and a new
   app with package `com.djassemb00.alphamusic`.
2. Create a **service account** in Google Cloud, grant it release access
   in Play Console → Users, and download its JSON key as
   `SUPPLY_SERVICE_ACCOUNT_JSON`.
3. CI already builds `app-release.aab` (artifact `alpha-music-apks`), and
   the APK is signed with the checked-in keystore — Play requires the
   **same upload key** for every future update, so keep `keystore/`
   safe and never rotate it accidentally.
4. Upload with Fastlane: `fastlane run play` (lane `play` in
   `fastlane/Fastfile`) or use the Play Console web upload for the first
   release. The lane publishes to the **internal** track as a **draft**.
5. Paste the hosted `PRIVACY_POLICY.md` URL into the Play Console privacy
   policy field (required before publishing).
6. Fill the store listing using `fastlane/metadata/android/` (title,
   short/full description are already written in en + ar).

## Notes

- `versionCode` / `versionName` live in `app/build.gradle.kts`
  (`versionCode = 1`, `versionName = "1.0"`) — bump them for every
  store submission and add a matching `fastlane/metadata/android/*/changelogs/<versionCode>.txt`.
- The bundled baseline profile (`app/src/main/baseline-prof.txt`) is
  installed by `androidx.profileinstaller` on first launch. For a richer
  profile later, add an AndroidX benchmark module, run it on a device,
  and replace the file with the generated one.
