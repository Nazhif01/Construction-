# Kamera Konstruksi (Android 11+)

Buka aplikasi untuk memilih salah satu mode kamera:\n- Kamera bawaan HP: mempertahankan fitur kamera asli, termasuk watermark Xiaomi.\n- Kamera dalam aplikasi (CameraX): foto diberi timestamp permanen pada bagian kiri bawah, dengan format dd/MM/yyyy HH:mm:ss.

Ambil foto/video. Saat ada media baru, Kamera Konstruksi akan menampilkan notifikasi. Ketuk notifikasi untuk memilih album tujuan. Setelah menyetujui dialog sistem, file dipindahkan ke:
- Foto: Pictures/Konstruksi/<album>/
- Video: Movies/Konstruksi/<album>/

## Build APK melalui GitHub Actions
1. Buka tab Actions pada repository.
2. Tunggu workflow "Build APK" selesai.
3. Unduh artifact "KameraKonstruksi-APK".
4. Ekstrak ZIP dan instal app-debug.apk di HP.

Minimum Android 11 (API 30).