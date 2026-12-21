# CM390 Diagnostic 1.0

Android 8.0+ • target 28 • id.hu.cm390 • build uji lokal tanpa akses internet.
Gunakan saat parkir. Tutup paksa DiPlay, lepaskan adaptor Bluetooth USB lain, cabut lalu pasang CM390. Jangan pilih DiPlay sebagai aplikasi USB default selama tes.

1. Tekan Mulai tes tanpa mencentang firmware. Izinkan USB. Simpan log sebelum mengulang.
2. Bila muncul pesan ROM awal dan perangkat belum terlihat, ulangi dengan izin firmware. Jangan cabut saat transfer. Firmware dimuat ke RAM, tanpa operasi flash. Bila transfer gagal, cabut lalu pasang ulang sebelum tes berikutnya.
3. Saat hitung mundur, buka Pengaturan > Bluetooth pada iPhone. Cek juga dari Android atau PC jika ada. Catat apakah CM390-TEST terlihat dan simpan log. Jangan coba pairing. iOS dapat menyaring perangkat tanpa layanan. Aplikasi ini tidak menyediakan SDP, pairing, audio atau CarPlay.
4. Tekan Stop atau tunggu 120 detik. Setelah selesai cabut dan pasang ulang sebelum membuka DiPlay untuk mengembalikan kondisi awal. Jika aplikasi tertutup paksa saat tes, cabut dongle untuk menghentikan scan.

Scan 0x03 berarti kedua bit aktif saat dibaca, bukan bukti sinyal diterima. Wi-Fi Direct hanya diperiksa lewat deklarasi fitur Android. Simpan log menggunakan pemilih dokumen, atau folder eksternal aplikasi jika pemilih tidak tersedia. Log mencakup model, ID USB dan dua byte terakhir alamat Bluetooth.

## Build
Linux, JDK 17, Android SDK. Jalankan dari direktori ini dengan bash build.sh setelah mengatur BT ke direktori Build Tools 34.0.0, JAR ke platforms/android-28/android.jar dan KEY ke lokasi baru untuk kunci tes lokal. Gunakan hanya kunci tes. Output ../CM390.apk. Alternatif compiler ECJ 3.38 di /tmp/sdk/ecj.jar.

Manual https://fccid.io/2AQI5-CM390/User-Manual/User-Manual-5300600 menyebut RTL8761BUV. Profil rtl8761bu diperiksa berdasarkan HCI, tidak mendeteksi tulisan pada chip. Aset biner asli Realtek dan rujukan profil dari https://github.com/hange3514/DiPlay-API17/tree/wireless-v0.1.148/legacy-wireless (lihat assets/Realtek.txt). Jangan mengganti aset karena parser khusus untuk dua entri di berkas ini.
