# Jathagam APK

Plain Android app (Capacitor WebView) that packs `src/index.html` as it is.
No login, no OTP, no extra features.

Made by G.M.Dharmaraja

## Build the APK (GitHub Actions, no PC needed)
1. Push all files of this folder to a GitHub repo (branch `main`).
   The hidden folder `.github/workflows/build-apk.yml` must be included.
2. Repo > Actions > "Build APK" runs on every push (or press "Run workflow").
3. When the run is green, open it > Artifacts > `jathagam-apk` > download > unzip > `Jathagam.apk` > install.

## Change the app later
Replace `src/index.html` with the new file and push. A new APK is built.

## Notes
- `Download PDF` opens Android's print dialog; choose "Save as PDF".
  (`build.js` adds a small shim to the built copy only; `src/index.html` is never edited.)
- Birth-place search uses the internet; everything else works offline.
- The APK is a debug build: installs on any phone, but is not signed for Play Store.
- Package name: `com.anandh.jathagam` (edit `capacitor.config.json` and the `package` line in
  `android-patch/MainActivity.java` together if you change it).
