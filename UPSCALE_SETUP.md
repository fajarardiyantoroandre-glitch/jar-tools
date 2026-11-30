# Fitur Upscale & Restorasi Foto

Bahan (program `realsr-ncnn`, `libncnn.so`, dan 4 model) tidak ikut di dalam zip proyek karena berukuran besar (~156 MB).
Letakkan `asetupcale.zip` di folder Download HP, lalu jalankan `~/jt.sh`; skrip akan menyalinnya ke:

- `app/src/main/jniLibs/arm64-v8a/librealsr-ncnn.so`  (program realsr-ncnn)
- `app/src/main/jniLibs/arm64-v8a/libncnn.so`
- `app/src/main/assets/upscale/<nama-model>/x{2,3,4}.{param,bin}`

Tanpa bahan itu aplikasi tetap berjalan; halaman Upscale hanya menampilkan pesan bahwa engine tidak tersedia.
