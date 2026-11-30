# JarTools Engine Status — v2.2

- Home dashboard: compact native layout; every tab transition resets scroll to top.
- Compressor: FFmpeg executable runtime, H.264/H.265, 2–35 Mbps, Original/2160p/1440p/1080p/720p/480p/360p, Original/16:9/9:16/1:1/4:5/4:3/3:4, progress, cancel, output metadata and MediaStore gallery save.
- TikTok: yt-dlp metadata lookup (title, uploader, date, duration, dimensions, view/like counts and approximate file size), MP4 download, progress, cancel and MediaStore gallery save.
- Settings: compressor defaults persisted with SharedPreferences.
- Bypass Link: intentionally deferred.

Device testing is still required for native FFmpeg binary discovery/execution, encoder availability (especially libx265), and site-specific yt-dlp extraction.
