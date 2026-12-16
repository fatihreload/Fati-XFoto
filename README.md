# Fati-X Foto

Aplikasi pengedit foto Android bergaya **Dark Professional** (charcoal, panel abu gelap, aksen lime).
Ditulis dengan Kotlin dan Jetpack Compose, dengan pola **non-destructive editing**: foto asli tidak
pernah diubah, semua keputusan edit disimpan sebagai parameter terpisah.

- Package: `com.fatih.photoeditor`
- Android 8.0+ (API 26), compile SDK 35
- Build: Gradle Kotlin DSL, APK dibuat oleh GitHub Actions

## Status: Stage 9 (Advanced Export and Optimization)

Stage 1 sampai Stage 6 sudah dibuild, dipasang, dan dijalankan di perangkat oleh pengguna. Stage 7 (tab **Desain** dan
layar **Kolase**) sudah selesai dikodekan dan lolos semua pemeriksaan yang bisa dilakukan tanpa Android SDK (lihat
bagian "Yang diverifikasi dan yang belum"), tetapi **belum pernah dikompilasi dengan Gradle/AGP sungguhan** dan
**belum pernah dicoba di perangkat**. Run GitHub Actions pertama untuk kode Stage 7 adalah kompilasi nyatanya yang
pertama.

Nama yang tampil di HP adalah **Fati-X Foto** (`app_name`). Package tetap `com.fatih.photoeditor` karena spesifikasi
melarang mengubahnya; folder export di galeri juga tetap `Pictures/Fati-X-Foto` agar foto hasil stage
sebelumnya tidak terpisah dari yang baru.

### Stage 8 — AI Photo Editor

See [`docs/stage8/README.md`](docs/stage8/README.md) for the offline segmentation feature, online provider contract, API configuration, privacy notes, and known limits.

See [`docs/stage9/README.md`](docs/stage9/README.md) for WebP export, resolution presets, custom dimensions, memory optimization, and export limitations.

See [`docs/stage9/README.md`](docs/stage9/README.md) for WebP export, resolution presets, custom dimensions, memory optimization, and export limitations.

## Stage 7: Design Tools

Tab **Desain** (tab ketujuh) punya enam bagian. Semua hasilnya disimpan sebagai parameter, digambar **paling akhir di
atas foto yang sudah diputar dan di-crop**, jadi warna desain tidak ikut diubah oleh penyesuaian, grading, filter,
atau efek. Satu perubahan adalah satu langkah undo; menggeser, mengubah ukuran, atau memutar satu objek juga satu
langkah.

| Fitur (bagian H spesifikasi) | Cara memakai |
|---|---|
| Tambah teks | Bagian **Teks**: "Tambah teks", tulis (maksimal 300 huruf, 12 baris), ketuk teks di foto untuk mengubahnya lagi. Rata kiri, tengah, kanan; tebal; miring |
| Pilih font | 9 keluarga font **bawaan sistem** (Sans, Tipis, Medium, Tebal sekali, Rapat, Serif, Mono, Tulisan tangan, Santai); tiap tombol font ditulis dengan font-nya |
| Warna teks | 15 warna pilihan |
| Bayangan teks | Saklar, warna, jarak, blur (lunak), opasitas |
| Garis tepi teks | Saklar, warna, tebal |
| Latar teks | Kotak berwarna di belakang teks (tambahan) |
| Stiker | Bagian **Stiker**: 26 stiker gambar sendiri (vektor) dalam 4 kategori; warnai ulang, balik, ukuran, opasitas |
| Bentuk | Bagian **Bentuk**: persegi, persegi bulat, elips, segitiga, belah ketupat, segi enam, bintang, hati, garis, panah; isi, garis tepi, tebal garis, lebar dibanding tinggi, sudut |
| Bingkai | Bagian **Bingkai**: Polaroid, Film, Ganda, Matte, Membulat, Sudut, Vintage, Neon; warna, aksen, tebal |
| Border | Di bagian yang sama: garis tepi foto dengan tebal dan sudut membulat |
| Menggambar | Bagian **Gambar**: pena, spidol, stabilo, neon; warna, ukuran, opasitas; **penghapus** yang membuang satu goresan utuh; "Hapus semua gambar" |
| Watermark | Bagian **Watermark**: teks satu baris, font, warna, ukuran, opasitas, 9 posisi, atau diulang memenuhi foto |
| Kolase | Layar terpisah dari **Home** ("Buat kolase"): lihat di bawah |

**Mengatur objek.** Ketuk teks, stiker, atau bentuk di foto untuk memilihnya (kotak lime muncul). Satu jari pada objek
yang terpilih memindahkannya; dua jari mengubah ukuran dan memutarnya; titik bulat di sudut kanan bawah kotak mengubah
ukuran dan memutar dengan satu jari. Rotasi menempel ke kelipatan 15 derajat bila dekat. Seret di ruang kosong untuk
menggeser tampilan, cubit untuk zoom (tampilannya saja, bukan desainnya). Ada tombol Gandakan, Hapus, Naikkan, dan
Turunkan (urutan tumpukan). Di bagian **Gambar** satu jari menggambar dan dua jari zoom dan geser.

**Non-destructive dan identik di pratinjau dan export.** Posisi disimpan sebagai pecahan foto jadi (0..1) dan ukuran
sebagai pecahan sisi pendek, jadi desain sama di pratinjau kecil dan di export penuh. Pratinjau dan export
memainkan **daftar perintah gambar yang sama** (`DesignScene` di `:domain`), hanya kanvasnya yang berbeda.
Pratinjau menggambar desain sebagai lapisan di atas kanvas, tanpa membuat ulang bitmap, jadi menggeser objek tetap
ringan. Batas: 30 objek (teks, stiker, bentuk), 80 goresan, 8000 titik goresan; di atas itu aplikasi menampilkan
pesan, bukan error. Format sesi menjadi **v7**; sesi v1 sampai v6 tetap terbaca.

**Kolase.** Dari Home, "Buat kolase": pilih 2 sampai 9 foto lewat Photo Picker, lalu pilih tata letak (27 pilihan,
tergantung jumlah foto), bentuk (1:1, 4:5, 9:16, 4:3, 16:9), jarak antar foto, sudut membulat, warna latar, dan ukuran
hasil (1200, 2000, atau 3000 px sisi panjang). Geser foto di dalam kotaknya, cubit untuk memperbesar, "Tukar posisi",
"Atur ulang foto", "Keluarkan foto". Hasilnya disimpan sebagai JPEG kualitas 95 di `Pictures/Fati-X-Foto`
dan bisa langsung dibuka di editor. Foto asli tidak diubah. Saat menyimpan, tiap foto di-decode **satu per satu** dan
tidak lebih besar dari kebutuhan kotaknya; bila memori kurang, ukuran hasil diturunkan sendiri sampai dua kali.

**Batasan yang perlu diketahui:**

- **Desain tidak mengikuti crop atau putar yang dilakukan sesudahnya.** Posisinya pecahan dari foto jadi, jadi bila
  foto di-crop sesudah menambah teks, teks tetap di posisi pecahan yang sama pada foto yang baru (bisa terpotong atau
  tampak bergeser terhadap isi foto). Tambahkan desain setelah crop dan putar selesai.
- **Desain hanya tampil di pratinjau pada tab Desain dan tab lain, kecuali tab Retus dan Layer** (kanvas keduanya
  bekerja pada foto sebelum crop). Export selalu menyertakannya.
- **Hanya font bawaan sistem** yang dipakai (dipanggil dengan nama keluarga), tanpa font yang dibundel dan tanpa
  impor font. Tampilannya tergantung HP; keluarga yang tidak ada di HP diganti font bawaan.
- **Penghapus membuang satu goresan utuh**, bukan sebagian goresan. Gambar tidak disimpan sebagai piksel.
- **Bingkai digambar di dalam foto**, menutup tepinya; kanvas tidak diperbesar. Karena itu ukuran export tidak berubah.
- **Watermark hanya berupa teks** (satu baris), belum ada logo gambar. Belum ada pengaturan watermark yang diingat
  untuk foto berikutnya.
- Stiker adalah gambar vektor buatan sendiri (26 buah); tidak ada impor stiker atau pustaka stiker online.
- Kolase tidak disimpan: bila aplikasi ditutup sebelum disimpan, pilihan foto dan pengaturannya hilang. Kolase belum
  punya teks atau stiker; buka hasilnya di editor untuk menambahkannya. Satu foto dalam kolase hanya bisa digeser dan
  diperbesar, tidak diputar.
- Gambar contoh di `docs/stage7/` dibuat oleh mesin yang sama di JVM (Java2D dengan metrik font JVM), bukan dari HP:
  bentuk huruf di HP akan berbeda.

### Stage 6: Layers and Masking

Tab **Layer** (tab keenam) bekerja pada daftar layer yang ditumpuk di atas foto. Maksimal 8 layer per foto.

| Fitur (bagian G spesifikasi) | Cara memakai |
|---|---|
| Tambah layer gambar | "Tambah foto": memilih foto dari galeri lewat Photo Picker, atau "Salinan foto" untuk layer yang berisi foto ini sendiri (termasuk retusnya) |
| Duplikat layer | "Duplikat": salinan tepat di atas layer yang dipilih, lengkap dengan mask-nya |
| Hapus layer | "Hapus" (bisa dibatalkan dengan Undo) |
| Susun ulang | "Naik" dan "Turun". Tidak ada seret-dan-lepas di daftar |
| Opasitas | Slider 0 sampai 100 |
| Blend mode | 16 mode: Normal, Gelapkan, Multiply, Color burn, Terangkan, Screen, Color dodge, Overlay, Soft light, Hard light, Difference, Exclusion, Hue, Saturasi, Warna, Luminositas (rumus W3C Compositing and Blending, seperti yang diikuti Photoshop) |
| Layer mask | "Tambah mask" (semua tampil), "Mask tersembunyi" (semua tersembunyi), "Balik mask", "Hapus mask", dan "Lihat mask" yang mewarnai merah bagian yang disembunyikan |
| Brush | Mode **Kuas**: melukis mask supaya bagian layer **tampil** (ukuran, kekerasan tepi, kekuatan) |
| Eraser | Mode **Penghapus**: melukis mask supaya bagian layer **tersembunyi**. Layer aslinya tidak berubah |
| Alat seleksi | Mode **Seleksi**: persegi, elips, bebas (lasso), dan rentang warna; tepi halus, balik seleksi; hasilnya dimasukkan ke mask dengan "Tampilkan" atau "Sembunyikan" |

Mode **Atur** (bawaan): satu jari memindahkan layer, dua jari mengubah ukuran dan memutar (titik di antara jari
tetap di bawah jari). Ada tombol balik kiri-kanan, balik atas-bawah, dan kembalikan posisi. Di mode Kuas, Penghapus,
dan Seleksi, satu jari melukis atau membuat seleksi dan dua jari untuk zoom dan geser. Kartu layer punya ikon mata
untuk menyembunyikan layer.

**Non-destructive.** Layer disimpan sebagai parameter: gambar yang dipakai (disalin ke penyimpanan privat aplikasi
sebagai salinan sampai 2560 px sisi panjang, ditandai kunci acak), posisi (pecahan foto), ukuran, sudut, balik,
opasitas, blend mode, dan **daftar langkah mask** (goresan kuas, seleksi, rentang warna, balik). Mask bukan gambar:
yang disimpan hanya angka, jadi mask pada pratinjau kecil dan pada export penuh sama. Satu goresan atau satu
seleksi adalah satu langkah undo. Batasnya 150 langkah per mask dan 6000 titik per foto; di atas itu aplikasi
menampilkan pesan, bukan error. Format sesi menjadi **v6**; sesi v1 sampai v5 tetap terbaca.

**Urutan render.** Foto asli, retus, **layer (pada foto tegak, dari bawah ke atas)**, orientasi, crop, lalu pekerjaan
piksel Stage 2 sampai 4. Layer dikerjakan pada foto tegak dengan koordinat pecahan, jadi memutar atau meng-crop
sesudahnya tidak menggeser layer. Pratinjau dan export memakai urutan yang sama.

**Memori.** Gambar layer di pratinjau disimpan dalam cache terbatas (96 MB, 32 MB pada HP RAM kecil) dan mask dibangun
bertahap: menambah satu goresan hanya mengerjakan goresan itu. Saat menggeser, pratinjau memakai salinan sampai
1024 px. Export mengerjakan satu layer setiap kali, dalam sampai 4 pita baris, dan gambar layer di-decode kira-kira
pada ukurannya di foto.

**Batasan yang perlu diketahui:**

- **Layer terkena penyesuaian global.** Warna, filter, dan efek (Stage 2 sampai 4) dijalankan pada foto *sesudah*
  layer ditempel, jadi satu penyesuaian berlaku untuk foto dan layer sekaligus. Belum ada penyesuaian per layer.
- Gambar layer adalah **salinan yang diperkecil** (maksimal 2560 px sisi panjang); foto besar yang dijadikan layer
  tidak dipakai pada resolusi aslinya. Bila file salinannya dihapus (misalnya data aplikasi dibersihkan), layer itu
  dilewati dan aplikasi memberi tahu; layer lainnya tetap ada.
- **Seleksi bersifat sementara.** Yang tersimpan hanya efeknya pada mask (satu langkah). Tidak ada seleksi yang bisa
  disimpan, ditambah, atau dikurangi, dan tidak ada tongkat ajaib; "Warna" memilih piksel dengan warna mirip di
  **seluruh layer**, bukan hanya yang bersambungan.
- Menyusun ulang lewat tombol Naik dan Turun, bukan seret-dan-lepas.
- Brush dan Eraser melukis **mask**, bukan piksel. Menggambar bebas, teks, bentuk, dan stiker ada di tab Desain
  (Stage 7).
- Layer yang sebagian di luar foto dipotong di tepi foto. Rotasi layer bebas, tanpa snap ke sudut.
- "Salinan foto" berisi foto beserta retusnya **sebelum layer apa pun**, dibaca ulang setiap kali pratinjau digambar.
  Jadi retus yang ditambahkan sesudahnya ikut masuk ke salinan, dan salinan tidak berisi layer lain.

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
| Export | JPEG (kualitas 50-100) dan PNG, disimpan sebagai file baru di `Pictures/Fati-X-Foto` |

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
4. Setelah selesai, unduh APK di bagian **Artifacts** (`Fati-X-Foto-debug-apk`).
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
  model/         EditState, Orientation, CropRect, AspectRatio, Adjustments, ColorGrading, Effects, FilterSelection, Retouch,
                 Layers (Layer, LayerTransform, LayerMask, MaskOp, BlendMode), Design (elemen, bingkai, border, watermark)
  adjust/        ToneCurve, AdjustmentPipeline, CurveMath, ColorGradePipeline, PixelPipeline,
                 ImagePipeline (efek), Analysis, RenderSpec  (piksel ARGB murni, tanpa Android)
  filter/        FilterCatalog (26 filter), Look
  lut/           Lut3D, CubeParser (.cube 3D/1D), BuiltInLuts
  history/       History (undo/redo)
  geometry/      RenderGeometry, CropMath, ViewportMath, ColorWheelMath, FrameInfo, NormalizedGeometry
  retouch/       RetouchRenderer, PixelSurface, StrokeChunker, StrokeSimplifier, HealSourceFinder,
                 SkinTools, DetailTools, AcneTool, PatchTools   (retus; piksel ARGB murni, tanpa Android)
  layers/        LayerCompositor, Blend (16 mode W3C), MaskRenderer, PolygonFill, LayerGeometry,
                 SelectionShapes  (komposit dan mask; piksel ARGB murni, tanpa Android)
  design/        DesignScene (elemen menjadi daftar perintah gambar), PathData/PathParser, StickerCatalog (26 stiker),
                 ShapePaths, TextLayout, DesignHit (pilih, gestur, penghapus), DesignDefaults  (tanpa Android)
  collage/       CollageLayouts (27 tata letak), CollageMath, CollageAspect, CellAdjust  (tanpa Android)
  editor/        EditorDocument + EditAction (reducer murni)
  export/        ExportSettings, MemoryPlanner, ExportFileName
  session/       EditSession + codec berversi (menulis v7, membaca v1 sampai v7), DesignCodec
app/
  data/          MediaRepository, EditSessionStore, MediaPermissions, LutStore, LayerAssetStore
  engine/        PhotoDecoder, GeometryRenderer, DeviceMemory,
                 AdjustmentRenderer, EffectsRenderer, PreviewAdjuster,
                 FilterThumbnails, BitmapSurface, RetouchPreview,
                 FaceFinder, LayersPreview, LayerExporter, BitmapPair,
                 DesignDrawer (memainkan perintah gambar di Canvas), CollageDrawer   (Image Processing Engine)
  export/        ImageExporter, CollageExporter                 (Export Engine)
  ui/            Compose: theme, components, navigation, home, gallery, editor, collage
```

Aturan yang dijaga:

- UI hanya mengirim `EditAction`; `EditorDocument.reduce` menghasilkan state baru. ViewModel tidak berisi logika edit.
- Geometri (rotasi, flip, crop) dihitung **satu kali** di `RenderGeometry` dan dipakai pratinjau dan export,
  sehingga hasil keduanya identik.
- Urutan render: foto asli, retus (pada foto tegak, Stage 5), layer (pada foto tegak, Stage 6), orientasi (EXIF + pengguna), crop, lalu pekerjaan piksel: noise reduction, penyesuaian
  (Stage 2), color grading (Stage 3), filter, texture/sharpness/clarity, dehaze, vignette, grain (Stage 4), dan
  **terakhir desain** (Stage 7) pada foto jadi.
  Pratinjau, thumbnail filter, dan export semuanya dibuat dari satu `RenderSpec.of(state)`, jadi memakai kode yang
  persis sama. Langkah yang hanya melihat satu piksel (warna) memberi hasil yang sama sebelum atau sesudah
  rotate/crop; efek yang bergantung posisi (vignette, grain) dan ukuran (radius) mendapat `FrameInfo` sehingga
  pratinjau dan export setara.
- Pemrosesan per pita memberi hasil yang **sama persis** dengan memproses seluruh gambar sekaligus, berapa pun ukuran
  pita dan jumlah inti. Ini diuji di domain dan pada `EffectsRenderer`.
- Kontrol yang sedang digeser disimpan sebagai *draft* di luar riwayat (`AdjustLive` / `GradeLive` / `EffectLive` /
  `FilterStrengthLive`); baru saat jari diangkat (`...Commit`) menjadi satu langkah undo. Aksi penyesuaian, grading,
  efek, filter, retus, layer, dan desain diabaikan saat mode crop. Posisi dan opasitas layer yang sedang digeser juga *draft*
  (`LayerTransformLive` / `LayerOpacityLive` lalu `LayerCommit`); desain memakai `DesignLive` lalu `DesignCommit`.
- Retus bekerja lewat `PixelSurface` (membaca dan menulis persegi panjang), sehingga mesinnya ada di `:domain`
  tanpa Android dan diuji di JVM; di HP `BitmapSurface` membungkus bitmap.
- Stage berikutnya menambah parameter ke `EditState` dan langkah baru di pipeline, bukan mengganti arsitektur.
- Modul AI (Stage 8) belum ada; folder dan antarmukanya dibuat saat tahap itu dikerjakan.

## Yang diverifikasi dan yang belum

Diverifikasi di lingkungan pengembangan (Stage 7):

- **610 unit test `:domain`** dijalankan dan lolos (508 dari Stage 1-6, 102 baru di Stage 7), dikompilasi dengan
  `-Werror`. Yang baru mencakup: model desain dan batasnya (id, urutan, gandakan, geser urutan, batas 30 objek, 80
  goresan, 8000 titik); `DesignScene` (teks, bayangan lunak, garis tepi, latar, stiker, bentuk, goresan, bingkai,
  border, watermark tunggal dan berulang; urutan gambar); `PathParser` dan `PathBuilder` serta semua 26 stiker;
  `DesignHit` (kotak elemen, memilih yang teratas, gestur geser/ukuran/putar, rotasi menempel, penghapus goresan);
  `DesignDefaults`; codec desain dan sesi **v7** serta pembacaan v1 sampai v6 dan data rusak; aksi desain di reducer
  (draft dan commit, satu aksi satu undo, diabaikan saat crop); matematika kolase (tata letak menutup kanvas persis,
  jarak, bagian foto yang tampil, geser dan zoom, tukar, ukuran decode); dan nama file kolase.
- Seluruh kode `:app` dan test instrumented (**232 test, 41 baru di Stage 7**) lolos type-check Kotlin 2.0.21,
  tetapi terhadap **stub** API Android/Compose yang ditulis tangan, bukan library asli. Kesalahan nama dan tipe
  terdeteksi; ketidakcocokan dengan API asli yang tidak ada di stub tidak. Referensi `R.string` dan `R.drawable`
  dicek terhadap berkas resource (451 string, semuanya dipakai, tidak ada yang hilang).
- Pemeriksaan visual desain pada gambar sintetis (lihat `docs/stage7/`): 26 stiker, 8 bingkai dan border, font, bayangan,
  garis tepi, latar teks, putar, opasitas, 10 bentuk, 4 kuas, dan watermark tunggal dan berulang. Gambar dibuat dengan
  Java2D memakai daftar perintah gambar yang sama dengan aplikasi; gambarnya diperiksa dengan mata dan sesuai.
- **Kecepatan tidak diukur** untuk Stage 7 (tidak di JVM, apalagi di HP).

**Belum diverifikasi:**

- Build Gradle/AGP sungguhan untuk Stage 7. Lingkungan pengembangan tidak punya akses ke Maven dan Android SDK, jadi
  run GitHub Actions adalah kompilasi nyata pertama. Bila ada error, kirim log-nya.
- Semua test instrumented (termasuk 41 yang baru) belum dijalankan. `DesignDrawer` dan `CollageDrawer` pada `Canvas`
  asli (termasuk font sistem, `BitmapShader` dan sudut membulat), gestur `DesignCanvas` dan `CollageCanvas` (memilih,
  menggeser, cubit dan putar, menggambar, menghapus), `CollageExporter` dan decode hemat memori, dialog teks dengan
  keyboard, dan tampilan tujuh tab di layar sempit hanya terbukti oleh type-check dan penalaran.
- **Bentuk huruf dan lebar teks di HP.** Kotak pilihan teks dihitung dari metrik font Android, tetapi font yang
  dipakai tiap HP berbeda; tampilan di HP sungguhan belum dilihat.
- **Arah putar dua jari** pada objek desain dan **tombol bulat di sudut** memakai rumus yang sama dengan Layer; arahnya
  hanya dari dokumentasi `calculateRotation`, belum dicoba.
- `PickMultipleVisualMedia` pada HP tanpa Photo Picker (memakai pemilih berkas bawaan; jumlahnya dibatasi dari sisi aplikasi
  bila pemilih memberi lebih dari 9 foto).
- Perilaku memori kolase 9 foto pada HP RAM kecil, dan lamanya menyimpan kolase 3000 px.

Diverifikasi sebelumnya (Stage 6; pengguna sudah memasang dan menjalankannya di perangkat):

- 508 unit test `:domain` (132 dari Stage 6): rumus 16 blend mode, geometri layer, `MaskRenderer`, `LayerCompositor`,
  pengubah seleksi, reducer layer, codec v6, dan `NormalizedGeometry` untuk gestur layer. Pemeriksaan visual semua blend
  mode dan jenis mask (`docs/stage6/`). Benchmark JVM pada 3,1 MP: komposit satu layer 150 sampai 290 ms, membangun mask
  22 sampai 45 ms.

Diverifikasi sebelumnya (Stage 5; pengguna sudah memasang dan menjalankannya di perangkat):

- 376 unit test `:domain` (116 dari Stage 5): model retus, reducer, codec v5, `NormalizedGeometry`, tiap alat,
  pemotongan dan penyederhanaan goresan, pencarian sumber, Wajah per pita, dan kesetaraan resolusi.
- Uji mutasi pada tes kesetaraan resolusi: tes ini menangkap ketergantungan ukuran yang besar (radius penghalusan
  2 piksel), bukan selisih sekitar 20 persen.
- Kecepatan retus di JVM desktop pada foto 3,1 MP: setiap alat di bawah 0,6 detik per goresan (terlama Wajah, 556 ms).
- Pemeriksaan visual kesepuluh alat pada potret sintetis (`docs/stage5/`). Kualitas pada wajah dan foto sungguhan
  tidak diklaim.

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
| 5 | Professional Retouch: sepuluh alat retus (selesai, dipasang dan dijalankan pengguna) |
| 6 | Layers and Masking: layer gambar, opasitas, 16 blend mode, mask, kuas, penghapus, seleksi (selesai, dipasang dan dijalankan pengguna) |
| 7 | Design Tools: teks, font, bayangan, garis tepi, stiker, bentuk, bingkai, border, menggambar, watermark, kolase (kode selesai, menunggu build) |
| 8 | AI Photo Editor (hybrid offline/online, API dapat dikonfigurasi, tanpa API key di APK) |
| 9 | Advanced Export and Optimization (WebP, resolusi kustom, dan lainnya) |

Stage berikutnya baru dikerjakan setelah stage sebelumnya terbukti berhasil di-build dan dicoba. Stage 8 belum dimulai.

## Ikon

Sumber ikon ada di `design/icon/` (SVG, PNG 512 px, dan pratinjau). Ikon adaptive (termasuk versi
monokrom untuk Android 13+) ada di `app/src/main/res/`.

## Membuat APK Release (GitHub Actions)

1. Buat keystore rilis pribadi dengan `keytool` (contoh perintah ada di panduan ChatGPT yang menyertai ZIP ini). Simpan file `.jks` dan kata sandinya dengan aman; jangan commit ke Git.
2. Encode keystore menjadi Base64 lalu tambahkan empat GitHub Actions repository secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, dan `RELEASE_KEY_PASSWORD`.
3. Buka tab **Actions**, pilih workflow **Build Fati-X Foto Release APK**, lalu tekan **Run workflow**.
4. Setelah selesai, unduh artifact **Fati-X-Foto-release-apk**. APK yang dihasilkan telah ditandatangani dengan keystore rilis milik pemilik aplikasi.

Jangan gunakan debug keystore untuk distribusi publik. Kehilangan keystore rilis berarti pembaruan aplikasi dengan identitas tanda tangan yang sama tidak dapat diterbitkan.
