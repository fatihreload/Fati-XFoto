# Fati-X Foto — Panduan Multi-Layer

Source ini sudah memuat sistem layer terpisah. Periksa dan gunakan tab **Layer** di editor.

## Alur penggunaan
1. Buka foto utama di editor.
2. Buka tab **Layer**.
3. Pilih **Tambah foto** untuk memasukkan gambar lain sebagai layer baru.
4. Pilih layer yang ingin diedit pada daftar layer.
5. Dalam mode **Atur**, geser satu jari untuk memindahkan layer; gunakan dua jari untuk mengubah ukuran dan rotasi.
6. Gunakan kontrol layer untuk mengatur visibilitas, urutan, duplikasi, penghapusan, dan pengeditan mask.
7. Hasil AI yang dikembalikan sebagai bitmap dapat dimasukkan melalui aksi `addLayerFromBitmap`, sehingga tidak menimpa foto utama.
8. Gunakan penyimpanan proyek/editor untuk mempertahankan susunan layer; gunakan ekspor untuk menghasilkan gambar gabungan.

## Catatan validasi
Build lokal belum dapat diverifikasi di lingkungan pembuatan ZIP karena Gradle Wrapper perlu mengunduh Gradle dari internet dan koneksi unduhan tidak tersedia. Jalankan workflow GitHub Actions sebelum memasang APK. Jika build gagal, gunakan log Actions untuk memperbaiki error.
