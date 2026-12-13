# Professional Photo Editor

Aplikasi pengedit foto Android bergaya **Dark Professional** (charcoal, panel abu gelap, aksen lime).
Ditulis dengan Kotlin dan Jetpack Compose, dengan pola **non-destructive editing**: foto asli tidak
pernah diubah, semua keputusan edit disimpan sebagai parameter terpisah.

- Package: `com.fatih.photoeditor`
- Android 8.0+ (API 26), compile SDK 35
- Build: Gradle Kotlin DSL, APK dibuat oleh GitHub Actions

## Status: Stage 5 (Professional Retouch)

Stage 1 sampai Stage 4 sudah dibuild, dipasang, dan dijalankan di perangkat oleh pengguna. Stage 5 (tab **Retus**)
sudah selesai dikodekan dan lolos semua pemeriksaan yang bisa dilakukan tanpa Android SDK (lihat bagian "Yang
diverifikasi dan yang belum"), tetapi **belum pernah dikompilasi dengan Gradle/AGP sungguhan** dan **belum pernah
dicoba pada wajah sungguhan atau di perangkat**. Run GitHub Actions pertama untuk kode Stage 5 adalah kompilasi
nyatanya yang pertama.

### Stage 5: Professional Retouch

Tab **Retus** (tab kelima) punya sepuluh alat, sesuai bagian F spesifikasi. Foto dilukis dengan satu jari; dua jari
untuk zoom dan geser (jari kedua membatalkan goresan yang baru dimulai). Ukuran kuas 0,5 sampai 10 persen dari sisi
panjang foto, kekuatan 5 sampai 100.

| Alat | Cara memakai | Cara kerjanya (apa adanya) |
|---|---|---|
| Haluskan kulit (skin smoothing) | gosok kulit | Guided filter berbasis kecerahan, hanya pada piksel berwarna kulit; tepi tajam (alis, rambut) terjaga |
| Jerawat (acne removal) | gosok pipi atau dahi | Mendeteksi bintik yang lebih merah dari kulit sekitarnya dan kecil, lalu mengisinya dengan rata-rata kulit di sekitarnya. Area merah yang luas dibiarkan |
| Noda (blemish removal) | ketuk atau gosok noda | Menyalin satu tambalan kulit bersih di dekatnya (dicari otomatis) dengan penyesuaian warna ke sekelilingnya |
| Kerutan (wrinkle reduction) | gosok garis halus | Hanya melembutkan garis gelap yang tipis pada kulit; tepi yang kuat dibiarkan |
| Gigi (teeth whitening) | gosok gigi | Hanya piksel kekuningan yang diputihkan; bibir (merah) dan kulit (oranye) tidak berubah |
| Mata (eye enhancement) | gosok mata | Menajamkan iris, mengangkat nada tengah, menambah warna iris, memutihkan bagian putih mata |
| Wajah (face retouch) | tombol "Cari wajah dan retus" | Mencari wajah dengan detektor bawaan Android, lalu di dalam elips tiap wajah: haluskan kulit, lembutkan kerutan, ratakan warna. Jerawat tidak dihapus (pakai alat Jerawat) |
| Clone | "Pilih sumber", ketuk, lalu gosok tujuan | Menyalin piksel apa adanya dari sumber |
| Healing | sama dengan Clone | Menyalin tekstur sumber; warna dan terang disesuaikan dengan sekitar tujuan agar tanpa sambungan |
| Hapus objek (object eraser) | gosok sampai seluruh objek tertutup | Menyalin latar di dekatnya (sumber dicari otomatis) dan menyesuaikan warnanya, seperti Healing |

**Non-destructive.** Satu goresan disimpan sebagai parameter: alat, titik (pecahan 0..1 dari foto tegak), radius
(pecahan sisi panjang), kekuatan, dan offset sumber. Tidak ada piksel yang disimpan dan foto asli tidak berubah.
Satu goresan adalah satu langkah undo, dan "Hapus semua retus" juga satu langkah undo. Batasnya 120 goresan dan
4000 titik per foto; di atas itu aplikasi menampilkan pesan, bukan error. Format sesi menjadi **v5**; sesi v1 sampai
v4 tetap terbaca.

**Urutan render.** Foto asli, retus (pada foto tegak, goresan satu per satu), orientasi (EXIF + pengguna), crop,
lalu pekerjaan piksel Stage 2 sampai 4. Karena retus dikerjakan pada foto tegak dan koordinatnya berupa pecahan,
memutar atau meng-crop sesudahnya tidak menggeser goresan, dan pratinjau serta export menghasilkan hasil yang setara
pada resolusi berbeda.

**Memori.** Satu goresan dipotong menjadi bagian-bagian kecil (area kerja sekitar 1,2 MP) sehingga tidak ada salinan
foto penuh tambahan. Pratinjau menyimpan satu salinan hasil retus; goresan baru hanya dilukis di atas salinan itu,
sedangkan undo, redo, dan reset membangun ulang dari foto asli. Export dengan retus memerlukan decode penuh yang bisa
ditulis (mutable); bila memori tidak cukup, jalur yang sudah ada menurunkan resolusi dan memberi tahu pengguna.
Retus Wajah dikerjakan per pita.

**Batasan yang perlu diketahui:**

- **Tidak ada AI.** Semua alat adalah algoritma klasik dengan parameter tetap. Hapus objek dan Noda menyalin satu
  tambalan dari foto itu sendiri; keduanya bukan pengisi generatif. Sumber otomatis bisa salah pilih, misalnya bila
  kuas sangat besar dan area bersih di foto sempit (terlihat pada uji: hasilnya menjadi bercak yang lebih gelap
  dan kebiruan). Kuas yang lebih kecil, atau Clone/Healing dengan sumber yang dipilih sendiri, mengatasinya.
- Tepi kuas memudar. Pada Hapus objek, bagian objek yang jatuh di tepi kuas bisa tersisa; gosok sampai seluruh
  objek tertutup oleh bagian tengah kuas.
- Pendeteksi wajah adalah `android.media.FaceDetector`: hanya wajah yang jelas dan kurang lebih menghadap depan, dan
  tidak punya pengaturan. Bila tidak menemukan wajah, aplikasi memberi tahu dan menyarankan alat Haluskan kulit.
- Alat Gigi dan Mata adalah heuristik warna yang dibatasi oleh kuas. Penapis kulit berbasis kromaticitas
  (YCbCr) dan bisa meleset pada pencahayaan atau warna kulit yang tidak biasa.
- Gambar kecil filter di tab Efek menampilkan foto tanpa retus.
- Pada gambar yang punya transparansi, piksel yang dikuas dibulatkan satu kali (alfa tidak premultiplied).

### Stage 4: Filters and Effects

Tab **Efek** (tab keempat) punya empat bagian: **Filter**, **Detail**, **Vignette**, **Grain**.

**Filter**: 26 filter dalam 11 kelompok sesuai daftar spesifikasi. Filter adalah *tampilan* (penyesuaian + grading +
efek) yang disimpan sebagai pilihan dan intensitas 0..100; tidak ada piksel foto yang diubah permanen.

| Kelompok | Filter |
|---|---|
| Cinematic | Sinematik, Teal Orange |
| Portrait | Potret, Potret Cerah |
| Vintage | Vintage, Film Pudar |
| Film | Film, Film Dingin |
| Black and White | Hitam Putih, Mono Kontras, Mono Lembut |
| Landscape | Lanskap, Lanskap Pekat |
| HDR | HDR, HDR Lembut |
| Warm | Hangat, Golden Hour |
| Cool | Dingin, Arktik |
| Matte | Matte, Matte Hangat |
| Professional presets | Bersih Pro, Cerah Ringan, Moody, Urban, Makanan |

Semua filter adalah rancangan parametrik sendiri (bukan preset berlisensi dari aplikasi lain) dan hanya memakai
LUT bawaan yang sudah ada.

**Efek** (slider, semuanya non-destruktif dan bisa dikombinasikan dengan filter):

| Efek | Rentang | Cara kerja |
|---|---|---|
| Clarity | -100..100 | Kontras lokal pada nada tengah, dihitung terhadap versi foto yang diburamkan pada grid kecil (maks. 192 sel di sisi panjang). Highlight dan bayangan murni nyaris tidak tersentuh |
| Texture | -100..100 | Kontras detail halus (radius kecil). Nilai negatif menghaluskan |
| Dehaze | -100..100 | Positif: estimasi kabut dengan *dark channel prior* dan cahaya atmosfer, lalu kabut dikurangi. Negatif: menambah selubung kabut |
| Sharpness | 0..100 | Penajaman tepi dengan ambang kecil agar noise halus tidak ikut diperkuat |
| Noise reduction | 0..100 | Filter sigma yang menjaga tepi (radius 1 px, 2 px untuk foto besar), dijalankan sebelum penyesuaian warna |
| Vignette | -100..100, plus Titik tengah dan Kelembutan (0..100) | Elips yang mengikuti bingkai hasil crop. Negatif menggelapkan tepi, positif menerangkannya |
| Grain | 0..100, plus Ukuran (0..100) | Noise nilai yang tetap (foto yang sama selalu memberi grain yang sama), lebih kuat di nada tengah. Ukuran mengikuti ukuran foto |

Urutan per piksel (dijaga sama untuk pratinjau, thumbnail filter, dan export):
**orientasi dan crop, noise reduction, penyesuaian (Stage 2), grading (Stage 3), filter, texture / sharpness /
clarity, dehaze, vignette, grain**.

Perilaku yang perlu diketahui:

- **Filter ada di atas edit Anda.** Slider Anda tidak berubah saat filter dipilih; filter ditambahkan sesudahnya.
  Efek bawaan filter (misalnya clarity pada HDR) dijumlahkan dengan efek Anda, dan slider tetap menampilkan nilai Anda.
- **Intensitas filter** 0..100. Memilih filter lain mempertahankan intensitas yang sedang dipakai, supaya filter bisa
  dibandingkan pada intensitas yang sama. Kartu **Tanpa filter** menghapus filter.
- **Gambar kecil filter** (128 px) menampilkan filter pada foto yang sudah diputar dan di-crop, **tanpa** edit Anda yang lain.
- **Satu gerakan = satu langkah undo**, termasuk menyeret intensitas filter. "Atur ulang bagian ini" mereset satu
  bagian (Detail, Vignette, atau Grain); Reset di bilah atas mereset semuanya, termasuk filter.
- **Efek ditempatkan relatif terhadap hasil crop.** Pratinjau menampilkan seluruh foto dan baru memutar/meng-crop saat
  digambar, jadi vignette dan grain dihitung memakai bingkai crop yang sama dengan yang akan dihasilkan export.
  Memutar atau meng-crop hanya memicu render ulang pratinjau bila ada efek yang aktif.
- **Pratinjau dan export** memakai satu `RenderSpec`. Efek yang membaca piksel tetangga (noise reduction, sharpness,
  texture) memakai radius yang mengikuti ukuran foto, jadi hasilnya mirip, tetapi pratinjau memakai salinan yang
  lebih kecil sehingga detail halus **tidak persis sama** dengan export penuh. Saat slider digeser, pratinjau memakai
  salinan 1024 px lalu menyusul kualitas penuh setelah jari diangkat.
- **Memori.** Foto diproses per pita baris, satu jalur per inti, tanpa salinan kedua seluruh foto.
  Clarity dan dehaze hanya menyimpan grid analisis kecil. Bila memori pratinjau habis, foto asli ditampilkan dengan
  banner; export tetap benar.
- Sesi edit disimpan dengan **codec v4** (efek dan filter ikut tersimpan); sesi v1, v2, dan v3 tetap terbaca.
  Id filter yang tidak dikenali (misalnya dari versi lain) diabaikan, bukan membuat aplikasi gagal.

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
   git commit -m "Stage 5"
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
  model/         EditState, Orientation, CropRect, AspectRatio, Adjustments, ColorGrading, Effects, FilterSelection, Retouch
  adjust/        ToneCurve, AdjustmentPipeline, CurveMath, ColorGradePipeline, PixelPipeline,
                 ImagePipeline (efek), Analysis, RenderSpec  (piksel ARGB murni, tanpa Android)
  filter/        FilterCatalog (26 filter), Look
  lut/           Lut3D, CubeParser (.cube 3D/1D), BuiltInLuts
  history/       History (undo/redo)
  geometry/      RenderGeometry, CropMath, ViewportMath, ColorWheelMath, FrameInfo, NormalizedGeometry
  retouch/       RetouchRenderer, PixelSurface, StrokeChunker, StrokeSimplifier, HealSourceFinder,
                 SkinTools, DetailTools, AcneTool, PatchTools   (retus; piksel ARGB murni, tanpa Android)
  editor/        EditorDocument + EditAction (reducer murni)
  export/        ExportSettings, MemoryPlanner, ExportFileName
  session/       EditSession + codec berversi (menulis v5, membaca v1 sampai v5)
app/
  data/          MediaRepository, EditSessionStore, MediaPermissions, LutStore
  engine/        PhotoDecoder, GeometryRenderer, DeviceMemory,
                 AdjustmentRenderer, EffectsRenderer, PreviewAdjuster,
                 FilterThumbnails, BitmapSurface, RetouchPreview,
                 FaceFinder                                     (Image Processing Engine)
  export/        ImageExporter                                  (Export Engine)
  ui/            Compose: theme, components, navigation, home, gallery, editor
```

Aturan yang dijaga:

- UI hanya mengirim `EditAction`; `EditorDocument.reduce` menghasilkan state baru. ViewModel tidak berisi logika edit.
- Geometri (rotasi, flip, crop) dihitung **satu kali** di `RenderGeometry` dan dipakai pratinjau dan export,
  sehingga hasil keduanya identik.
- Urutan render: foto asli, retus (pada foto tegak, Stage 5), orientasi (EXIF + pengguna), crop, lalu pekerjaan piksel: noise reduction, penyesuaian
  (Stage 2), color grading (Stage 3), filter, texture/sharpness/clarity, dehaze, vignette, grain (Stage 4).
  Pratinjau, thumbnail filter, dan export semuanya dibuat dari satu `RenderSpec.of(state)`, jadi memakai kode yang
  persis sama. Langkah yang hanya melihat satu piksel (warna) memberi hasil yang sama sebelum atau sesudah
  rotate/crop; efek yang bergantung posisi (vignette, grain) dan ukuran (radius) mendapat `FrameInfo` sehingga
  pratinjau dan export setara.
- Pemrosesan per pita memberi hasil yang **sama persis** dengan memproses seluruh gambar sekaligus, berapa pun ukuran
  pita dan jumlah inti. Ini diuji di domain dan pada `EffectsRenderer`.
- Kontrol yang sedang digeser disimpan sebagai *draft* di luar riwayat (`AdjustLive` / `GradeLive` / `EffectLive` /
  `FilterStrengthLive`); baru saat jari diangkat (`...Commit`) menjadi satu langkah undo. Aksi penyesuaian, grading,
  efek, filter, dan retus diabaikan saat mode crop.
- Retus bekerja lewat `PixelSurface` (membaca dan menulis persegi panjang), sehingga mesinnya ada di `:domain`
  tanpa Android dan diuji di JVM; di HP `BitmapSurface` membungkus bitmap.
- Stage berikutnya menambah parameter ke `EditState` dan langkah baru di pipeline, bukan mengganti arsitektur.
- Modul AI (Stage 8) belum ada; folder dan antarmukanya dibuat saat tahap itu dikerjakan.

## Yang diverifikasi dan yang belum

Diverifikasi di lingkungan pengembangan (Stage 5):

- **376 unit test `:domain`** dijalankan dan lolos (260 dari Stage 1-4, 116 baru di Stage 5), dikompilasi dengan
  `-Werror`. Yang baru mencakup: model retus dan validasinya; reducer (satu goresan satu langkah undo, di atas batas
  diabaikan, diabaikan saat crop); codec v5 dan pembacaan v4 serta data rusak; `NormalizedGeometry` untuk semua
  8 orientasi; tiap alat (hanya kulit yang dihaluskan, hanya gigi kuning yang diputihkan, bibir dan kulit tidak
  berubah, bintik jerawat hilang tetapi area merah yang luas tetap, clone menyalin persis, healing tanpa sambungan,
  hapus objek menutup objek); pemotongan goresan (`StrokeChunker`) dan penyederhanaan (`StrokeSimplifier`);
  pencarian sumber (`HealSourceFinder`: tidak memilih noda itu sendiri, tetap di dalam foto, menghindari tepi dan
  detail, selalu memberi offset yang sah dan jawaban yang sama setiap kali); hasil
  Wajah per pita sama dengan tanpa pita (selisih paling banyak 1 tingkat); dan **kesetaraan resolusi**: foto yang
  sama pada 1000x750 dan 2000x1500 memberi hasil yang setara untuk tiap alat.
- Uji mutasi pada tes kesetaraan resolusi: bila radius penghalusan dipaksa menjadi 2 piksel, tes gagal; bila dipaksa
  menjadi 6 piksel (sekitar 1,5 kali dari seharusnya), tes **tidak** gagal. Jadi tes ini menangkap ketergantungan
  ukuran yang besar, bukan selisih sekitar 20 persen pada radius.
- Seluruh kode `:app` dan test instrumented (134 test, 33 baru di Stage 5) lolos type-check Kotlin 2.0.21, tetapi
  terhadap **stub** API Android/Compose yang ditulis tangan, bukan library asli. Kesalahan nama dan tipe
  terdeteksi; ketidakcocokan dengan API asli yang tidak ada di stub tidak. Referensi `R.string` dan `R.drawable`
  dicek terhadap berkas resource (223 string, semuanya dipakai, tidak ada yang hilang).
- Premis tes `RetouchPreviewTest` (goresan mengubah salinan dan bukan aslinya, sudut jauh tidak berubah, menambah
  goresan sama dengan membangun ulang dari awal) diperiksa pada mesin yang sama di JVM dengan permukaan array.
- Kecepatan di JVM desktop (2 inti, satu thread; retus memang satu thread), foto 3,1 MP (2048x1536), satu goresan:

  | Alat | Waktu |
  |---|---|
  | Haluskan kulit, kuas 5 persen / 10 persen | 148 ms / 364 ms |
  | Jerawat, kuas 4 persen | 114 ms |
  | Noda, kuas 2 persen | 53 ms |
  | Kerutan, kuas 3 persen | 24 ms |
  | Gigi, Mata, kuas 2 persen | 19 ms |
  | Wajah (satu wajah besar) | 556 ms |
  | Clone, Healing, Hapus objek, kuas 3 persen | 34 sampai 36 ms |
  | Hapus objek, kuas 10 persen | 212 ms |

  Di HP angkanya akan lebih besar; **kecepatan di HP sungguhan tidak diukur**. Pratinjau bekerja pada gambar yang
  lebih kecil dari ini.
- Pemeriksaan visual kesepuluh alat pada potret sintetis (kulit berbintik, jerawat, noda coklat, kerutan, gigi
  kuning, mata, objek hijau di latar). Hasil: jerawat dan noda hilang tanpa sambungan yang terlihat, gigi memutih
  sementara bibir tetap, kerutan memudar tetapi masih terlihat, kulit menjadi lebih halus, objek hijau hilang bila
  seluruhnya tertutup kuas. Gambarnya ada di `docs/stage5/` (termasuk `retouch-limits.png` untuk dua batasan Hapus objek). Dua catatan dari pemeriksaan itu sudah masuk ke
  batasan di atas dan ke teks petunjuk di aplikasi (kuas yang tidak menutup seluruh objek, dan kuas yang terlalu
  besar di area bersih yang sempit). Alat Mata juga sedikit memperkuat butiran kulit di sekitarnya.

**Belum diverifikasi:**

- Build Gradle/AGP sungguhan untuk Stage 5. Lingkungan pengembangan tidak punya akses ke Maven dan Android SDK, jadi
  run GitHub Actions adalah kompilasi nyata pertama. Bila ada error, kirim log-nya.
- Semua test instrumented (termasuk 33 yang baru) belum dijalankan. Gestur kuas pada `RetouchCanvas`, tampilan tab
  Retus di layar sungguhan (tab kelima di layar sempit dan lanskap digulir ke samping), dan kuas sambil zoom hanya
  terbukti oleh type-check dan penalaran, bukan oleh penggunaan.
- **Kualitas retus pada wajah dan foto sungguhan.** Semua pemeriksaan memakai gambar sintetis. Penilaian apakah hasilnya
  wajar, terlalu halus, atau meleset pada kulit nyata, rambut, janggut, atau cahaya yang tidak biasa belum ada.
  Setara aplikasi komersial **tidak** diklaim.
- `android.media.FaceDetector` pada perangkat sungguhan (apakah menemukan wajah, dan seberapa akurat elipsnya).
- Perilaku memori pada foto sangat besar dengan banyak goresan di HP RAM kecil.

Diverifikasi sebelumnya (Stage 1 sampai 4; pengguna sudah memasang dan menjalankannya di perangkat):

- Stage 4: 83 unit test `:domain` untuk efek dan filter (katalog 26 filter, `ImagePipeline` per pita sama persis dengan
  satu gambar, draft/commit/undo, codec v4). `EffectsRenderer` dijalankan di JVM dengan `Bitmap` tiruan pada 1, 2, 3, 4,
  dan 8 inti: hasil sama persis dengan memproses seluruh gambar pada 9 ukuran gambar dan 4 jenis pipeline.
- Uji kecepatan efek di JVM desktop (satu thread, 3,1 MP): tanpa efek 27 ms; noise reduction 209 ms; sharpness 140 ms;
  texture 154 ms; clarity 193 ms; dehaze 208 ms; vignette 97 ms; grain 210 ms; semua efek sekaligus sekitar 820 ms.
  Filter termurah (Matte) sekitar 174 ms dan termahal (Bersih Pro) sekitar 910 ms.
- Pemeriksaan visual semua filter dan efek pada gambar uji sintetis: tidak ada yang rusak. Sharpness 100 dan filter
  Lanskap Pekat memberi halo tipis di tepi yang sangat tajam, dan efek yang kuat seperti Dehaze -80 atau Vignette -80
  memang tampak ekstrem.
- Noise reduction hanya ringan dan dehaze memakai estimasi sederhana; kesetaraan dengan aplikasi komersial tidak
  diklaim. Pratinjau dan export bisa sedikit berbeda pada detail halus (sharpness, texture, grain) karena pratinjau
  memakai salinan yang lebih kecil.

## Roadmap

| Stage | Isi |
|---|---|
| 1 | Core Photo Editor (selesai, build terbukti berhasil) |
| 2 | Professional Adjustments: exposure, brightness, contrast, highlights, shadows, whites, blacks, saturation, vibrance, temperature, tint, live preview (selesai, dipasang dan dijalankan pengguna) |
| 3 | Advanced Color Grading: HSL, RGB curves, color wheels, color balance, LUT (selesai, dipasang dan dijalankan pengguna) |
| 4 | Filters and Effects: 26 filter, clarity, texture, dehaze, sharpness, noise reduction, vignette, grain (selesai, dipasang dan dijalankan pengguna) |
| 5 | Professional Retouch: sepuluh alat retus (kode selesai, menunggu build) |
| 6 | Layers and Masking |
| 7 | Design Tools |
| 8 | AI Photo Editor (hybrid offline/online, API dapat dikonfigurasi, tanpa API key di APK) |
| 9 | Advanced Export and Optimization (WebP, resolusi kustom, dan lainnya) |

Stage berikutnya baru dikerjakan setelah stage sebelumnya terbukti berhasil di-build dan dicoba. Stage 6 belum dimulai.

## Ikon

Sumber ikon ada di `design/icon/` (SVG, PNG 512 px, dan pratinjau). Ikon adaptive (termasuk versi
monokrom untuk Android 13+) ada di `app/src/main/res/`.
