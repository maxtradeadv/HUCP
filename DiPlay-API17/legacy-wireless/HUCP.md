# DiPlay Wireless CM390 • 0.1.148-hu.6

[Unduh aplikasi ARMv7](DiPlay-Wireless-CM390-hu6.apk)

Aplikasi ini memakai MainActivity dan WiredService DiPlay Wireless API17 dengan penanganan Bluetooth USB, iAP2 dan proyeksi. Identitas aksesori MFi berizin diperlukan untuk proyeksi. APK ini tidak menyertakannya. Menu **Identitas MFi** memakai pemilih kredensial Android untuk identitas aksesori yang sudah disediakan oleh pihak berwenang. Dukungan penyedia kunci pada HU dan penerimaan oleh iPhone belum diuji.

1. Hentikan CM390 Diagnostic dan DiPlay lama agar satu aplikasi memegang adaptor USB. Jika perlu, cabut dan pasang kembali CM390.
2. Buka **DiPlay Wireless CM390**, tekan **Hubungkan**, lalu izinkan akses USB bila diminta. Jika aplikasi membuka koneksi otomatis setelah adaptor dicolok dan berhenti di pemeriksaan hotspot, tekan **Putuskan** lalu **Hubungkan** untuk memulai koneksi manual.
3. Di iPhone, buka **Pengaturan → Umum → CarPlay → DiPlay-HU**. Cocokkan kode pada kedua layar.
4. Untuk proyeksi, pilih **Mode jaringan → Hotspot HU** sebelum memulai, aktifkan hotspot HU, dan sambungkan Wi-Fi iPhone ke jaringan tersebut.
5. Jika muncul 0x06, tekan **Pasangkan ulang** dan lupakan DiPlay-HU di Bluetooth serta CarPlay iPhone. Tombol Kembali membuka panel dan **Diagnostik koneksi** saat proses berlangsung.

Tombol **Hubungkan** memulai penemuan pada adaptor keluarga Realtek RTL8761BU sebelum pemeriksaan hotspot. Setelah firmware dan profil CarPlay siap, layanan mengaktifkan *inquiry scan* dan *page scan* (HCI 0x03). Pada koneksi manual ini, iPhone memulai pemasangan dari menu CarPlay. Penyiapan jaringan berlangsung setelah kanal Bluetooth dan iAP2 terbuka. Koneksi otomatis dan pemulihan sesi tetap memakai urutan sebelumnya.

Paket id.hu.diplay.cm390 dapat memperbarui HU.5 dengan tanda tangan yang sama. Min dan target SDK 17, DEX 035, ARMv7, tanda tangan v1 dan v2. Hotspot menjadi pilihan awal pada ac8227l API 23. Perangkat fisik belum diuji.

## Build Linux

Gunakan JDK 21, Python 3.12, binutils, Zig 0.14.1, NDK r23c dan arsip resmi Opus 1.5.2. Atur DIPLAY_BUILD ke direktori output kosong. Jalankan dari legacy-wireless dengan variabel lokasi ZIG, SYSROOT, BUILTINS (libclang_rt.builtins-arm-android.a) dan OPUS_ARCHIVE.

```bash
args=(--src "$PWD" --out "$DIPLAY_BUILD/libs" --zig "$ZIG" --sysroot "$SYSROOT" --builtins "$BUILTINS")
python3 linux/build_hu_usb.py "${args[@]}"
python3 linux/build_hu_audio.py "${args[@]}" --archive "$OPUS_ARCHIVE"
bash linux/build_hu.sh
```

DIPLAY_TOOLCHAIN berisi android17.jar, bcprov.jar, bctls.jar dan bcutil.jar versi 1.79 serta subdirektori kotlin22 dengan Kotlin compiler embeddable 2.2.10, stdlib dan dependensinya. Atur DIPLAY_ANNOTATIONS ke annotations-24.0.1.jar, DIPLAY_R8 ke R8 8.11.18, DIPLAY_BUILD_TOOLS ke Android Build Tools 34 dan DIPLAY_RESOURCE_ANDROID_JAR ke platform 33. Gunakan variabel penandatanganan Android dari BUILD.md dengan keystore sendiri. Jangan sertakan kredensial dalam distribusi.
