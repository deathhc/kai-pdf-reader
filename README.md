# Kai PDF Reader (Android)

Aplikasi Android **PDF Reader & Editor** modern berbasis **Kotlin + Jetpack Compose (Material 3)** yang berjalan 100% offline dengan logo buku digital.

## Fitur Utama

- **PDF Reader Cepat & Nyaman**
  - Buka file PDF dari penyimpanan perangkat atau langsung dari WhatsApp / File Manager.
  - Riwayat dokumen terbaru (ingat halaman terakhir dibaca & daftar bookmark).
  - Pinch-to-zoom, double-tap zoom, slider lompat halaman, mode layar penuh, serta tema **Terang / Gelap**.
  - 3 mode baca: **Normal**, **Malam (Dark Invert)**, dan **Sepia**.
  - **Cari teks** di seluruh halaman dokumen PDF.
- **PDF Editor & Anotasi (Tersimpan Permanen ke File PDF)**
  - **Pena** (coret/gambar bebas dengan pilihan warna & ketebalan) dan **Stabilo (Highlighter)** transparan.
  - **Tambah Teks / Catatan** di posisi mana pun pada halaman.
  - **Tanda Tangan (Signature Pad)**: gambar tanda tangan sekali, simpan otomatis, lalu tempel ke dokumen kapan saja.
  - **Hapus (Eraser)**, **Undo / Redo**, **Save As**, dan **Bagikan (Share)** langsung.
- **Alat PDF & Kelola Halaman**
  - **Kelola Halaman**: putar halaman (90°), ubah urutan halaman, hapus halaman, tambah halaman kosong, dan sisipkan foto sebagai halaman baru.
  - **Gabung PDF (Merge)**: gabungkan 2+ file PDF menjadi satu.
  - **Foto ke PDF**: konversi foto galeri menjadi dokumen PDF.
  - **Pisah / Ekstrak Halaman**: ekstrak halaman tertentu (mis. `1-3, 5`) menjadi PDF baru.
  - **PDF Baru (Kosong)**: buat dokumen catatan PDF kosong dari awal.

## Auto-Update via GitHub Releases

Aplikasi sudah terhubung otomatis ke endpoint GitHub Releases (dengan *fallback* otomatis ke `update.json` bila API terkena rate-limit):
`https://api.github.com/repos/deathhc/kai-pdf-reader/releases/latest`

### Cara Build & Rilis Versi Baru
1. Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts` serta perbarui `update.json`.
2. Build APK rilis:
   ```powershell
   gradle assembleRelease
   ```
   *(Output APK berada di `app/build/outputs/apk/release/app-release.apk`)*
3. Buka GitHub repo `deathhc/kai-pdf-reader` -> menu **Releases** -> **Draft a new release**.
4. Isi Tag versi (contoh `v1.0.1`), tulis changelog, lalu upload file `Kai-PDF-Reader-v1.0.1.apk` di bagian **Attach binaries** dan klik **Publish release**.
5. Pengguna yang membuka **Kai PDF Reader** akan otomatis mendapat notifikasi pembaruan dan bisa langsung **Unduh & Instal** dari dalam aplikasi.
