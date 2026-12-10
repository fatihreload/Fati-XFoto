# Changelog

## Stage 2 - Professional Adjustments (0.2.0)

### Ditambahkan
- Tab **Sesuaikan** di editor dengan 11 slider: Exposure, Brightness, Contrast, Highlights, Shadows, Whites,
  Blacks, Saturation, Vibrance, Temperature, Tint (masing-masing -100..100; Exposure tampil dalam EV).
- Live preview dua tingkat: salinan 1024 px saat slider digeser, pratinjau penuh setelah jari diangkat;
  render yang usang dibatalkan, pemrosesan dibagi ke beberapa thread.
- Satu geseran slider = satu langkah undo; reset satu slider (ketuk angkanya) dan "Atur ulang semua" juga
  satu langkah undo dan tidak menghapus crop/rotasi.
- Penyesuaian ikut diterapkan pada export resolusi penuh (langkah baru "Menyesuaikan" di progres export).
- Penyesuaian tersimpan bersama sesi edit; sesi Stage 1 lama tetap terbuka (codec v2 membaca v1).
- Tab Transform / Sesuaikan di portrait dan landscape; panel landscape dilebarkan menjadi 260 dp.
- Peringatan di pratinjau bila memori tidak cukup untuk menampilkan penyesuaian (export tetap benar).

### Diubah
- Ukuran maksimal bitmap pratinjau 2560 px menjadi 2048 px (1600 px di HP RAM kecil), karena penyesuaian
  memakai bitmap tambahan.
- Tombol Reset di bilah atas kini aktif juga bila hanya slider yang diubah.
- Kanvas pratinjau dan crop menggambar bitmap hasil penyesuaian yang ukurannya bisa lebih kecil dari
  pratinjau, tanpa mereset zoom saat berpindah tingkat kualitas.

### Pengujian
- 86 unit test `:domain` (43 baru): batas dan pembulatan slider, kurva tonal (tidak pernah terbalik pada 3000
  kombinasi acak, tiap slider memengaruhi nada yang tepat), pipeline piksel (identitas, alpha, netral,
  vibrance), draft/commit/undo/reset, codec sesi v1 dan v2 beserta input rusak.
- Test instrumented baru: `AdjustmentRendererTest` (hasil sama persis dengan pipeline untuk berbagai ukuran),
  `PreviewAdjusterTest` (tingkat kualitas, bitmap yang sedang tampil tidak pernah ditimpa), dan 11 test UI
  tab Sesuaikan di `EditorContentTest`. Dijalankan manual lewat workflow device tests.

### Perbaikan yang ditemukan saat pengujian
- Highlights negatif dipadukan dengan Shadows positif sempat membalik kurva tonal (gradien menjadi terbalik).
  Kini shadows lalu highlights diterapkan berurutan sehingga kurva selalu monoton.
- `PreviewAdjuster`: bitmap "yang sedang tampil" kini dicatat setelah benar-benar dipublikasikan ke UI, bukan
  saat render selesai, sehingga render yang dibatalkan tidak membuat bitmap yang sedang digambar ikut ditimpa.
  Pembuatan salinan live dan alokasi bitmap dipindah dari thread utama.

### Batasan yang diketahui
- Build Gradle dan test instrumented belum dijalankan di lingkungan pengembangan (tidak ada akses Maven/SDK);
  verifikasi sebatas unit test `:domain` dan type-check terhadap stub.
- Bila preview terpaksa kembali ke foto asli karena memori, hasil export tetap memakai penyesuaian.

## Stage 1 - Core Photo Editor (0.1.0)

### Ditambahkan
- Struktur proyek modular: `:domain` (Kotlin murni) dan `:app` (Android, Compose).
- Layar Home, Gallery (terbaru, album, pratinjau), dan Editor dengan tema Dark Professional.
- Import foto lewat Android Photo Picker; galeri dengan izin media, termasuk akses foto terpilih Android 14.
- Pratinjau dengan zoom cubit, geser, dan ketuk dua kali.
- Crop (bebas dan 9 rasio) dengan bingkai yang bisa diseret; rotate kiri/kanan; flip horizontal/vertikal.
- Undo, redo, dan reset (reset juga bisa di-undo).
- Export JPEG (kualitas 50-100) dan PNG ke `Pictures/ProfessionalPhotoEditor`, dengan indikator langkah.
- Penyimpanan parameter edit terpisah dari foto, serta daftar "Lanjutkan mengedit".
- Ikon aplikasi adaptive (lime aperture + sudut crop), termasuk ikon monokrom.
- Workflow GitHub Actions: unit test, `assembleDebug`, unggah APK sebagai artifact, ringkasan error saat gagal.
- Workflow manual untuk test di emulator.

### Pengujian
- 43 unit test `:domain`.
- Test instrumented untuk renderer geometri, decoder EXIF, dan UI editor (dijalankan manual lewat workflow).

### Penanganan error
- Foto rusak atau format tidak didukung, akses foto dicabut, memori tidak cukup, penyimpanan penuh,
  dan izin ditolak masing-masing menampilkan pesan yang jelas dan tidak membuat aplikasi crash.
- File export yang gagal tidak meninggalkan file setengah jadi.

### Batasan yang diketahui
- Export WebP, resolusi kustom, straighten, perspective, dan before/after dijadwalkan di stage berikutnya.
- Akses foto dari Photo Picker bisa hilang setelah perangkat restart pada sebagian perangkat; foto itu bisa
  dihapus dari daftar "Lanjutkan mengedit".
