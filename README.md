# Timestamp Camera
Pembuat : Jany Loji - RSUD Kwaingga

## Cara mendapatkan APK

### A. Android Studio
1. Install Android Studio (versi terbaru), lalu `File > Open` folder ini dan tunggu Gradle Sync selesai.
2. `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
3. APK ada di `app/build/outputs/apk/debug/app-debug.apk`. Kirim ke HP lalu instal
   (aktifkan "Instal dari sumber tidak dikenal").

### B. Tanpa install apa pun (GitHub Actions)
1. Buat repository baru di github.com, upload seluruh isi folder ini (termasuk folder `.github`).
2. Tab **Actions > Build APK > Run workflow**.
3. Setelah selesai (sekitar 5 menit), unduh artifact **TimestampCamera-APK** (berisi app-debug.apk).

Catatan: mini-map memakai OpenStreetMap sehingga butuh internet saat memotret
(tanpa internet foto tetap tersimpan dengan kotak "Peta tidak tersedia").
Target SDK 35 (Android 15), minimum Android 8.0.
