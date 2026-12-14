package id.pla.store

/**
 * Panduan alur lanjutan (advanced flow) Bahasa Indonesia.
 *
 * Keputusan Lutfi Anwar 14 Des 2026: PLA Store mandiri penuh, tidak
 * membayar dan tidak mendaftar ke Google. Mulai gelombang 1 Maret
 * 2027, HP bersertifikat Google memblokir instal/update aplikasi dari
 * pengembang yang belum terverifikasi Google, kecuali pengguna
 * menyelesaikan alur lanjutan ini sekali per HP. Panduan ini disiapkan
 * jauh sebelum gelombang itu tiba, ditulis sederhana untuk pengguna
 * tunanetra TalkBack/CSR. Isi murni data supaya bisa diuji unit.
 */
object PanduanPemasangan {

    const val JUDUL_LAYAR = "Panduan pemasangan"
    const val JUDUL_PANDUAN = "Memasang aplikasi PLA bila Google memblokir"

    data class Bagian(
        val judul: String,
        val langkah: List<String>,
        val bernomor: Boolean = false
    )

    val bagian: List<Bagian> = listOf(
        Bagian(
            judul = "Kenapa ada blokir ini",
            langkah = listOf(
                "Blokir ini dari Google, bukan dari Android. Android " +
                    "sendiri tidak menolak aplikasi dari mana pun.",
                "Mulai 1 Maret 2027, Google memblokir pemasangan dan " +
                    "pembaruan aplikasi dari pengembang yang belum " +
                    "terdaftar ke Google, di HP yang memakai layanan Google.",
                "Aplikasi PLA yang sudah terpasang tidak dihapus dan " +
                    "tetap bisa dipakai. Yang berhenti hanya memasang " +
                    "baru dan memperbarui.",
                "Jalan resminya untuk pengguna adalah alur lanjutan " +
                    "di bawah ini. Cukup dilakukan sekali untuk satu HP, " +
                    "sesudah itu memasang dan memperbarui dari PLA Store " +
                    "berjalan lagi seperti biasa."
            )
        ),
        Bagian(
            judul = "Peringatan keamanan, baca dulu",
            langkah = listOf(
                "Hanya lakukan panduan ini untuk aplikasi yang benar-" +
                    "benar Anda kenal, seperti aplikasi PLA dari toko ini.",
                "Jangan pernah menyalakan pengaturan ini karena " +
                    "diarahkan orang asing lewat telepon, pesan, atau " +
                    "chat. Penipu bisa memanfaatkannya untuk memasang " +
                    "aplikasi jahat.",
                "Bila ada yang menyuruh Anda melakukan ini sambil " +
                    "mengancam atau terburu-buru, berhenti. Itu tanda penipuan.",
                "Bila ragu, tanyakan dulu ke keluarga atau orang yang " +
                    "Anda percaya sebelum melanjutkan."
            )
        ),
        Bagian(
            judul = "Langkah-langkahnya",
            bernomor = true,
            langkah = listOf(
                "Buka Pengaturan HP, masuk ke Tentang ponsel, lalu " +
                    "ketuk Nomor bentukan 7 kali berturut-turut sampai " +
                    "muncul tulisan Anda sudah menjadi pengembang. " +
                    "Bila diminta PIN atau pola, masukkan kunci layar Anda.",
                "Letak Nomor bentukan bisa sedikit beda per merek. " +
                    "Samsung: Pengaturan, Tentang ponsel, Informasi " +
                    "perangkat lunak, Nomor bentukan. Xiaomi: Pengaturan, " +
                    "Tentang ponsel, ketuk Versi MIUI atau HyperOS 7 kali. " +
                    "Oppo dan Realme: Pengaturan, Tentang perangkat, " +
                    "Versi, Nomor bentukan. vivo: Pengaturan, Tentang " +
                    "ponsel, Versi perangkat lunak.",
                "Kembali ke Pengaturan, lalu buka Opsi pengembang. " +
                    "Umumnya di Pengaturan, Sistem, Opsi pengembang. " +
                    "Samsung: Opsi pengembang ada di daftar Pengaturan " +
                    "paling bawah. Xiaomi: Pengaturan, Setelan tambahan, " +
                    "Opsi pengembang.",
                "Di Opsi pengembang, nyalakan Izinkan aplikasi dari " +
                    "pengembang yang belum terverifikasi. Nama Inggrisnya " +
                    "Allow apps from unverified developers.",
                "Ikuti layar yang muncul. Anda akan diminta " +
                    "mengonfirmasi bahwa Anda tidak sedang diarahkan " +
                    "penipu, lalu memasukkan kunci layar. Baca " +
                    "baik-baik sebelum menyetujui.",
                "Restart HP Anda, lalu buka kuncinya lagi seperti biasa.",
                "Tunggu 24 jam. Selama menunggu, pemasangan aplikasi " +
                    "baru memang belum bisa. Catat jam Anda mulai " +
                    "menunggu supaya tidak lupa. Aplikasi yang sudah " +
                    "terpasang tetap bisa dipakai selama menunggu.",
                "Sesudah 24 jam, kembali ke Opsi pengembang dan " +
                    "konfirmasi lagi dengan PIN, sidik jari, atau wajah.",
                "Pilih Selamanya, nama Inggrisnya indefinitely, " +
                    "supaya cukup sekali dan tidak perlu mengulang. " +
                    "Jangan pilih 7 hari, karena sesudah 7 hari Anda " +
                    "harus mengulang penantian 24 jam lagi.",
                "Selesai. Sekarang pasang atau perbarui aplikasi dari " +
                    "PLA Store seperti biasa. Bila muncul peringatan, " +
                    "ketuk Tetap instal, nama Inggrisnya Install anyway."
            )
        ),
        Bagian(
            judul = "Bila kesulitan",
            langkah = listOf(
                "Minta bantuan keluarga atau teknisi yang Anda percaya " +
                    "untuk mendampingi langkah-langkah di atas. Layarnya " +
                    "terbaca pembaca layar, jadi bisa dilakukan sendiri " +
                    "dengan sabar.",
                "Keluarga atau teknisi yang punya komputer juga bisa " +
                    "memasang aplikasi lewat kabel dengan cara ADB. Cara " +
                    "itu bebas dari blokir ini dan tanpa menunggu 24 jam.",
                "Panduan ini disiapkan jauh sebelum 1 Maret 2027. " +
                    "Bila blokirnya belum muncul di HP Anda, tidak perlu " +
                    "melakukan apa pun sekarang."
            )
        )
    )

    /** Seluruh teks panduan, untuk pemeriksaan uji. */
    fun semuaTeks(): String =
        (listOf(JUDUL_LAYAR, JUDUL_PANDUAN) +
            bagian.flatMap { listOf(it.judul) + it.langkah })
            .joinToString("\n")
}
