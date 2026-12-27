# DiPlay Wireless • Uji HU Indonesia

Modifikasi HUCP atas sumber hange3514/DiPlay-API17 wireless-v0.1.148 (2ecbc7d), GPL-3.0. Lisensi dan atribusi ada di direktori utama DiPlay-API17. Edisi diagnostik ini memakai detektor CM390 1.2 dan data penemuan dari UsbBtIdentity.kt. APK hanya menguji visibilitas dan Wi-Fi Direct. Pairing, autentikasi MFi dan proyeksi CarPlay belum tersedia.

1. Saat parkir, tutup DiPlay dan CM390 Diagnostic. Matikan hotspot HU, aktifkan Wi-Fi dan lokasi. Cabut dan pasang kembali CM390.
2. Buka DiPlay Wireless • Uji HU. Firmware sementara diaktifkan secara bawaan untuk ROM yang cocok. Ketuk Mulai tes, izinkan USB dan lokasi.
3. Selama 120 detik, periksa nama DiPlay-HU pada Pengaturan > Umum > CarPlay dan Bluetooth di iPhone. Catat di menu mana nama muncul. Jangan pasangkan.
4. Tunggu selesai atau tekan Stop setelah firmware selesai dimuat. Tekan Simpan log. Catat jika grup Wi-Fi Direct gagal terbentuk. Cabut adaptor setelah tes.

API minimum 21, target 28, compile SDK 33, Java 8, v1. Jalankan bash build.sh dengan JDK 17 atau 21 dan Android SDK 33 serta Build Tools 34.0.0. Output di ../DiPlay-HU-ID.apk. Aset profil sudah disertakan. Untuk membuat ulang dari sumber upstream, gunakan bash generate-eir.sh dengan Kotlin 1.9.23.
