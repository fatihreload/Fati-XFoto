# Pemeriksaan visual retus (Stage 5)

Gambar di folder ini dibuat oleh skrip JVM yang menjalankan mesin retus `:domain` (kode yang sama dengan yang
dipakai aplikasi) pada **potret sintetis** yang digambar dengan kode: kulit berbintik, jerawat, noda coklat, kerutan,
gigi kuning, mata, dan sebuah objek hijau di latar. Ini **bukan foto sungguhan** dan bukan bukti kualitas pada wajah
nyata. Fungsinya hanya memastikan tiap alat melakukan hal yang diklaim dan memperlihatkan batasannya.

- `retouch-sheet-1.png`: Haluskan kulit, Jerawat, Noda, Kerutan, Gigi (kiri sebelum, kanan sesudah).
- `retouch-sheet-2.png`: Mata, Wajah, Clone, Healing, Hapus objek.
- `retouch-limits.png`: dua batasan Hapus objek. Atas: kuas tidak menutup seluruh objek, sehingga sudut di tepi
  kuas tersisa. Bawah: kuas terlalu besar di area bersih yang sempit, sehingga sumber otomatis jatuh ke tepi wajah
  dan hasilnya menjadi bercak kebiruan. Di keduanya, Undo mengembalikan foto, dan kuas yang lebih kecil atau
  Clone/Healing dengan sumber pilihan sendiri memberi hasil yang baik.

Waktu di judul gambar adalah waktu satu goresan pada gambar 480x360 di JVM desktop, bukan di HP.
