# Pemeriksaan visual alat desain (Stage 7)

Gambar di folder ini dibuat oleh skrip JVM yang menjalankan mesin desain `:domain` (`DesignScene`, `StickerCatalog`,
`DesignDefaults`; kode yang sama dengan yang dipakai aplikasi) lalu memainkan daftar perintah gambarnya dengan Java2D.
Latar fotonya gambar sintetis yang digambar dengan kode. Ini **bukan foto sungguhan** dan **bukan bukti tampilan di
layar HP**: di HP perintah yang sama dimainkan oleh `DesignDrawer` di `Canvas` Android dengan font sistem HP, jadi
bentuk huruf dan lebar teks akan berbeda. Fungsinya memastikan tiap alat melakukan yang diklaim.

- `stickers.png`: kedua puluh enam stiker pada latar polos. Hanya pelangi yang tidak bisa diwarnai ulang.
- `frames.png`: delapan gaya bingkai (Polaroid, Film, Ganda, Matte, Membulat, Sudut, Vintage, Neon) dan border dengan
  tebal berbeda serta sudut membulat. Bingkai digambar di dalam foto, tidak memperbesar kanvas.
- `design-tools.png`: teks dengan beberapa font, bayangan keras dan lunak, garis tepi, latar, putar, opasitas; sepuluh
  bentuk; stiker; keempat kuas (pena, spidol, stabilo, neon); dan watermark.
- `watermark.png`: watermark tunggal di beberapa posisi dan watermark berulang memenuhi foto.

Kolase tidak ada di sini karena mesin penggambarnya (`CollageDrawer`) memakai `BitmapShader` Android; yang diuji di
JVM hanya hitungannya (tata letak, jarak, bagian foto yang tampil) di `CollageTest`.
