# CM390 Diagnostic 1.1

Android 5.0+ (min API 21) • compile SDK 33 • target 28 • id.hu.cm390 • build uji lokal tanpa akses internet. Build memakai bytecode Java 8 dan signature APK v1 saja agar sejalan dengan APK LAF yang berhasil dipasang pada installer HU lama.
Gunakan saat parkir. Tutup paksa DiPlay, lepaskan adaptor Bluetooth USB lain, cabut lalu pasang CM390. Jangan pilih DiPlay sebagai aplikasi USB default selama tes.

1. Tekan Mulai tes tanpa mencentang firmware. Izinkan USB. Simpan log sebelum mengulang.
2. Bila muncul pesan ROM awal dan perangkat belum terlihat, ulangi dengan izin firmware. Jangan cabut saat transfer. Firmware dimuat ke RAM, tanpa operasi flash. Bila transfer gagal, cabut lalu pasang ulang sebelum tes berikutnya.
3. Saat hitung mundur, buka Pengaturan > Bluetooth pada iPhone. Cek juga dari Android atau PC jika ada. Catat apakah CM390-TEST terlihat dan simpan log. Jangan coba pairing. iOS dapat menyaring perangkat tanpa layanan. Aplikasi ini tidak menyediakan SDP, pairing, audio atau CarPlay.
4. Tekan Stop atau tunggu 120 detik. Setelah selesai cabut dan pasang ulang sebelum membuka DiPlay untuk mengembalikan kondisi awal. Jika aplikasi tertutup paksa saat tes, cabut dongle untuk menghentikan scan.

Scan 0x03 berarti kedua bit aktif saat dibaca, bukan bukti sinyal diterima. Wi-Fi Direct hanya diperiksa lewat deklarasi fitur Android. Simpan log menggunakan pemilih dokumen, atau folder eksternal aplikasi jika pemilih tidak tersedia. Log mencakup model, ID USB dan dua byte terakhir alamat Bluetooth.

## Build
Linux, JDK 17 atau lebih baru, Android SDK 33, dan Build Tools 34.0.0. Proyek memakai Android Gradle Plugin 8.7.3, tanpa AndroidX, target bytecode Java 8, min SDK 21, target SDK 28, serta tanda tangan v1-only. Jalankan dari direktori ini:

```sh
export ANDROID_SDK_ROOT=/path/to/Android/Sdk
export JAVA_HOME=/path/to/jdk-17
export PATH="$JAVA_HOME/bin:$PATH"
bash build.sh
```

Gradle memakai debug keystore lokal (`~/.android/debug.keystore`). Simpan file itu agar build berikutnya dapat memperbarui aplikasi yang sama; jangan commit atau membagikan keystore. Output ada di `../CM390.apk`. Pemeriksaan akhir harus menampilkan `Verified using v1 scheme: true` dan v2/v3/v4 `false`.

APK backup 1.0 memakai min API 26, compile SDK 28, tanda tangan v1+v2, dan keystore tes sementara yang sudah tidak tersedia. APK 1.1 dinaikkan ke versionCode 2 dan memakai konfigurasi kompatibilitas LAF. Jika ada instalasi 1.0 dengan sertifikat lama, uninstall versi itu sebelum mencoba APK baru.

Manual https://fccid.io/2AQI5-CM390/User-Manual/User-Manual-5300600 menyebut RTL8761BUV. Profil rtl8761bu diperiksa berdasarkan HCI, tidak mendeteksi tulisan pada chip. Aset biner asli Realtek dan rujukan profil dari https://github.com/hange3514/DiPlay-API17/tree/wireless-v0.1.148/legacy-wireless (lihat app/src/main/assets/Realtek.txt). Jangan mengganti aset karena parser khusus untuk dua entri di berkas ini.
