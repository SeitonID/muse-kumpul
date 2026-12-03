# Muse Hub Android (`id.seiton.musehub`)

Aplikasi Android native (**Kotlin + Jetpack Compose + Material 3**) pengganti `muse-desktop` (Electron) dengan arsitektur **Single Embedded WebView + Per-Account Cookie Vault**:

- **Nol penumpukan jendela browser**: selalu hanya 1 `WebView` terintegrasi di memori (~120–180 MB datar untuk 2 maupun 50 akun).
- **Cookie Vault kompatibel `seiton_suite`**: impor langsung file `sessions/<email>.json` hasil `muke.py` dengan 1 tap.
- **Perbaikan penuh bug `discussion-agent.js`**: `MuseBridgeJs` memantau node bubble pesan baru di kontainer chat (bukan `document.body.innerText.slice`), sehingga tidak salah baca riwayat sidebar dan tidak timeout pada balasan singkat.
- **Tracker Blocker bawaan**: memblokir `doubleclick.net`, `fbthirdpartypixel.com`, `pixel.tapad.com`, dll. agar loading cepat & bersih.
- **Dual Mode**: berjalan 100% independen di Android, plus opsional **Gateway Connector** ke `muse-bridge`.

## Cara Build APK

1. **Otomatis lewat GitHub Actions (tanpa perlu install Android SDK di PC)**:
   - Push folder `muse-android` ke repository GitHub.
   - Workflow `.github/workflows/build-android.yml` otomatis menjalankan `gradle testDebugUnitTest` dan `gradle assembleDebug`, lalu menghasilkan artefak `MuseHub-Android-Debug-APK` (`app-debug.apk`).
2. **Lokal di PC (jika Android Studio / Android SDK sudah terpasang)**:
   - Buka `C:\Users\vortex\muse-android` di Android Studio, atau jalankan `gradle assembleDebug` setelah `ANDROID_HOME` terset.
