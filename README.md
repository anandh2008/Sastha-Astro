# Sastha Horoscope (Android APK)

Plain Android app (Capacitor WebView) that packs `index.html`. No login, no OTP.
Made by G.M.Dharmaraja

Repo files (all in the root, only the workflow is in a folder):
`index.html`, `logo.jpg`, `make_icons.py`, `MainActivity.java`, `build.js`,
`package.json`, `capacitor.config.json`, `.gitignore`, `.github/workflows/build-apk.yml`

- `logo.jpg` : app icon source. All icon sizes are generated at build time.
- `MainActivity.java` : makes "Download PDF" open Android's print dialog (choose "Save as PDF").
