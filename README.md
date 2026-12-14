# PLA Store

Toko aplikasi khusus untuk aplikasi-aplikasi Lutfi Anwar di GitHub.
Pengguna membuka toko ini untuk menginstal dan memperbarui aplikasi,
tanpa dikirimi APK satu-satu lewat chat.

## Cara kerja

- **Tanpa token.** Sumber unduhan adalah aset GitHub Releases repo publik
  masing-masing aplikasi.
- **Katalog** dibaca dari `katalog.json` di repo ini
  (raw.githubusercontent, tanpa autentikasi). Tiap aplikasi berisi nama,
  package, catatan perubahan Bahasa Indonesia berpola
  "X update kali ini: ...", dan daftar varian berkas.
- **Varian 32-bit/64-bit** berlabel jelas; toko mengenali jenis HP
  pengguna (memori cerdas: deteksi ABI + mengingat varian terakhir yang
  berhasil terpasang) dan menyajikan berkas yang tepat otomatis.
  Bila varian untuk HP pengguna belum ada, toko menyatakannya terus
  terang dan tidak menawarkan berkas yang gagal pasang.
- **Kata tombol persis:** belum terpasang = "Instal aplikasi",
  terpasang + ada versi baru = "Perbarui aplikasi",
  terpasang + terbaru = "Buka" dengan keterangan "Sudah terbaru".
  Di baris beranda tombol pil tampil pendek ("Instal"/"Perbarui"/"Buka")
  seperti toko aplikasi besar, tetapi label pembaca layarnya tetap
  kata persis itu ditambah nama aplikasi; di halaman detail tombol
  utama tampil kata persisnya. Label keadaan yang sama diumumkan
  pembaca layar pada baris aplikasi.
- **Kemajuan unduhan transparan:** persen, MB terunduh dari total MB,
  durasi berjalan, perkiraan sisa waktu, dan kecepatan — angka nyata.
  Pengumuman suara pada tonggak 25% dan saat selesai. Ada tombol Batal
  yang benar-benar membatalkan unduhan.
- **Keamanan tanda tangan:** APK hanya dipasang bila sidik jari SHA-256
  sertifikatnya persis kunci PLA resmi
  `3C:F4:FF:F1:73:AF:5E:17:D9:F3:18:F3:B8:71:E0:56:22:7B:A1:CA:BA:54:3F:EF:25:E7:A3:51:E1:13:C2:8F`.
  Pemasangan memakai PackageInstaller Session (sumber paket STORE).
- **Versi naik otomatis:** versionCode = 10000 + nomor run GitHub
  Actions, versionName = 1.0.<nomor run>.
- **Pemeriksaan berkala** tiap 12 jam dengan notifikasi Bahasa Indonesia
  bila ada pembaruan.

Aplikasi yang rilis resminya belum diterbitkan ditandai
`belum_diterbitkan` di katalog dan dinyatakan apa adanya di toko.

PLA Pembaca Layar sengaja belum dimasukkan ke katalog atas perintah
Lutfi (11 Desember 2026) sampai beliau sendiri mengizinkannya.

## Build

Hanya lewat GitHub Actions (satu workflow, satu artefak `PLA-Store`).
Tanda tangan memakai kunci PLA yang sama dengan aplikasi PLA lain,
dari Actions Secrets `PLA_KEYSTORE_BASE64`, `PLA_KEYSTORE_PASSWORD`,
`PLA_KEY_ALIAS`, `PLA_KEY_PASSWORD`. Workflow gagal keras bila secret
kosong dan memeriksa sidik jari APK sebelum mengunggah artefak.

Tampilan profesional sekelas WhatsApp/Play Store dengan sistem desain
PLA bersama (`id.pla.design.PlaDesign`, sama persis dengan PLA
Installer): Compose Material 3, token warna terang/gelap mengikuti
sistem, beranda langsung daftar aplikasi, baris seragam (ikon huruf,
nama satu baris, keterangan satu baris pudar, tombol pil kecil di
kanan, pemisah garis rambut), teks layar kerja pendek, penjelasan
panjang di Bantuan. Catatan perubahan ("Yang baru") punya halaman
detail tersendiri, dibuka dengan mengetuk baris aplikasi, supaya
tidak memenuhi daftar utama maupun layar unduhan.
Angka kemajuan unduhan tetap lengkap dan transparan, dan label
pembaca layar tetap lengkap walau teks tampilnya sedikit: satu baris
satu perhentian pembaca layar dengan pengumuman utuh pendek.
