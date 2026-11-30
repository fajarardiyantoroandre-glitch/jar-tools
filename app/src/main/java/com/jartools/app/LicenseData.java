package com.jartools.app;

/** Data lisensi engine & pustaka yang dipakai Jar Tools (ditampilkan di Pengaturan > Lisensi). */
final class LicenseData{
    private LicenseData(){}

    /** Isi dengan alamat repositori GitHub setelah dipublikasikan, mis. "https://github.com/NAMA/jar-tools". */
    static final String SOURCE_URL="https://github.com/fajarardiyantoroandre-glitch/jar-tools";
    static final String APP_LICENSE="GPL-3.0";

    /** {nama, lisensi, fungsi di aplikasi, sumber, catatan} */
    static final String[][] ITEMS={
        {"yt-dlp","The Unlicense (domain publik)","Membaca metadata dan mengunduh video/audio dari TikTok, YouTube, dan situs lain.","https://github.com/yt-dlp/yt-dlp","Versi terbaru bisa dipasang lewat tombol Perbarui yt-dlp di Pengaturan > Cek Engine."},
        {"youtubedl-android (JunkFood02, dari yausername)","GPL-3.0","Menjalankan yt-dlp, Python, dan FFmpeg di dalam aplikasi Android (versi 0.18.1).","https://github.com/JunkFood02/youtubedl-android","Komponen inilah yang membuat aplikasi ini dirilis di bawah GPL-3.0."},
        {"Python 3.8 (ikut di youtubedl-android)","Python Software Foundation License","Runtime untuk yt-dlp dan gallery-dl.","https://www.python.org",""},
        {"FFmpeg (build paket Termux)","GPL-3.0","Kompres, konversi, dan gabung video/audio.","https://ffmpeg.org","FFmpeg aslinya LGPL-2.1+. Build ini dikompilasi dengan opsi GPL versi 3 dan memuat x264, x265, dan LAME, sehingga berlaku GPL-3.0. Sumber paket: https://github.com/termux/termux-packages"},
        {"gallery-dl","GPL-2.0","Membaca foto, pin, dan metadata (mis. ukuran asli TikTok, pin Pinterest).","https://github.com/mikf/gallery-dl","Dibundel saat build lewat pip dan dijalankan sebagai program terpisah."},
        {"Pustaka Python untuk gallery-dl","Apache-2.0, MIT, BSD-3-Clause, MPL-2.0","requests (Apache-2.0), urllib3 (MIT), idna (BSD-3-Clause), certifi (MPL-2.0), charset-normalizer (MIT).","https://pypi.org",""},
        {"realsr-ncnn-vulkan","MIT","Program upscale foto yang berjalan di perangkat (GPU Vulkan).","https://github.com/nihui/realsr-ncnn-vulkan",""},
        {"ncnn (Tencent)","BSD-3-Clause","Mesin inferensi jaringan saraf untuk fitur Upscale.","https://github.com/Tencent/ncnn",""},
        {"Real-ESRGAN (x4plus, General v3, Anime v3)","BSD-3-Clause","Model AI untuk upscale dan restorasi foto.","https://github.com/xinntao/Real-ESRGAN",""},
        {"4xNomos8kSC (Philip Hofmann)","CC BY 4.0","Model ESRGAN untuk foto dengan detail tinggi.","https://huggingface.co/Phips/4xNomos8kSC","Pembuat model wajib dicantumkan: Philip Hofmann."},
        {"AndroidX dan Material Components for Android","Apache-2.0","Komponen antarmuka Android.","https://developer.android.com/jetpack/androidx",""},
        {"Jackson, Apache Commons IO, Kotlin standard library","Apache-2.0","Dependensi bawaan youtubedl-android.","",""}
    };

    static String gplNotice(){
        return "Aplikasi ini memakai komponen berlisensi GPL, sehingga dirilis di bawah "+APP_LICENSE+". Teks lengkap lisensi: https://www.gnu.org/licenses/. "
            +(SOURCE_URL.isEmpty()?"Kode sumber aplikasi dan komponen GPL dapat diminta kepada developer JAR ENGINE.":"Kode sumber aplikasi: "+SOURCE_URL);
    }

    static final String DISCLAIMER="TikTok, YouTube, Instagram, Pinterest, X, dan nama layanan lain adalah merek milik pemiliknya masing-masing. Jar Tools tidak berafiliasi dengan mereka. Unduh hanya konten yang boleh kamu simpan; kamu bertanggung jawab atas hak cipta dan ketentuan layanan masing-masing platform.";
}
