# Professional Photo Editor

Aplikasi pengedit foto Android bergaya **Dark Professional** (charcoal, panel abu gelap, aksen lime).
Ditulis dengan Kotlin dan Jetpack Compose, dengan pola **non-destructive editing**: foto asli tidak
pernah diubah, semua keputusan edit disimpan sebagai parameter terpisah.

- Package: `com.fatih.photoeditor`
- Android 8.0+ (API 26), compile SDK 35
- Build: Gradle Kotlin DSL, APK dibuat oleh GitHub Actions

## Status: Stage 3 (Advanced Color Grading)

Stage 1 (Core Photo Editor) sudah terbukti berhasil di-build. Stage 2 (tab **Sesuaikan**) dan Stage 3 (tab **Warna**)
sudah selesai dikodekan dan lolos pemeriksaan yang bisa dilakukan tanpa Android SDK (lihat bagian "Yang diverifikasi
dan yang belum"), tetapi **belum pernah dikompilasi dengan Gradle/AGP sungguhan**. Run GitHub Actions pertama untuk
kode Stage 2 dan 3 adalah kompilasi nyata pertamanya.

### Stage 3: Advanced Color Grading

Tab **Warna** punya lima bagian:

| Bagian | Isi | Cara kerja |
|---|---|---|
| HSL | 8 pita warna (merah, jingga, kuning, hijau, aqua, biru, ungu, magenta) x Hue / Saturation / Luminance, -100..100 | Pita saling berpadu halus (smoothstep), bukan potongan tajam. Hue maks. +-30 derajat. Piksel hampir abu-abu tidak digeser hue/kecerahannya karena hue-nya tidak stabil |
| Kurva (RGB Curves) | Kurva master (RGB), merah, hijau, biru. Titik bebas ditambah, digeser, dihapus | Kurva monoton kubik (Fritsch-Carlson), tabel 256 nilai; kurva per kanal dirantai dengan kurva master. Maks. 12 titik, jarak minimal antar titik dijaga |
| Roda (Color Wheels) | 4 roda: Bayangan, Tengah, Sorotan, Global. Tiap roda: hue, saturasi, luminance | Roda menggeser warna sesuai bobot nada piksel; hue 0 di timur dan membesar searah jarum jam |
| Balance (Color Balance) | Cyan-Merah, Magenta-Hijau, Kuning-Biru untuk bayangan / tengah / sorotan, plus sakelar "Jaga kecerahan" | Dorongan warna berbobot nada; bila "Jaga kecerahan" aktif, kecerahan tiap piksel dipertahankan |
| LUT | 6 tampilan bawaan (Sinematik, Film hangat, Matte dingin, Pudar, Tajam, Hitam putih) dan impor file `.cube` 3D atau 1D | Interpolasi trilinear. Intensitas 0..100. Impor disalin ke penyimpanan privat aplikasi dan dikenali lewat hash isi |

Urutan per piksel: **kurva, HSL, balance, roda, LUT** (LUT terakhir agar berfungsi sebagai "tampilan" di atas hasil
grading). Seluruh perhitungan memakai nilai ber-gamma (sama dengan yang dilihat di layar). Alpha tidak pernah disentuh.

Pemetaan ke daftar fitur "Advanced Color Grading" pada spesifikasi:

| Di spesifikasi | Di aplikasi |
|---|---|
| HSL, RGB Curves, Color Wheels, Color Balance, LUT (daftar Stage 3) | Kelima bagian di atas |
| Tone Curve | Kurva master (RGB) |
| Split Toning | Roda Bayangan dan Sorotan |
| Color Temperature | Slider Temperature di tab Sesuaikan (Stage 2) |
| LUT Import | Tombol **Impor .cube** |
| Selective Color | **Tidak** diklaim sebagai fitur tersendiri; paling dekat adalah HSL per pita warna |

Perilaku yang perlu diketahui:

- **Satu gerakan = satu langkah undo**, termasuk menyeret titik kurva, memilih warna di roda, atau menggeser slider.
  Tombol "Atur ulang bagian ini" mereset satu bagian saja (satu langkah undo); Reset di bilah atas mereset semuanya.
- **Kurva** hanya bisa diedit dengan gestur: sentuh garis untuk membuat titik lalu seret; sentuh titik untuk
  menggesernya; ketuk dua kali pada titik dalam untuk menghapusnya. Sentuhan di area kosong tidak diambil alih, jadi
  panel tetap bisa di-scroll. Titik ujung hanya bergerak naik-turun.
- **LUT hilang.** Bila file LUT yang dipakai sebuah edit sudah dihapus, tahap LUT dilewati di pratinjau dan export,
  dan banner "LUT pada edit ini tidak ditemukan" muncul. Menghapus LUT impor dari satu foto **tidak** membersihkan
  referensinya di sesi foto lain; foto itu akan menampilkan banner yang sama.
- **File `.cube`.** Maks. 24 MB. Pesan kesalahan umumnya menyebut nomor baris yang bermasalah. Impor file yang sama dua kali
  memakai satu salinan. LUT yang baru diimpor langsung dipakai.
- Sesi edit disimpan dengan **codec v3**; sesi Stage 1 (v1) dan Stage 2 (v2) tetap terbaca.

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
   git commit -m "Stage 3"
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
  model/         EditState, Orientation, CropRect, AspectRatio, Adjustments, ColorGrading
  adjust/        ToneCurve, AdjustmentPipeline, CurveMath, ColorGradePipeline, PixelPipeline
                 (piksel ARGB murni, tanpa Android)
  lut/           Lut3D, CubeParser (.cube 3D/1D), BuiltInLuts
  history/       History (undo/redo)
  geometry/      RenderGeometry, CropMath, ViewportMath, ColorWheelMath
  editor/        EditorDocument + EditAction (reducer murni)
  export/        ExportSettings, MemoryPlanner, ExportFileName
  session/       EditSession + codec berversi (menulis v3, membaca v1, v2, v3)
app/
  data/          MediaRepository, EditSessionStore, MediaPermissions, LutStore
  engine/        PhotoDecoder, GeometryRenderer, DeviceMemory,
                 AdjustmentRenderer, PreviewAdjuster            (Image Processing Engine)
  export/        ImageExporter                                  (Export Engine)
  ui/            Compose: theme, components, navigation, home, gallery, editor
```

Aturan yang dijaga:

- UI hanya mengirim `EditAction`; `EditorDocument.reduce` menghasilkan state baru. ViewModel tidak berisi logika edit.
- Geometri (rotasi, flip, crop) dihitung **satu kali** di `RenderGeometry` dan dipakai pratinjau dan export,
  sehingga hasil keduanya identik.
- Urutan render: foto asli, orientasi (EXIF + pengguna), crop, penyesuaian (Stage 2), color grading (Stage 3).
  Keduanya bekerja per piksel lewat satu `PixelPipeline`, jadi hasilnya sama sebelum atau sesudah rotate/crop dan
  pratinjau serta export memakai kode yang persis sama.
- Kontrol yang sedang digeser disimpan sebagai *draft* di luar riwayat (`AdjustLive` / `GradeLive`); baru saat jari
  diangkat (`AdjustCommit` / `GradeCommit`) menjadi satu langkah undo. Aksi grading diabaikan saat mode crop.
- Stage berikutnya menambah parameter ke `EditState` dan langkah baru di pipeline, bukan mengganti arsitektur.
- Modul AI (Stage 8) belum ada; folder dan antarmukanya dibuat saat tahap itu dikerjakan.

## Yang diverifikasi dan yang belum

Diverifikasi di lingkungan pengembangan:

- **177 unit test `:domain`** dijalankan dan lolos: 43 dari Stage 1, 43 dari Stage 2, dan 91 baru dari Stage 3
  (model grading, kurva monoton tidak pernah terbalik pada kombinasi acak, tiap tahap `ColorGradePipeline`, parser
  `.cube` 3D/1D beserta pesan galat, LUT bawaan, draft/commit/undo grading, roda warna, codec v3 beserta
  pembacaan v1 dan v2).
- Seluruh kode `:app` dan test instrumented (66 test) lolos type-check Kotlin 2.0.21, tetapi terhadap **stub** API
  Android/Compose yang ditulis tangan, bukan library asli. Artinya kesalahan nama/tipe terdeteksi, tetapi
  ketidakcocokan dengan API asli yang tidak ada di stub tidak. Nama `R.string` dan `R.drawable` dicek terhadap
  berkas resource sungguhan.
- Uji kecepatan di JVM desktop (satu thread, 3,1 MP, data acak): penyesuaian 11 slider sekitar 150 ms; tiap bagian
  grading 12-135 ms; **semua penyesuaian + semua grading + LUT sekaligus sekitar 460 ms**. Pratinjau live memakai
  salinan 1024 px (sekitar 0,8 MP) dan pita baris paralel, jadi angka per bingkai jauh lebih kecil, tetapi
  HP sungguhan tidak diukur.
  Benchmark ini menemukan satu masalah nyata: operator sisa float (`%`) per piksel di tahap HSL membuatnya sekitar
  7 kali lebih lambat; sudah diganti dengan hitungan yang hasilnya identik.

**Belum diverifikasi:**

- Build Gradle/AGP sungguhan untuk Stage 2 dan Stage 3. Lingkungan pengembangan tidak punya akses ke Maven dan
  Android SDK, jadi run GitHub Actions adalah kompilasi nyata pertama. Bila ada error, kirim log-nya; itu hal yang
  normal pada proyek sebesar ini.
- Semua test instrumented (Stage 1, 2, dan 3) belum pernah dijalankan.
- Gestur kurva dan roda warna, kelancaran slider, kecepatan di HP, dan tampilan di layar sungguhan.
- Pemilih file `.cube` (dialog sistem) dan impor dari penyedia konten sungguhan. Test `LutStoreTest` memakai URI
  `file://`.

## Roadmap

| Stage | Isi |
|---|---|
| 1 | Core Photo Editor (selesai, build terbukti berhasil) |
| 2 | Professional Adjustments: exposure, brightness, contrast, highlights, shadows, whites, blacks, saturation, vibrance, temperature, tint, live preview (kode selesai, menunggu build) |
| 3 | Advanced Color Grading: HSL, RGB curves, color wheels, color balance, LUT (kode selesai, menunggu build) |
| 4 | Filters and Effects |
| 5 | Professional Retouch |
| 6 | Layers and Masking |
| 7 | Design Tools |
| 8 | AI Photo Editor (hybrid offline/online, API dapat dikonfigurasi, tanpa API key di APK) |
| 9 | Advanced Export and Optimization (WebP, resolusi kustom, dan lainnya) |

Stage berikutnya baru dikerjakan setelah stage sebelumnya terbukti berhasil di-build dan dicoba. Stage 4 belum dimulai.

## Ikon

Sumber ikon ada di `design/icon/` (SVG, PNG 512 px, dan pratinjau). Ikon adaptive (termasuk versi
monokrom untuk Android 13+) ada di `app/src/main/res/`.
