# Sastha Horoscope (Android APK)

Plain Android app (Capacitor WebView) that packs `src/index.html`.
No login, no OTP, no extra features.

Made by G.M.Dharmaraja

## Build the APK (GitHub Actions, no PC needed)
1. Push all files of this folder to a GitHub repo (branch `main`).
   The hidden file `.github/workflows/build-apk.yml` must be included.
2. Repo > Actions > "Build APK" runs on every push (or press "Run workflow").
3. When the run is green: open it > Artifacts > `sastha-horoscope-apk` > download > unzip > `Sastha-Horoscope.apk` > install.

## Folders
- `src/index.html` : the app (logo is embedded inside it)
- `android-res/`   : app icon (Sri Yantra) in all sizes, copied into the Android project at build time
- `assets/splash.png` : plain launch screen colour (replaces Capacitor's default logo splash)
- `android-patch/MainActivity.java` : makes the "Download PDF" button open Android's print dialog

## Notes
- `Download PDF` opens Android's print dialog; choose "Save as PDF".
- Birth-place search uses the internet; everything else works offline.
- Debug APK: installs on any phone, but is not signed for Play Store.
- App name: set in `capacitor.config.json` (`appName`). Package id: `com.sastha.horoscope`
  (if you change it, change `appId`, the `package` line in `MainActivity.java`, and the folder path in the workflow).
