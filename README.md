# GlassCam — kamera gaya iOS + desain Liquid Glass

Android 8.0+ (API 26), Kotlin + CameraX + Jetpack Compose.

## Fitur
- Foto, Video (HD/FHD/4K, dengan audio), mode SQUARE
- **Live**: foto + klip video 2 detik setelah shutter (disimpan terpisah)
- Timer 3s/10s, Flash/torch, grid, kamera depan/belakang (+mirror)
- Zoom chip 0.6/1x/2/3/5, cubit untuk zoom, ketuk untuk fokus
- Exposure (slider), Styles (Standard/Vibrant/Warm/Cool/B&W/Contrast), Night mode (CameraX Extensions, jika didukung HP)
- Aspect 4:3 / 16:9 / 1:1, Format cepat/kualitas maks, geotag lokasi
- Tombol volume = shutter, thumbnail galeri (ketuk untuk buka)
- Panel kontrol: tarik/ketuk handle di panel bawah. Pengaturan LIQUID GLASS lewat tile "GLASS".
- Izin yang diminta saat dibuka: kamera, mikrofon, lokasi, foto/video, notifikasi.

## Build APK
- Android Studio: Open folder ▸ Build ▸ Build APK(s) → app/build/outputs/apk/debug/app-debug.apk
- GitHub: upload folder ke repo ▸ Actions ▸ Build APK ▸ Run workflow ▸ unduh artifact GlassCam-apk
