# DiPlay Wireless • Uji HU Indonesia

Modifikasi HUCP atas sumber hange3514/DiPlay-API17 wireless-v0.1.148 (2ecbc7d), GPL-3.0. Lisensi dan atribusi ada di direktori utama DiPlay-API17. Edisi diagnostik ini memakai detektor CM390 1.2 dan data penemuan dari UsbBtIdentity.kt. APK hanya menguji visibilitas dan Wi-Fi Direct. Pairing, autentikasi MFi dan proyeksi CarPlay belum tersedia.

Empat log dari HU 8227L (API 23) mencatat `BUSY (2)` saat membuat grup Wi-Fi Direct. Profil Bluetooth berfungsi dan nama DiPlay-HU terlihat di CarPlay. Mode hotspot menguji akses jaringan lokal secara terpisah.

1. Saat parkir, tutup DiPlay dan CM390 Diagnostic. Cabut-pasang CM390.
2. Nyalakan hotspot HU dan sambungkan iPhone melalui Pengaturan > Wi-Fi. Biarkan pilihan **Uji hotspot HU** aktif di aplikasi.
3. Tekan **Mulai tes** dan izinkan USB. Selama tes, buka alamat `http://…:8765/uji` yang muncul di log menggunakan Safari pada iPhone. Respons halaman dan pesan **permintaan /uji diterima** mengonfirmasi akses lokal. Cek nama DiPlay-HU di Pengaturan > Umum > CarPlay secara terpisah.
4. Tekan **Stop**, lalu **Simpan log**. Cabut adaptor setelah tes, terutama kalau reset USB gagal.
5. Untuk menguji Wi-Fi Direct, matikan hotspot HU, aktifkan Wi-Fi dan lokasi, lalu hilangkan centang **Uji hotspot HU** sebelum memulai tes baru.

API minimum 21, target 28, compile SDK 33, Java 8, v1. Jalankan bash build.sh dengan JDK 17 atau 21 dan Android SDK 33 serta Build Tools 34.0.0. Output di ../DiPlay-HU-ID.apk. Aset profil sudah disertakan. Untuk membuat ulang dari sumber upstream, gunakan bash generate-eir.sh dengan Kotlin 1.9.23.
