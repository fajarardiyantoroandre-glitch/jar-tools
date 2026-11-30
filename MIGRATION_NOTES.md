# Migration notes

The source archive was a Capacitor/WebView application. This project is a clean Android Gradle project and does not include the old `www/` frontend, Capacitor plugins, or FFmpeg WebAssembly payload. UI and Android integration have been rewritten in Java. The previous JavaScript placeholders for Bypass and TikTok were not real implementations, so they remain clearly marked as deferred modules.
