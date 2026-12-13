# Keamanan PLA Store

PLA Store memegang izin instal dan menjadi gerbang semua aplikasi PLA,
jadi keamanannya dijaga berlapis. Daftar periksa ini adalah syarat
rilis: langkah "Daftar periksa keamanan MASVS" di workflow build
GAGAL bila ada yang dilanggar.

## Aturan yang dijaga

1. **Tanpa token di APK.** Toko mengunduh dari GitHub Releases publik
   tanpa token. Pemindaian pola rahasia (token GitHub/Telegram, kunci
   API, kunci privat, kata sandi tertulis) di CI menggagalkan build
   bila menemukan pola tertanam di kode.
2. **Backup dimatikan** (`allowBackup="false"`) dan lalu lintas HTTP
   jernih dimatikan (`usesCleartextTraffic="false"`). Data toko kecil
   dan bisa dibuat ulang dari katalog jarak jauh.
3. **Sidik jari kunci dipaku di aplikasi.** APK unduhan hanya dipasang
   bila semua penandatangannya bersidik jari SHA-256 kunci PLA resmi
   yang tertanam sebagai konstanta di kode — bukan dari katalog jarak
   jauh, supaya katalog yang diubah penyerang tidak bisa mengganti
   kunci resmi. Berlaku juga untuk update diri toko.
4. **Unduhan hanya dari GitHub Releases resmi** akun
   `anwarlutfi58-cmd` lewat HTTPS. URL katalog di luar pola itu
   ditolak sebelum mengunduh, dan pengalihan unduhan hanya boleh ke
   host unduhan resmi GitHub (`*.githubusercontent.com`).
5. **Paket dan versi dicocokkan.** Nama paket APK harus persis entri
   katalog dan versionCode APK tidak boleh lebih rendah dari katalog
   (anti penurunan versi), diperiksa sebelum memasang.
6. **Berkas unduhan sementara** disimpan di penyimpanan internal
   aplikasi (cacheDir) yang tidak bisa ditimpa aplikasi lain.
7. **Komponen exported seminimal mungkin.** Hanya MainActivity
   (launcher) yang exported; penerima status pemasangan tidak
   diekspor. CI gagal bila muncul komponen exported lain.
8. **Izin seminimal mungkin**, masing-masing beralasan tertulis di
   AndroidManifest.xml: INTERNET (katalog + unduhan),
   REQUEST_INSTALL_PACKAGES dan UPDATE_PACKAGES_WITHOUT_USER_ACTION
   (toko memasang aplikasi), POST_NOTIFICATIONS (pemberitahuan
   pembaruan), QUERY_ALL_PACKAGES (mendeteksi aplikasi katalog yang
   terpasang; tanpa ini tombol aplikasi baru salah berbunyi "Instal
   aplikasi"). CI gagal bila ada izin di luar daftar ini.
9. **Deteksi aplikasi terpasang dijaga CI**: QUERY_ALL_PACKAGES harus
   ada dan semua paket katalog tercakup `<queries>`.

## Sisa risiko yang jujur

- Keamanan katalog dan Release bergantung pada keamanan akun GitHub
  Lutfi (termasuk 2FA). Katalog yang diubah penyerang tetap tidak
  bisa memasang APK berkunci asing karena sidik jari dipaku, tetapi
  bisa menyembunyikan pembaruan atau menunjuk versi lama resmi.
- Kunci tanda tangan PLA adalah identitas semua aplikasi: hanya di
  Actions Secrets dan cadangan Lutfi, tidak pernah di repo/APK.
