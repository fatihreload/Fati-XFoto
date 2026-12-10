# Professional Photo Editor

Aplikasi pengedit foto Android bergaya **Dark Professional** (charcoal, panel abu gelap, aksen lime).
Ditulis dengan Kotlin dan Jetpack Compose, dengan pola **non-destructive editing**: foto asli tidak
pernah diubah, semua keputusan edit disimpan sebagai parameter terpisah.

- Package: `com.fatih.photoeditor`
- Android 8.0+ (API 26), compile SDK 35
- Build: Gradle Kotlin DSL, APK dibuat oleh GitHub Actions

## Status: Stage 2 (Professional Adjustments)

Stage 1 (Core Photo Editor) sudah terbukti berhasil di-build. Stage 2 menambah tab **Sesuaikan** di editor.

### Stage 2: Penyesuaian foto

| Slider | Rentang | Cara kerja |
|---|---|---|
| Exposure | -100..100 (= -2..+2 EV, tampil dalam EV) | Pengali pada cahaya linear |
| Brightness | -100..100 | Kurva halus yang mengangkat/menurunkan tengah tonal, hitam dan putih murni tetap |
| Contrast | -100..100 | Kurva S di sekitar abu-abu tengah |
| Highlights | -100..100 | Hanya memengaruhi area terang |
| Shadows | -100..100 | Hanya memengaruhi area gelap |
| Whites / Blacks | -100..100 | Menggeser titik putih / titik hitam |
| Saturation | -100..100 | Semua warna sama rata; -100 = hitam putih |
| Vibrance | -100..100 | Warna yang kurang jenuh dipengaruhi lebih kuat, warna pekat dijaga |
| Temperature / Tint | -100..100 | Hangat-dingin dan hijau-magenta, kecerahan netral dijaga |

- **Live preview.** Saat slider digeser, yang diproses adalah salinan pratinjau berukuran maks. 1024 px (cepat di HP
  mana pun). Begitu jari diangkat, pratinjau penuh dirender ulang. Render yang usang dibatalkan otomatis.
- **Satu geseran = satu langkah undo.** Reset satu slider (ketuk angkanya) dan **Atur ulang semua** juga satu langkah.
- **Non-destructive.** 11 nilai disimpan di `EditState.adjustments`, terpisah dari foto, ikut tersimpan di
  "Lanjutkan mengedit" (format lama tetap terbaca).
- **Export** menerapkan penyesuaian pada hasil resolusi penuh setelah rotate/crop, dengan langkah "Menyesuaikan"
  di indikator progres. Hasil export dan pratinjau memakai mesin piksel yang sama.
- Slider ditampilkan satu per satu di mode portrait dan sebagai daftar lengkap di mode landscape.

### Stage 1: Core Photo Editor

| Fitur | Keterangan |
|---|---|
| Home | Buka foto, jelajahi galeri, daftar "Lanjutkan mengedit" |
| Import foto | Android Photo Picker (tanpa izin), JPEG / PNG / WebP |
| Gallery | Foto terbaru, album, pratinjau layar penuh. Mendukung akses "foto terpilih" Android 14 |
| Preview | Area foto besar, zoom cubit, geser, ketuk dua kali untuk zoom |
| Crop | Bebas, Asli, 1:1, 4:5, 3:4, 4:3, 2:3, 3:2, 9:16, 16:9 dengan bingkai yang bisa diseret |
| Rotate / Flip | Putar kiri-kanan, flip horizontal dan vertikal |
| Undo / Redo / Reset | Riwayat 100 langkah, Reset juga bisa di-undo |
| Export | JPEG (kualitas 50-100) dan PNG, disimpan sebagai file baru di `Pictures/ProfessionalPhotoEditor` |

Hal-hal yang sengaja dikerjakan dengan serius:

- **Foto asli aman.** Export selalu membuat file baru, dan file asli hanya dibaca.
- **Hemat memori.** Layar editor hanya memegang satu bitmap pratinjau (maks. 2048 px, 1600 px di HP RAM kecil).
  Rotate, flip, dan crop di pratinjau memakai matriks gambar, tanpa bitmap baru. Penyesuaian memakai sepasang
  bitmap yang dipakai ulang (tidak mengalokasikan bitmap baru tiap geseran), dan bila memori tidak cukup pratinjau
  kembali ke foto asli dengan pesan, sementara export tetap benar.
- **Export dari file asli.** Hasil dirender dari resolusi penuh. Bila memori tidak cukup, resolusi diturunkan
  otomatis dan pengguna diberi tahu.
- **Rotasi EXIF** dari kamera dihitung bersama rotasi pengguna menjadi satu transformasi.
- **Edit bisa dilanjutkan.** Parameter edit disimpan terpisah, jadi foto di "Lanjutkan mengedit" bisa dibuka lagi.

## Cara menjalankan build di GitHub

1. Buat repository baru di GitHub.
2. Unggah **seluruh isi folder ini**, termasuk folder tersembunyi `.github`.
   Cara paling aman adalah lewat git:
   ```bash
   git init
   git add .
   git commit -m "Stage 2"
   git branch -M main
   git remote add origin https://github.com/<akun-anda>/<nama-repo>.git
   git push -u origin main
   ```
   Jika mengunggah lewat halaman web GitHub, pastikan `.github/workflows/android.yml` ikut terunggah.
3. Buka tab **Actions**, pilih run terbaru **Android CI**.
4. Setelah selesai, unduh APK di bagian **Artifacts** (`ProfessionalPhotoEditor-debug-apk`).
5. Pasang APK di HP (izinkan "instal dari sumber tidak dikenal").

Jika build gagal, ringkasan error tampil di halaman run (bagian Summary) dan log lengkap ada di artifact
`build-reports`. Kirim teks error itu agar bisa diperbaiki.

APK debug memakai kunci debug bersama (`keystore/debug.keystore`) sehingga APK dari run berbeda bisa saling
menimpa saat dipasang. Kunci itu publik, jadi **jangan dipakai untuk rilis**.

### Test

- `Android CI` menjalankan unit test modul `:domain`, `:app:testDebugUnitTest`, lalu `assembleDebug` dan
  `build` penuh (termasuk lint, laporannya ada di artifact `build-reports`).
- `Android device tests` dijalankan manual (Actions, lalu Run workflow). Isinya test yang butuh Android asli:
  piksel bitmap, rotasi EXIF, dan UI editor di emulator.

Di komputer sendiri: `./gradlew :domain:test` (tanpa Android SDK) atau `./gradlew build`.

## Arsitektur

```
domain/        Kotlin murni, tanpa Android. Logika yang diuji paling ketat.
  model/         EditState, Orientation, CropRect, AspectRatio, Adjustments
  adjust/        ToneCurve, AdjustmentPipeline (piksel ARGB murni, tanpa Android)
  history/       History (undo/redo)
  geometry/      RenderGeometry, CropMath, ViewportMath
  editor/        EditorDocument + EditAction (reducer murni)
  export/        ExportSettings, MemoryPlanner, ExportFileName
  session/       EditSession + codec berversi (v1 dan v2)
app/
  data/          MediaRepository, EditSessionStore, MediaPermissions
  engine/        PhotoDecoder, GeometryRenderer, DeviceMemory,
                 AdjustmentRenderer, PreviewAdjuster            (Image Processing Engine)
  export/        ImageExporter                                  (Export Engine)
  ui/            Compose: theme, components, navigation, home, gallery, editor
```

Aturan yang dijaga:

- UI hanya mengirim `EditAction`; `EditorDocument.reduce` menghasilkan state baru. ViewModel tidak berisi logika edit.
- Geometri (rotasi, flip, crop) dihitung **satu kali** di `RenderGeometry` dan dipakai pratinjau dan export,
  sehingga hasil keduanya identik.
- Urutan render: foto asli, orientasi (EXIF + pengguna), crop, penyesuaian. Penyesuaian bekerja per piksel,
  jadi hasilnya sama sebelum atau sesudah rotate/crop.
- Slider yang sedang digeser disimpan sebagai *draft* (`AdjustLive`) di luar riwayat; baru saat jari diangkat
  (`AdjustCommit`) menjadi satu langkah undo.
- Stage berikutnya menambah parameter ke `EditState` dan langkah baru di pipeline, bukan mengganti arsitektur.
- Modul AI (Stage 8) belum ada; folder dan antarmukanya dibuat saat tahap itu dikerjakan.

## Yang diverifikasi dan yang belum

Diverifikasi di lingkungan pengembangan:

- 86 unit test `:domain` dijalankan dan lolos: 43 dari Stage 1 (geometri 8 orientasi, undo/redo, crop drag acak,
  zoom/pan, perencanaan memori, codec) dan 43 baru dari Stage 2 (11 slider, kurva tonal tidak pernah
  terbalik pada 3000 kombinasi acak, pipeline piksel, draft/commit/undo, codec v2 beserta pembacaan v1).
- Seluruh kode `:app` dan test instrumented lolos type-check Kotlin 2.0.21, tetapi terhadap stub API
  Android/Compose, bukan library asli. Nama `R.string` dan `R.drawable` dicek terhadap berkas resource sungguhan.
- Uji kecepatan di JVM: pipeline 11 slider memproses 3,1 MP dalam sekitar 200 ms pada satu thread (itulah alasan
  pratinjau live memakai salinan 1024 px dan pita baris paralel).

**Belum diverifikasi:** build Gradle/AGP sungguhan untuk Stage 2, test instrumented (belum pernah dijalankan,
baik Stage 1 maupun Stage 2), kelancaran slider, dan tampilan di perangkat. Lingkungan
pengembangan tidak punya akses ke Maven dan Android SDK, jadi run GitHub Actions untuk Stage 2 adalah
kompilasi nyata pertama untuk kode barunya. Bila ada error, kirim log-nya; itu hal yang normal pada proyek sebesar ini.

## Roadmap

| Stage | Isi |
|---|---|
| 1 | Core Photo Editor (selesai, build terbukti berhasil) |
| 2 | Professional Adjustments: exposure, brightness, contrast, highlights, shadows, whites, blacks, saturation, vibrance, temperature, tint, live preview (kode selesai, menunggu build) |
| 3 | Advanced Color Grading (HSL, RGB curves, color wheels, color balance, LUT) |
| 4 | Filters and Effects |
| 5 | Professional Retouch |
| 6 | Layers and Masking |
| 7 | Design Tools |
| 8 | AI Photo Editor (hybrid offline/online, API dapat dikonfigurasi, tanpa API key di APK) |
| 9 | Advanced Export and Optimization (WebP, resolusi kustom, dan lainnya) |

Stage berikutnya baru dikerjakan setelah stage sebelumnya terbukti berhasil di-build dan dicoba.

## Ikon

Sumber ikon ada di `design/icon/` (SVG, PNG 512 px, dan pratinjau). Ikon adaptive (termasuk versi
monokrom untuk Android 13+) ada di `app/src/main/res/`.
