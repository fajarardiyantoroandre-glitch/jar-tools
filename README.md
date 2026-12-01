# Jar Tools

Aplikasi Android untuk mengunduh media (TikTok, YouTube, Pinterest, dan lainnya), mengompres video, dan upscale foto dengan AI. Pemrosesan berjalan di perangkat.

Dibuat oleh JAR ENGINE. Lisensi: GPL-3.0 (lihat LICENSE). Daftar lisensi engine yang dipakai ada di aplikasi: Pengaturan > Lisensi.

## Tampilan

<table align="center">
  <tr>
    <td align="center"><img src="screenshots/beranda.jpg" width="200"><br><b>Beranda</b></td>
    <td align="center"><img src="screenshots/downloader.jpg" width="200"><br><b>Media Downloader</b></td>
    <td align="center"><img src="screenshots/langsungdarimedia.jpg" width="200"><br><b>Unduh dari Share</b></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/kompres.jpg" width="200"><br><b>Kompres Video</b></td>
    <td align="center"><img src="screenshots/upscale.jpg" width="200"><br><b>Upscale Foto</b></td>
    <td></td>
  </tr>
</table>

## Fitur

- **Media Downloader**: tempel link TikTok, YouTube, dan situs lain. Platform dan jenis media dikenali otomatis (video, foto/slide, audio).
- **Unduh dari Share**: bagikan video langsung dari aplikasi lain, lalu pilih unduh MP4 atau MP3.
- **Kompres Video**: kecilkan ukuran video langsung di perangkat.
- **Upscale & Restorasi Foto**: perjelas foto dengan AI (Real-ESRGAN), offline, hasil bisa dilihat dulu sebelum disimpan.

## Cara build (Termux)
Bahan engine (gallery-dl, model upscale) tidak disertakan di repositori; skrip build memasangnya otomatis. Untuk fitur Upscale, taruh asetupcale.zip di folder Download sebelum build.
