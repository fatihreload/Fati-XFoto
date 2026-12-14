# Pemeriksaan visual layer dan mask (Stage 6)

Gambar di folder ini dibuat oleh skrip JVM yang menjalankan mesin layer `:domain` (`LayerCompositor`, `Blend`,
`MaskRenderer`; kode yang sama dengan yang dipakai aplikasi) pada gambar sintetis yang digambar dengan kode:
lanskap (langit, matahari, bukit berbintik) sebagai foto, dan gambar berwarna (roda warna dan pita abu-abu) sebagai
layer, diputar 12 derajat dan sedikit bergeser. Ini **bukan foto sungguhan** dan bukan bukti hasil di layar HP;
fungsinya memastikan tiap mode dan mask melakukan yang diklaim.

- `blend-modes.png`: keenam belas blend mode pada layer yang sama. Yang bisa dicek dengan mata: Normal menutup
  matahari; Multiply, Darken, dan Color burn menggelapkan; Screen, Lighten, dan Color dodge mencerahkan; Difference
  membalik warna di tempat yang sama dengan foto; Hue, Saturasi, Warna, dan Luminositas hanya memindahkan komponen
  masing-masing.
- `masks.png`: tanpa mask; mask tersembunyi dengan kuas lunak dan keras (kekerasan 0 dan 100); penghapus yang
  menyembunyikan satu garis; seleksi elips tanpa tepi halus, dengan tepi halus, dan terbalik; rentang warna (sembunyikan
  merah, dan versi terbalik); seleksi lalu "Balik mask"; Multiply dengan opasitas 70 dan mask; layer yang dibalik dan diputar.
- `edges.png`: layer yang sebagian di luar foto dipotong di tepi foto, dan layer yang sangat kecil dibanding
  gambarnya (2400x1800 ditempel pada lebar 29 piksel) tampak bersih tanpa bergerigi.

## Kecepatan (JVM desktop, 2 inti, satu thread, foto 3,1 MP, satu layer yang menutup foto)

| Pekerjaan | Waktu |
|---|---|
| Normal, opasitas 100 / 70 | 194 ms / 193 ms |
| Multiply | 195 ms |
| Soft light, diputar 17 derajat, skala 0,8 | 161 ms |
| Hue (non-separable) | 291 ms |
| Normal dengan mask seleksi tepi halus | 185 ms |
| Multiply dengan mask, diputar | 150 ms |
| Membangun mask: seleksi tepi halus / satu goresan 60 titik / rentang warna | 22 ms / 29 ms / 45 ms |
| Salinan foto untuk layer "Salinan foto" | 4 ms |

Angka ini bukan kecepatan di HP; angka di HP akan lebih besar. Pratinjau bekerja pada gambar sampai 2048 px dan saat
menggeser memakai salinan sampai 1024 px.
