# DiPlay Wireless HU • 0.1.148-id.3

Build Android Indonesia untuk memasangkan iPhone melalui UGREEN CM390. Modul ini memakai UsbBtBluetoothAdapter, UsbBtPairingAgent, LinkKeyStore, SDP dan RFCOMM dari sumber DiPlay-API17 wireless-v0.1.148. Nama pengumuman DiPlay-HU dan profil Bluetooth mengikuti hasil di HU 8227L. Kunci pasangan disimpan di data privat aplikasi.

## Pemasangan

1. Parkir kendaraan. Tutup aplikasi lain yang memakai dongle, cabut dan pasang kembali CM390. Instal APK sebagai pembaruan versi id.2.
2. Sambungkan iPhone ke hotspot HU. Biarkan pilihan hotspot dicentang agar Bluetooth dapat dimulai langsung. Mode ini memakai jaringan yang disiapkan secara manual. Opsi Wi-Fi Direct meminta pembuatan grup terpisah.
3. Tekan **Pasangkan**, izinkan USB, lalu pilih **DiPlay-HU** di Pengaturan > Umum > CarPlay pada iPhone dalam 120 detik. Pastikan kode enam digit sama sebelum mengonfirmasi di kedua layar.
4. Periksa jumlah pasangan tersimpan dan status enkripsi. Tautan RFCOMM dapat ditutup oleh iPhone setelah pairing. Tekan **Simpan log** untuk menyimpan log koneksi. Tombol **Stop** menutup koneksi.

## Cakupan

APK menangani pairing Bluetooth, penyimpanan pasangan, dan pembukaan kanal RFCOMM masuk. Integrasi sesi iAP2, autentikasi aksesori MFi dan proyeksi video/audio masih diperlukan untuk menampilkan CarPlay. Koneksi jaringan saja tidak menyelesaikan tahap tersebut.

## Build

Jalankan bash build.sh dari direktori hu-id dengan JDK 21, Gradle 8.9 melalui wrapper, Android SDK 33 dan Build Tools 34.0.0. Gradle mengompilasi sumber Bluetooth dari ../src dengan compiler Kotlin bawaan Gradle 8.9. Min SDK 21, target 28, Java 8 dan tanda tangan v1. Gunakan keystore yang sama untuk memperbarui APK. Lihat LICENSE di akar DiPlay-API17 untuk GPL-3.0 dan assets/Realtek.txt untuk firmware Realtek.
