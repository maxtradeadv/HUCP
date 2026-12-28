# DiPlay Wireless CM390 • 0.1.148-hu.5

[Unduh aplikasi ARMv7](DiPlay-Wireless-CM390-hu5.apk)

Aplikasi ini memakai MainActivity dan WiredService DiPlay Wireless API17 dengan penanganan Bluetooth USB, iAP2 dan proyeksi. Identitas aksesori MFi berizin diperlukan untuk proyeksi. APK ini tidak menyertakannya. Menu **Identitas MFi** memakai pemilih kredensial Android untuk identitas aksesori yang sudah disediakan oleh pihak berwenang. Dukungan penyedia kunci pada HU dan penerimaan oleh iPhone belum diuji.

1. Hentikan CM390 Diagnostic dan DiPlay lama. Lupakan DiPlay-HU di Bluetooth dan CarPlay iPhone jika tersimpan.
2. Aktifkan hotspot HU dan sambungkan Wi-Fi iPhone. Pasang CM390 lalu izinkan akses USB untuk **DiPlay Wireless CM390**.
3. Pilih **Mode jaringan → Hotspot HU** lalu **Hubungkan**. Buka Pengaturan → Umum → CarPlay → DiPlay-HU di iPhone. Konfirmasi hanya jika kedua kode sama.
4. Jika muncul 0x06, gunakan **Pasangkan ulang** untuk menghapus pasangan Bluetooth yang bermasalah, lalu lupakan juga di iPhone. Tombol Kembali membuka panel saat proses berlangsung.

Paket id.hu.diplay.cm390 terpisah dari build 0.1.117 dan id.3. Min dan target SDK 17, DEX 035, tanda tangan pengujian v1 dan v2. Belum diuji di HU fisik. Hotspot menjadi pilihan awal pada ac8227l API 23.

## Build Linux

Gunakan JDK 21, Python 3.12, binutils, Zig 0.14.1, NDK r23c dan arsip resmi Opus 1.5.2. Atur DIPLAY_BUILD ke direktori output kosong. Jalankan dari legacy-wireless dengan variabel lokasi ZIG, SYSROOT, BUILTINS (libclang_rt.builtins-arm-android.a) dan OPUS_ARCHIVE.

```bash
args=(--src "$PWD" --out "$DIPLAY_BUILD/libs" --zig "$ZIG" --sysroot "$SYSROOT" --builtins "$BUILTINS")
python3 linux/build_hu_usb.py "${args[@]}"
python3 linux/build_hu_audio.py "${args[@]}" --archive "$OPUS_ARCHIVE"
bash linux/build_hu.sh
```

DIPLAY_TOOLCHAIN berisi android17.jar, bcprov.jar, bctls.jar dan bcutil.jar versi 1.79 serta subdirektori kotlin22 dengan Kotlin compiler embeddable 2.2.10, stdlib dan dependensinya. Atur DIPLAY_ANNOTATIONS ke annotations-24.0.1.jar, DIPLAY_R8 ke R8 8.11.18, DIPLAY_BUILD_TOOLS ke Android Build Tools 34 dan DIPLAY_RESOURCE_ANDROID_JAR ke platform 33. Gunakan variabel penandatanganan Android dari BUILD.md dengan keystore sendiri. Jangan sertakan kredensial dalam distribusi.
