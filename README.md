# Construction- / Kamera Konstruksi

Repository ini memuat aplikasi Android **Kamera Konstruksi**.

## Fitur prototipe saat ini
- Membuka aplikasi kamera bawaan HP melalui Android camera intent.
- Setelah foto atau video selesai diambil, aplikasi menampilkan pilihan album.
- Menyimpan hasil ke penyimpanan publik melalui MediaStore agar dapat diakses dari Galeri dan File Manager.
- Mengingat album terakhir digunakan.
- Menyediakan GitHub Actions untuk membangun APK debug.

## Struktur penyimpanan saat ini
- Foto: `Pictures/Konstruksi/<album>/`
- Video: `Movies/Konstruksi/<album>/`

## Build APK
1. Buka tab **Actions** di GitHub.
2. Pilih workflow **Build APK**.
3. Jalankan workflow atau tunggu workflow berjalan setelah push.
4. Setelah berhasil, unduh artifact **KameraKonstruksi-APK**.
5. Ekstrak ZIP artifact untuk mendapatkan `app-debug.apk`.

## Persyaratan
- Android 10 (API 29) atau lebih baru.
- JDK 17 untuk build.

## Catatan pengembangan
Versi yang diunggah adalah prototipe awal dari paket Claude. Pengelolaan folder bertingkat (misalnya Proyek VB/Pekerjaan), layar untuk membuat dan mengelola struktur folder, serta fitur memindahkan foto yang sudah tersimpan belum diimplementasikan. Fitur tersebut perlu dikembangkan pada iterasi berikutnya.
