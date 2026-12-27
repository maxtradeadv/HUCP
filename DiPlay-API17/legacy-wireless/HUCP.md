# DiPlay Wireless HU 0.1.148-hu.4

Varian ini memakai layar dan layanan koneksi asli DiPlay API17. Tombol **Hubungkan** memulai alur USB Bluetooth, Wi-Fi, RFCOMM, iAP2, autentikasi aksesori, dan proyeksi yang sudah ada di sumber upstream. Konfirmasi Bluetooth menampilkan enam digit untuk dicocokkan di kedua layar.

**Mode jaringan** menggunakan hotspot HU secara bawaan pada perangkat yang melaporkan ac8227l dan API 23. Mode ini mengikuti hasil pengujian 8227L, yang empat kali gagal membuat grup Wi-Fi Direct dengan status BUSY (2). Pengguna masih dapat memilih mode otomatis yang mengutamakan Wi-Fi Direct. Dalam mode hotspot, aktifkan hotspot HU dan sambungkan iPhone sebelum menekan **Hubungkan**.

Dari layar proses koneksi, tekan Kembali satu kali untuk membuka panel DiPlay. **Diagnostik koneksi** menampilkan VID/PID, izin USB, status EIR dan pemindaian, autentikasi dan enkripsi Bluetooth, RFCOMM, serta tahap Wi-Fi, iAP2 dan proyeksi dari layanan asli. Log dapat disalin atau disimpan tanpa ADB. Ekspor ini mengumpulkan metadata terstruktur dan tidak menyalin alamat Bluetooth, SSID, sandi, atau kunci.

## Percobaan setelah v3

Pada v3, log menunjukkan autentikasi Bluetooth berhasil, enkripsi aktif, dan RFCOMM terbuka. Versi v3 berhenti sebelum iAP2. HCI 0x06 pada percobaan ulang berarti PIN atau kunci pasangan tidak tersedia atau tidak cocok. Saat berpindah dari v3, putuskan dan tutup v3, lupakan nama HU di menu Bluetooth dan CarPlay iPhone, lalu cabut dan pasang kembali CM390 untuk mengawali pemasangan baru.

## Build

Gunakan alur build ARMv7 upstream di [BUILD.md](BUILD.md). Manifest mempertahankan min SDK dan target 17 agar perilaku izin dan hotspot dari upstream tetap sama. Paket memakai ID upstream `local.headunit.diplay.hybrid`, sehingga tanda tangan build harus cocok dengan APK upstream yang sudah terpasang jika ingin mengupdatenya. Varian ini hanya tersedia sebagai perubahan source. Proyeksi CarPlay membutuhkan identitas aksesori MFi yang berizin.
