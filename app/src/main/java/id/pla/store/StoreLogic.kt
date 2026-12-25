package id.pla.store

import kotlin.math.roundToLong

/**
 * Logika murni PLA Store: parsing manifes katalog, pemilihan varian
 * 32-bit/64-bit, perbandingan versi, kata tombol per keadaan,
 * pemeriksaan sidik jari, dan teks kemajuan unduhan.
 * Tidak bergantung pada Android agar bisa diuji unit di komputer.
 */

data class Varian(
    val label: String,
    val abi: String,
    val repo: String,
    val status: String,
    val versionName: String,
    val versionCode: Long,
    val ukuranByte: Long,
    val url: String,
    /** SHA-256 berkas APK dari katalog; wajib cocok sebelum pasang. */
    val sha256: String = ""
) {
    val sudahTerbit: Boolean get() = status == "terbit" && url.isNotBlank()
}

data class Aplikasi(
    val nama: String,
    val packageName: String,
    val repo: String,
    val catatan: String,
    val ikonUrl: String,
    val varian: List<Varian>,
    /** Kelompok ala Play Store, mis. "Game"; kosong = katalog lama. */
    val kategori: String = "",
    /**
     * Deskripsi panjang ala Play Store (opsional, katalog lama
     * tanpa field ini tetap terbaca). Paragraf dipisah baris
     * kosong; baris diawali "## " adalah judul bagian.
     */
    val deskripsi: String = ""
)

/** Satu blok deskripsi: judul bagian atau satu paragraf utuh. */
sealed class BlokDeskripsi {
    data class Judul(val teks: String) : BlokDeskripsi()
    data class Paragraf(val teks: String) : BlokDeskripsi()
}

data class Katalog(
    val versiKatalog: Int,
    val diperbarui: String,
    val sidikJariWajib: String,
    val aplikasi: List<Aplikasi>,
    /**
     * Tempat tanda tangan katalog (Ed25519) yang akan datang.
     * Masih kosong: kunci katalog baru menunggu keputusan Bos,
     * katalog saat ini BELUM bertanda tangan.
     */
    val tandaTangan: String = ""
)

/** Rilis PLA Store terbaru dari GitHub Releases repo pla-store. */
data class RilisToko(
    val versionName: String,
    val versionCode: Long,
    val ukuranByte: Long,
    val url: String,
    /** SHA-256 berkas APK; dari katalog atau digest aset GitHub. */
    val sha256: String = ""
)

enum class Keadaan {
    BELUM_TERBIT,
    TIDAK_TERSEDIA_UNTUK_HP_INI,
    BELUM_TERPASANG,
    ADA_PEMBARUAN,
    SUDAH_TERBARU
}

object StoreLogic {

    const val SIDIK_JARI_PLA =
        "3C:F4:FF:F1:73:AF:5E:17:D9:F3:18:F3:B8:71:E0:56:22:7B:A1:CA:BA:54:3F:EF:25:E7:A3:51:E1:13:C2:8F"

    /**
     * Kunci publik katalog bertanda tangan yang akan datang.
     * Sengaja kosong: kunci katalog baru adalah keputusan Bos.
     * Selama kosong, tanda tangan katalog tidak diklaim ada;
     * pertahanan katalog adalah anti-rollback + hash berkas +
     * sidik jari kunci aplikasi yang dipaku di atas.
     */
    const val KUNCI_PUBLIK_KATALOG_PLA = ""

    // ---------- Anti-rollback katalog ----------

    /**
     * Katalog hanya diterima bila versinya tidak lebih rendah dari
     * versi tertinggi yang pernah diterima HP ini. Katalog lama
     * yang disajikan ulang (rollback) ditolak, supaya pembaruan
     * tidak bisa disembunyikan dan aplikasi tidak diturunkan ke
     * versi lama yang rentan.
     */
    fun katalogDiterima(versiKatalog: Int, versiTertinggiPernahDiterima: Int): Boolean =
        versiKatalog > 0 && versiKatalog >= versiTertinggiPernahDiterima

    // ---------- Hash berkas APK ----------

    /** SHA-256 sah adalah 64 aksara heksadesimal. */
    fun sha256Sah(sha256: String): Boolean =
        Regex("[0-9a-fA-F]{64}").matches(sha256.trim())

    /**
     * Berkas hanya layak pasang bila hash-nya persis hash katalog.
     * Hash katalog kosong atau tidak sah berarti tolak: tanpa
     * hash tidak ada bukti berkas ini yang dijanjikan katalog.
     */
    fun sha256Cocok(sha256Katalog: String, sha256Berkas: String?): Boolean =
        sha256Sah(sha256Katalog) && sha256Berkas != null &&
            sha256Katalog.trim().equals(sha256Berkas.trim(), ignoreCase = true)

    // ---------- Urutan daftar dan keadaan terpasang ----------

    /**
     * Urutan daftar beranda. PLA Store hanya menonjol di paling
     * atas bila memang ada pembaruannya; sesudah diperbarui ia
     * kembali ke tempat biasa menurut abjad seperti aplikasi
     * lain, tidak nongkrong di atas daftar.
     */
    fun urutkanDaftar(
        aplikasi: List<Aplikasi>,
        pembaruanTokoTersedia: Boolean
    ): List<Aplikasi> {
        // Permintaan Bos: PLA Store hanya muncul di daftar bila
        // ada pembaruan. Sudah diperbarui berarti menghilang dari
        // daftar, seperti aplikasi yang sudah terpasang di toko
        // besar. Versi terpasang tetap terdengar di Bantuan.
        // Urutan daftar tetap urutan katalog seperti versi rapi
        // sebelumnya, tidak diacak abjad.
        if (!pembaruanTokoTersedia) {
            return aplikasi.filter { it.packageName != "id.pla.store" }
        }
        val toko = aplikasi.firstOrNull { it.packageName == "id.pla.store" }
            ?: return aplikasi
        return listOf(toko) + aplikasi.filter { it.packageName != "id.pla.store" }
    }

    /**
     * Kategori sah PLA Store ala Google Play Store (perintah Bos
     * 16 Des 2026): game ya game, aplikasi biasa ya biasa, media
     * sosial sendiri, supaya orang tidak bingung. "Media Sosial"
     * sudah disiapkan di sini; kelompoknya baru tampil bila ada
     * aplikasinya.
     */
    val KATEGORI_SAH = listOf(
        "Game",
        "Musik dan Audio",
        "Islami",
        "Media Sosial",
        "Alat Bantu",
        "Aksesibilitas"
    )

    /** Kelompok cadangan katalog lama/tidak dikenal, tidak hilang. */
    const val KATEGORI_LAINNYA = "Lainnya"

    /**
     * Mengelompokkan daftar beranda per kategori. Urutan kelompok
     * mengikuti kemunculan pertama di katalog dan urutan aplikasi
     * di dalam kelompok tetap urutan katalog, jadi tatanan yang
     * sudah disukai Bos tidak diacak. Kelompok kosong (mis. Media
     * Sosial sebelum ada aplikasinya) tidak ikut tampil.
     */
    fun kelompokkan(
        aplikasi: List<Aplikasi>
    ): List<Pair<String, List<Aplikasi>>> {
        val kelompok = LinkedHashMap<String, MutableList<Aplikasi>>()
        for (app in aplikasi) {
            val kategori = app.kategori.trim()
                .takeIf { it in KATEGORI_SAH } ?: KATEGORI_LAINNYA
            kelompok.getOrPut(kategori) { mutableListOf() }.add(app)
        }
        // "Lainnya" selalu paling bawah.
        val lainnya = kelompok.remove(KATEGORI_LAINNYA)
        val hasil = kelompok.entries.map { it.key to it.value.toList() }
        return if (lainnya.isNullOrEmpty()) hasil
        else hasil + (KATEGORI_LAINNYA to lainnya.toList())
    }

    /** Kategori ternormalisasi satu aplikasi, sama seperti kelompokkan. */
    fun kategoriAplikasi(aplikasi: Aplikasi): String =
        aplikasi.kategori.trim()
            .takeIf { it in KATEGORI_SAH } ?: KATEGORI_LAINNYA

    /**
     * Isi satu halaman kelompok: hanya aplikasi kelompok itu,
     * urutan relatif tetap urutan katalog. Kelompok lain tidak
     * ikut terbawa, seperti menu WhatsApp yang sendiri-sendiri
     * (koreksi Bos 17 Des 2026).
     */
    fun isiKelompok(
        aplikasi: List<Aplikasi>,
        kategori: String
    ): List<Aplikasi> =
        aplikasi.filter { kategoriAplikasi(it) == kategori }

    /** Satu baris menu kelompok di beranda. */
    data class MenuKelompok(
        val kategori: String,
        val daftar: List<Aplikasi>,
        val jumlahPembaruan: Int
    ) {
        val jumlah: Int get() = daftar.size
    }

    /**
     * Menu kelompok beranda: satu baris satu kelompok, kelompok
     * kosong (Media Sosial selagi belum ada isinya, Lainnya bila
     * tidak ada aplikasi asing) tidak tampil. [paketAdaPembaruan]
     * adalah paket yang jujur ada pembaruannya dari perbandingan
     * katalog vs terpasang, supaya baris kelompok bisa
     * menyebutkannya dan pembaruan tetap mudah diketahui.
     */
    fun menuKelompok(
        aplikasi: List<Aplikasi>,
        paketAdaPembaruan: Set<String> = emptySet()
    ): List<MenuKelompok> =
        kelompokkan(aplikasi).map { (kategori, daftar) ->
            MenuKelompok(
                kategori = kategori,
                daftar = daftar,
                jumlahPembaruan = daftar.count {
                    it.packageName in paketAdaPembaruan
                }
            )
        }

    /**
     * Keterangan baris menu kelompok, terbaca satu kali sesudah
     * nama kelompoknya: jumlah aplikasi, dan jumlah pembaruan
     * bila ada. Contoh: "1 aplikasi", "4 aplikasi, 2 ada
     * pembaruan".
     */
    fun keteranganMenuKelompok(
        jumlah: Int,
        jumlahPembaruan: Int
    ): String = buildString {
        append("$jumlah aplikasi")
        if (jumlahPembaruan > 0) {
            append(", $jumlahPembaruan ada pembaruan")
        }
    }

    /**
     * Keadaan versi terpasang yang tinggal di daftar/detail dan
     * bisa didengar kapan saja, bukan pengumuman sekali lewat.
     * [sudahDiperbaruiKeVersi] adalah penanda persisten sesudah
     * PLA Store memperbarui dirinya ke versi yang kini terpasang.
     */
    fun teksKeadaanTerpasang(
        namaVersiTerpasang: String?,
        keadaan: Keadaan,
        sudahDiperbaruiKeVersi: String? = null
    ): String = when {
        keadaan == Keadaan.SUDAH_TERBARU &&
            !namaVersiTerpasang.isNullOrBlank() &&
            sudahDiperbaruiKeVersi == namaVersiTerpasang ->
            "Sudah diperbarui"
        keadaan == Keadaan.SUDAH_TERBARU -> "Terpasang"
        else -> keteranganKeadaan(keadaan)
    }

    /**
     * Catatan "Yang baru" tampil UTUH, tidak pernah dipotong di
     * tengah kalimat (keluhan Lutfi 15 Des 2026: catatan terpotong
     * "...ditambah me..."). Halaman detail bisa digulir, jadi teks
     * lengkap aman ditampilkan dan dibacakan satu kali.
     */
    fun catatanYangBaru(catatan: String): String =
        catatan.trim().ifBlank { "Belum ada catatan pembaruan." }

    /**
     * Memisah deskripsi panjang per bagian/paragraf ala Play Store
     * (perintah Lutfi 18 Des 2026: dipisah-pisah supaya pengguna
     * tidak merasa kepotong saat membaca). Aturan penulis katalog:
     * baris kosong memisah paragraf; baris diawali "## " adalah
     * judul bagian; baris tunggal di dalam paragraf digabung dengan
     * spasi; baris diawali "- " menjadi paragraf butir tersendiri.
     * Paragraf kosong ganda dibuang. Teks tidak pernah dipotong.
     */
    fun pisahDeskripsi(deskripsi: String): List<BlokDeskripsi> {
        val hasil = mutableListOf<BlokDeskripsi>()
        val berjalan = mutableListOf<String>()
        fun tutupParagraf() {
            if (berjalan.isNotEmpty()) {
                hasil.add(
                    BlokDeskripsi.Paragraf(
                        berjalan.joinToString(" ").trim()
                    )
                )
                berjalan.clear()
            }
        }
        for (barisMentah in deskripsi.replace("\r\n", "\n").split("\n")) {
            val baris = barisMentah.trim()
            when {
                baris.isBlank() -> tutupParagraf()
                baris.startsWith("## ") -> {
                    tutupParagraf()
                    val judul = baris.removePrefix("## ").trim()
                    if (judul.isNotBlank()) {
                        hasil.add(BlokDeskripsi.Judul(judul))
                    }
                }
                baris.startsWith("- ") -> {
                    tutupParagraf()
                    hasil.add(BlokDeskripsi.Paragraf(baris))
                }
                else -> berjalan.add(baris)
            }
        }
        tutupParagraf()
        return hasil
    }

    /** Batas ringkasan awal deskripsi sebelum "Baca selengkapnya". */
    const val MAKS_BLOK_RINGKASAN = 3
    const val MAKS_HURUF_RINGKASAN = 600

    /**
     * Deskripsi sangat panjang: tampilkan ringkasan awal lalu
     * tombol "Baca selengkapnya" (pola Play Store), bukan ellipsis
     * di tengah kalimat. Pendek: tampil utuh tanpa tombol.
     */
    fun deskripsiPerluSelengkapnya(blok: List<BlokDeskripsi>): Boolean {
        if (blok.size <= MAKS_BLOK_RINGKASAN) return false
        val huruf = blok.sumOf {
            when (it) {
                is BlokDeskripsi.Judul -> it.teks.length
                is BlokDeskripsi.Paragraf -> it.teks.length
            }
        }
        return huruf > MAKS_HURUF_RINGKASAN
    }

    /** Blok ringkasan awal: paragraf utuh pertama, tidak dipotong. */
    fun ringkasanDeskripsi(blok: List<BlokDeskripsi>): List<BlokDeskripsi> =
        blok.take(MAKS_BLOK_RINGKASAN)

    /**
     * Label terbaca satu kali: gabungan bagian label tanpa
     * mengulang bagian yang sama berurutan (aturan Lutfi: tulisan
     * jangan dobel, cukup satu — bukan "emoji emoji").
     */
    fun labelSekali(vararg bagian: String): String =
        bagian.map { it.trim().trimEnd('.') }
            .filter { it.isNotBlank() }
            .fold(mutableListOf<String>()) { hasil, kini ->
                if (hasil.lastOrNull()?.equals(kini, ignoreCase = true) != true) {
                    hasil.add(kini)
                }
                hasil
            }
            .joinToString(", ")

    // ---------- Pemilihan varian (memori cerdas) ----------

    private fun cocokUntukHp(varian: Varian, perangkat64Bit: Boolean): Boolean = when (varian.abi) {
        "arm64-v8a" -> perangkat64Bit
        "armeabi-v7a", "universal" -> true
        else -> true
    }

    /**
     * Memilih berkas yang tepat untuk HP pengguna secara otomatis.
     * HP 64-bit: utamakan 64-bit, lalu universal, lalu 32-bit.
     * HP 32-bit: utamakan 32-bit, lalu universal; berkas 64-bit tidak
     * pernah disajikan karena pasti gagal pasang.
     * Varian terakhir yang berhasil terpasang (memori cerdas) dihormati
     * selama masih cocok untuk HP ini.
     */
    fun pilihVarian(aplikasi: Aplikasi, perangkat64Bit: Boolean, labelTerakhir: String?): Varian? {
        val cocok = aplikasi.varian.filter { cocokUntukHp(it, perangkat64Bit) }
        if (cocok.isEmpty()) return null
        if (!labelTerakhir.isNullOrBlank()) {
            cocok.firstOrNull { it.label == labelTerakhir }?.let { return it }
        }
        val urutan = if (perangkat64Bit) {
            listOf("arm64-v8a", "universal", "armeabi-v7a")
        } else {
            listOf("armeabi-v7a", "universal")
        }
        for (abi in urutan) {
            cocok.firstOrNull { it.abi == abi }?.let { return it }
        }
        return cocok.first()
    }

    // ---------- Keadaan dan kata tombol ----------

    fun keadaan(versionCodeTerpasang: Long?, varian: Varian?): Keadaan {
        if (varian == null) return Keadaan.TIDAK_TERSEDIA_UNTUK_HP_INI
        if (!varian.sudahTerbit) return Keadaan.BELUM_TERBIT
        if (versionCodeTerpasang == null) return Keadaan.BELUM_TERPASANG
        return if (varian.versionCode > versionCodeTerpasang) {
            Keadaan.ADA_PEMBARUAN
        } else {
            Keadaan.SUDAH_TERBARU
        }
    }

    // ---------- Notifikasi pembaruan cerdas ----------

    /** Satu pembaruan sungguhan: terpasang dan katalog lebih baru. */
    data class PembaruanTersedia(
        val nama: String,
        val packageName: String,
        val versionCodeKatalog: Long
    )

    /** Notifikasi hanya tampil sebentar, lalu hilang sendiri. */
    const val BATAS_TAMPIL_NOTIFIKASI_MS = 10L * 60L * 1000L

    /**
     * Pembaruan yang sama diberitahukan sekali saja (perintah Bos
     * 25 Des 2026: notifikasi muncul terus pagi/malam mengganggu).
     * Hanya pembaruan yang versionCode katalognya lebih baru dari
     * yang terakhir diberitahukan untuk paket itu yang layak
     * diberitahukan lagi. Menggeser/menutup notifikasi tidak
     * memunculkannya lagi karena tanda disimpan saat ditampilkan.
     */
    fun pembaruanUntukDiberitahukan(
        tersedia: List<PembaruanTersedia>,
        sudahDiberitahukan: Map<String, Long>
    ): List<PembaruanTersedia> = tersedia.filter {
        it.versionCodeKatalog > (sudahDiberitahukan[it.packageName] ?: 0L)
    }

    /** Gabung tanda lama dengan yang baru ditampilkan, ambil tertinggi. */
    fun gabungTandaNotifikasi(
        lama: Map<String, Long>,
        baruDitampilkan: List<PembaruanTersedia>
    ): Map<String, Long> {
        val hasil = lama.toMutableMap()
        for (p in baruDitampilkan) {
            val kini = hasil[p.packageName] ?: 0L
            if (p.versionCodeKatalog > kini) hasil[p.packageName] = p.versionCodeKatalog
        }
        return hasil
    }

    /** Tanda disimpan sebagai teks "paket=versionCode;paket=versionCode". */
    fun encodeTandaNotifikasi(tanda: Map<String, Long>): String =
        tanda.entries.sortedBy { it.key }
            .joinToString(";") { "${it.key}=${it.value}" }

    fun decodeTandaNotifikasi(teks: String?): Map<String, Long> {
        if (teks.isNullOrBlank()) return emptyMap()
        return teks.split(";").mapNotNull { bagian ->
            val pisah = bagian.lastIndexOf('=')
            if (pisah <= 0) return@mapNotNull null
            val kode = bagian.substring(pisah + 1).toLongOrNull()
                ?: return@mapNotNull null
            bagian.substring(0, pisah) to kode
        }.toMap()
    }

    /** Teks notifikasi Bahasa Indonesia, menyebut aplikasi/jumlah. */
    fun teksNotifikasiPembaruan(baru: List<PembaruanTersedia>): String =
        if (baru.size == 1) {
            "Pembaruan tersedia: ${baru[0].nama}. " +
                "Ketuk untuk membuka PLA Store dan memperbarui."
        } else {
            "Pembaruan tersedia untuk ${baru.size} aplikasi: " +
                baru.joinToString(", ") { it.nama } +
                ". Ketuk untuk membuka PLA Store dan memperbarui."
        }

    /** Kata tombol persis menurut aturan resmi Lutfi. */
    fun teksTombol(keadaan: Keadaan): String = when (keadaan) {
        Keadaan.BELUM_TERPASANG -> "Instal aplikasi"
        Keadaan.ADA_PEMBARUAN -> "Perbarui"
        Keadaan.SUDAH_TERBARU -> "Buka"
        Keadaan.BELUM_TERBIT -> "Belum diterbitkan"
        Keadaan.TIDAK_TERSEDIA_UNTUK_HP_INI -> "Belum tersedia untuk HP ini"
    }

    /** Tombol halaman detail; daftar aplikasi tanpa tombol. */
    fun tombolDetail(keadaan: Keadaan): List<String> =
        tombolDetail(keadaan, paketSendiri = false)

    /**
     * Urutan tombol detail persis pola Google Play Store atas
     * permintaan Bos: "Lepas aplikasi" di kiri, tombol utama di
     * kanan. Bila ada pembaruan, tombol kanan adalah "Perbarui"
     * menggantikan "Buka"; bila sudah terbaru tombol kanan "Buka".
     * PLA Store sendiri tidak menawarkan Lepas aplikasi: toko
     * tidak menghapus dirinya sendiri dari dalam toko.
     */
    fun tombolDetail(keadaan: Keadaan, paketSendiri: Boolean): List<String> = when (keadaan) {
        Keadaan.BELUM_TERPASANG -> listOf("Instal aplikasi")
        Keadaan.ADA_PEMBARUAN ->
            if (paketSendiri) listOf("Perbarui")
            else listOf("Lepas aplikasi", "Perbarui")
        Keadaan.SUDAH_TERBARU ->
            if (paketSendiri) listOf("Buka") else listOf("Lepas aplikasi", "Buka")
        Keadaan.BELUM_TERBIT -> listOf("Belum diterbitkan")
        Keadaan.TIDAK_TERSEDIA_UNTUK_HP_INI -> listOf("Belum tersedia untuk HP ini")
    }

    /**
     * Satu pencet seperti Google Play Store (perintah Lutfi
     * 16 Des 2026): di Android 12+ (API 31) toko SELALU meminta
     * pemasangan tanpa aksi pengguna lagi
     * (USER_ACTION_NOT_REQUIRED), untuk instal katalog, perbarui
     * katalog, dan memperbarui PLA Store sendiri. Android yang
     * memutuskan: bila syarat senyapnya terpenuhi pemasangan
     * berjalan sendiri sampai selesai; bila tidak, Android
     * menampilkan SATU konfirmasi sistemnya dan toko langsung
     * membukanya tanpa langkah perantara buatan toko. Toko tidak
     * lagi menebak-nebak dengan gerbang sendiri yang lebih ketat
     * dari Android (sebab lama konfirmasi tetap muncul, termasuk
     * larangan senyap memperbarui diri sendiri padahal Android
     * mengizinkannya).
     */
    fun mintaTanpaAksiPengguna(sdkInt: Int): Boolean = sdkInt >= 31

    /**
     * Batas bawah targetSdk APK yang dipasang agar Android mau
     * senyap; batas ini naik tiap versi Android (dokumentasi
     * PackageInstaller.SessionParams.setRequireUserAction):
     * Android 12-12L target 29+, 13 target 30+, 14 target 31+,
     * 15 target 33+, 16 target 34+, 17 target 35+.
     */
    fun targetSdkMinimumSenyap(sdkInt: Int): Int = when {
        sdkInt >= 37 -> 35
        sdkInt == 36 -> 34
        sdkInt == 35 -> 33
        sdkInt == 34 -> 31
        sdkInt == 33 -> 30
        sdkInt >= 31 -> 29
        else -> Int.MAX_VALUE
    }

    /**
     * Perkiraan jujur apakah Android akan memasang senyap, hanya
     * untuk teks keadaan ("Memasang otomatis…" lawan "setujui
     * layar sistem bila muncul"). Syarat Android: API 31+,
     * aplikasi sudah terpasang (update), toko adalah pemasang
     * tercatat/pemilik update-nya ATAU toko memperbarui dirinya
     * sendiri, dan targetSdk APK mencapai batas versi Android
     * ini. Permintaan senyapnya sendiri tetap selalu dikirim
     * (lihat [mintaTanpaAksiPengguna]); perkiraan ini tidak
     * pernah menahan permintaan itu.
     */
    fun instalSenyapBoleh(
        sdkInt: Int,
        sudahTerpasang: Boolean,
        tokoPemasangTercatat: Boolean,
        memperbaruiDiriSendiri: Boolean = false,
        targetSdkApk: Int? = null
    ): Boolean = sdkInt >= 31 && sudahTerpasang &&
        (tokoPemasangTercatat || memperbaruiDiriSendiri) &&
        (targetSdkApk == null || targetSdkApk >= targetSdkMinimumSenyap(sdkInt))

    /**
     * Kepala halaman detail bersih ala Google Play Store: tombol
     * Kembali, nama aplikasi SEKALI, dan pembuatnya. Tanpa judul
     * atas yang mengulang nama, tanpa versi/ukuran (itu satu kali
     * di Rincian), tanpa pernak-pernik beranda.
     */
    fun elemenKepalaDetail(namaAplikasi: String): List<String> =
        listOf("Kembali", namaAplikasi, "M Lutfi Anwar")

    // ---------- Update diri PLA Store (perintah Lutfi 12 Des 2026) ----------

    /**
     * Mengurai respons GitHub API "Release terbaru" repo pla-store
     * (tanpa token) menjadi rilis toko yang bisa dipasang.
     *
     * Skema versi toko dari workflow: tag "v1.0.N", versionName "1.0.N",
     * versionCode 10000 + N, aset "PLA-Store-v1.0.N.apk". Respons yang
     * tidak mengikuti skema itu (tag aneh, aset APK toko tidak ada,
     * URL kosong) menghasilkan null — toko tidak menawarkan update
     * yang tidak jelas asal-usulnya.
     */
    fun parseRilisTokoTerbaru(json: String): RilisToko? {
        val root = try {
            JsonMini.parse(json) as? Map<*, *> ?: return null
        } catch (_: Exception) {
            return null
        }
        val tag = root.teks("tag_name").trim()
        val cocok = Regex("""v(\d+)\.(\d+)\.(\d+)""").matchEntire(tag) ?: return null
        val mayor = cocok.groupValues[1].toLong()
        val minor = cocok.groupValues[2].toLong()
        val nomorRun = cocok.groupValues[3].toLong()
        // Skema resmi toko: 1.0.N dengan versionCode 10000 + N.
        if (mayor != 1L || minor != 0L) return null
        val versionName = "$mayor.$minor.$nomorRun"
        val versionCode = 10000L + nomorRun
        val asetList = (root["assets"] as? List<*>) ?: return null
        val aset = asetList.mapNotNull { it as? Map<*, *> }
            .firstOrNull { it.teks("name") == "PLA-Store-v$versionName.apk" }
            ?: asetList.mapNotNull { it as? Map<*, *> }
                .firstOrNull {
                    it.teks("name").startsWith("PLA-Store-") &&
                        it.teks("name").endsWith(".apk")
                }
            ?: return null
        val url = aset.teks("browser_download_url")
        // Update diri hanya dari Release resmi repo pla-store sendiri.
        if (!urlUnduhanResmi(url)) return null
        // Digest aset GitHub berbentuk "sha256:<hash>".
        val digest = aset.teks("digest").trim()
        val sha256 = if (digest.startsWith("sha256:", ignoreCase = true)) {
            digest.substringAfter(':').trim().lowercase()
        } else {
            ""
        }
        return RilisToko(
            versionName = versionName,
            versionCode = versionCode,
            ukuranByte = aset.angka("size"),
            url = url,
            sha256 = if (sha256Sah(sha256)) sha256 else ""
        )
    }

    /** Update toko tersedia hanya bila rilis terbaru lebih baru dari terpasang. */
    fun updateTokoTersedia(versionCodeTokoTerpasang: Long?, rilisTerbaru: RilisToko?): Boolean =
        rilisTerbaru != null &&
            versionCodeTokoTerpasang != null &&
            rilisTerbaru.versionCode > versionCodeTokoTerpasang

    /**
     * Rilis toko dari entri PLA Store di katalog sendiri. Jalur ini
     * tidak bergantung pada GitHub API tanpa token yang gampang kena
     * batas laju di IP bersama (CGNAT): katalog dibaca dari
     * raw.githubusercontent dan entri toko diperbarui otomatis oleh
     * workflow setiap rilis terbit, ukuran dan URL-nya persis.
     */
    fun rilisTokoDariKatalog(katalog: Katalog): RilisToko? {
        val aplikasi = katalog.aplikasi.firstOrNull { it.packageName == "id.pla.store" }
            ?: return null
        val varian = aplikasi.varian.firstOrNull { it.sudahTerbit } ?: return null
        if (!urlUnduhanResmi(varian.url)) return null
        return RilisToko(
            versionName = varian.versionName,
            versionCode = varian.versionCode,
            ukuranByte = varian.ukuranByte,
            url = varian.url,
            sha256 = varian.sha256
        )
    }

    /** Rilis toko paling baru dari dua sumber: API GitHub dan katalog. */
    fun rilisTokoPalingBaru(a: RilisToko?, b: RilisToko?): RilisToko? = when {
        a == null -> b
        b == null -> a
        b.versionCode > a.versionCode -> b
        // Versi sama: sumber yang membawa hash berkas menang,
        // supaya pemeriksaan hash sebelum pasang bisa berjalan.
        b.versionCode == a.versionCode && !sha256Sah(a.sha256) && sha256Sah(b.sha256) -> b
        else -> a
    }

    /**
     * Tombol "Perbarui PLA Store" di sebelah Segarkan hanya tampil bila
     * memang ada versi toko lebih baru; bila sudah terbaru beranda
     * tetap bersih ala Google Play Store.
     */
    fun tombolPerbaruiTokoTampil(
        versionCodeTokoTerpasang: Long?,
        rilisTerbaru: RilisToko?
    ): Boolean = updateTokoTersedia(versionCodeTokoTerpasang, rilisTerbaru)

    /** Label pembaca layar tombol update diri, menyebut versi barunya. */
    fun labelTombolPerbaruiToko(rilisTerbaru: RilisToko): String =
        "Perbarui PLA Store ke versi ${rilisTerbaru.versionName}" +
            if (rilisTerbaru.ukuranByte > 0) {
                ", ukuran ${formatMB(rilisTerbaru.ukuranByte)}"
            } else {
                ""
            }

    fun keteranganKeadaan(keadaan: Keadaan): String = when (keadaan) {
        Keadaan.BELUM_TERPASANG -> "Belum terpasang"
        Keadaan.ADA_PEMBARUAN -> "Ada pembaruan"
        Keadaan.SUDAH_TERBARU -> "Sudah terbaru"
        Keadaan.BELUM_TERBIT -> "Belum diterbitkan di PLA Store"
        Keadaan.TIDAK_TERSEDIA_UNTUK_HP_INI -> "Belum tersedia untuk HP ini"
    }

    // ---------- Sidik jari sertifikat ----------

    fun normalisasiSidik(sidik: String): String =
        sidik.replace(":", "").replace(" ", "").uppercase()

    /**
     * APK hanya boleh ditawarkan bila SEMUA penandatangannya bersidik jari
     * persis kunci PLA resmi. Daftar kosong atau satu saja berbeda = tolak.
     */
    fun sidikCocok(daftarSidikApk: List<String>, sidikWajib: String = SIDIK_JARI_PLA): Boolean {
        if (daftarSidikApk.isEmpty()) return false
        val wajib = normalisasiSidik(sidikWajib)
        return daftarSidikApk.all { normalisasiSidik(it) == wajib }
    }

    // ---------- Keamanan unduhan (upgrade keamanan 14 Des 2026) ----------

    /**
     * URL unduhan APK hanya resmi bila HTTPS dari GitHub Releases milik
     * akun Lutfi sendiri: github.com/anwarlutfi58-cmd/<repo>/releases/
     * download/... Katalog yang diubah penyerang tidak bisa mengarahkan
     * toko mengunduh dari host atau akun asing.
     */
    fun urlUnduhanResmi(url: String): Boolean {
        val pola = Regex(
            """https://github\.com/anwarlutfi58-cmd/[A-Za-z0-9._-]+/releases/download/.+"""
        )
        return pola.matches(url.trim())
    }

    /**
     * Pengalihan unduhan GitHub Releases menuju host unduhan resmi
     * GitHub (githubusercontent). Pengalihan ke host lain ditolak.
     */
    fun urlPengalihanResmi(url: String): Boolean {
        val bersih = url.trim()
        if (urlUnduhanResmi(bersih)) return true
        val pola = Regex(
            """https://[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.githubusercontent\.com/.+"""
        )
        return pola.matches(bersih)
    }

    /**
     * Keputusan akhir sebelum memasang APK unduhan: nama paket harus
     * persis entri katalog, versionCode APK tidak boleh lebih rendah
     * dari katalog (anti penurunan versi), dan SEMUA penandatangan
     * bersidik jari kunci PLA resmi yang dipaku di aplikasi.
     */
    fun apkLayakPasang(
        paketApk: String?,
        paketKatalog: String,
        versionCodeApk: Long?,
        versionCodeKatalog: Long,
        daftarSidikApk: List<String>,
        sha256Katalog: String = "",
        sha256Berkas: String? = null
    ): Boolean =
        paketApk != null && paketApk == paketKatalog &&
            versionCodeApk != null && versionCodeApk >= versionCodeKatalog &&
            sidikCocok(daftarSidikApk) &&
            sha256Cocok(sha256Katalog, sha256Berkas)

    // ---------- Teks kemajuan unduhan (angka nyata) ----------

    fun formatMB(byte: Long): String {
        val mb = byte.toDouble() / (1024.0 * 1024.0)
        val satuDesimal = (mb * 10).roundToLong() / 10.0
        val teks = if (satuDesimal == satuDesimal.toLong().toDouble()) {
            satuDesimal.toLong().toString() + ",0"
        } else {
            satuDesimal.toString().replace('.', ',')
        }
        return "$teks MB"
    }

    fun formatDurasi(detik: Long): String {
        if (detik < 60) return "$detik detik"
        val menit = detik / 60
        val sisa = detik % 60
        return if (sisa == 0L) "$menit menit" else "$menit menit $sisa detik"
    }

    fun persenKemajuan(terunduh: Long, total: Long): Int {
        if (total <= 0) return 0
        return ((terunduh * 100) / total).toInt().coerceIn(0, 100)
    }

    fun teksKemajuan(
        terunduh: Long,
        total: Long,
        detikBerjalan: Long,
        bytePerDetik: Long
    ): String {
        val sb = StringBuilder("Mengunduh")
        if (total > 0) {
            sb.append(" ${persenKemajuan(terunduh, total)} persen")
            sb.append(", ${formatMB(terunduh)} dari ${formatMB(total)}")
        } else {
            sb.append(" ${formatMB(terunduh)}")
        }
        sb.append(", berjalan ${formatDurasi(detikBerjalan)}")
        if (total > 0 && bytePerDetik > 0 && terunduh < total) {
            val sisaDetik = (total - terunduh) / bytePerDetik
            sb.append(", perkiraan sisa ${formatDurasi(sisaDetik)}")
        }
        if (bytePerDetik > 0) {
            sb.append(", kecepatan ${formatMB(bytePerDetik)} per detik")
        }
        return sb.toString()
    }

    /** Pengumuman suara hanya pada tonggak 25/50/75/100 persen. */
    class PenandaKemajuan {
        private var tonggakTerakhir = 0
        fun tonggakBaru(persen: Int): Int? {
            val tonggak = when {
                persen >= 100 -> 100
                persen >= 75 -> 75
                persen >= 50 -> 50
                persen >= 25 -> 25
                else -> 0
            }
            return if (tonggak > tonggakTerakhir) {
                tonggakTerakhir = tonggak
                tonggak
            } else {
                null
            }
        }
    }

    // ---------- Parsing manifes katalog ----------

    fun parseKatalog(json: String): Katalog {
        val root = JsonMini.parse(json) as? Map<*, *>
            ?: throw IllegalArgumentException("Manifes katalog tidak valid")
        val daftar = (root["aplikasi"] as? List<*>) ?: emptyList<Any>()
        val aplikasi = daftar.mapNotNull { item ->
            val a = item as? Map<*, *> ?: return@mapNotNull null
            val varianList = (a["varian"] as? List<*>) ?: emptyList<Any>()
            Aplikasi(
                nama = a.teks("nama"),
                packageName = a.teks("package"),
                repo = a.teks("repo"),
                catatan = a.teks("catatan"),
                ikonUrl = a.teks("ikon"),
                kategori = a.teks("kategori").trim(),
                deskripsi = a.teks("deskripsi"),
                varian = varianList.mapNotNull { vItem ->
                    val v = vItem as? Map<*, *> ?: return@mapNotNull null
                    Varian(
                        label = v.teks("label"),
                        abi = v.teks("abi"),
                        repo = v.teks("repo").ifBlank { a.teks("repo") },
                        status = v.teks("status"),
                        versionName = v.teks("versionName"),
                        versionCode = v.angka("versionCode"),
                        ukuranByte = v.angka("ukuranByte"),
                        url = v.teks("url"),
                        sha256 = v.teks("sha256").trim().lowercase()
                    )
                }
            )
        }
        return Katalog(
            versiKatalog = root.angka("versiKatalog").toInt(),
            diperbarui = root.teks("diperbarui"),
            // Sidik jari wajib DIPAKU ke konstanta di aplikasi, tidak
            // pernah diambil dari katalog jarak jauh: katalog yang
            // diubah penyerang tidak boleh bisa mengganti kunci resmi.
            sidikJariWajib = SIDIK_JARI_PLA,
            aplikasi = aplikasi,
            tandaTangan = root.teks("tandaTangan")
        )
    }

    private fun Map<*, *>.teks(kunci: String): String = (this[kunci] as? String) ?: ""
    private fun Map<*, *>.angka(kunci: String): Long = when (val v = this[kunci]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: 0L
        else -> 0L
    }
}

/** Parser JSON kecil (objek, larik, teks, angka, boolean, null). */
object JsonMini {
    fun parse(json: String): Any? {
        val p = Parser(json)
        val hasil = p.nilai()
        p.lewatiSpasi()
        if (!p.selesai()) throw IllegalArgumentException("JSON berlebih di posisi ${p.pos}")
        return hasil
    }

    private class Parser(private val s: String) {
        var pos = 0
        fun selesai(): Boolean = pos >= s.length
        fun lewatiSpasi() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun nilai(): Any? {
            lewatiSpasi()
            if (selesai()) throw IllegalArgumentException("JSON kosong")
            return when (s[pos]) {
                '{' -> objek()
                '[' -> larik()
                '"' -> teks()
                't' -> { kata("true"); true }
                'f' -> { kata("false"); false }
                'n' -> { kata("null"); null }
                else -> angka()
            }
        }

        private fun kata(k: String) {
            if (!s.startsWith(k, pos)) throw IllegalArgumentException("JSON tidak valid di posisi $pos")
            pos += k.length
        }

        private fun objek(): Map<String, Any?> {
            pos++ // {
            val hasil = LinkedHashMap<String, Any?>()
            lewatiSpasi()
            if (!selesai() && s[pos] == '}') { pos++; return hasil }
            while (true) {
                lewatiSpasi()
                val kunci = teks()
                lewatiSpasi()
                if (selesai() || s[pos] != ':') throw IllegalArgumentException("Tanda : hilang di posisi $pos")
                pos++
                hasil[kunci] = nilai()
                lewatiSpasi()
                if (selesai()) throw IllegalArgumentException("Objek JSON tidak ditutup")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return hasil }
                    else -> throw IllegalArgumentException("JSON tidak valid di posisi $pos")
                }
            }
        }

        private fun larik(): List<Any?> {
            pos++ // [
            val hasil = mutableListOf<Any?>()
            lewatiSpasi()
            if (!selesai() && s[pos] == ']') { pos++; return hasil }
            while (true) {
                hasil.add(nilai())
                lewatiSpasi()
                if (selesai()) throw IllegalArgumentException("Larik JSON tidak ditutup")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return hasil }
                    else -> throw IllegalArgumentException("JSON tidak valid di posisi $pos")
                }
            }
        }

        private fun teks(): String {
            if (selesai() || s[pos] != '"') throw IllegalArgumentException("Teks JSON diharapkan di posisi $pos")
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) break
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(pos, minOf(pos + 4, s.length))
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Teks JSON tidak ditutup")
        }

        private fun angka(): Number {
            val mulai = pos
            while (pos < s.length && s[pos] in "-+0123456789.eE") pos++
            val teksAngka = s.substring(mulai, pos)
            return teksAngka.toLongOrNull() ?: teksAngka.toDoubleOrNull()
                ?: throw IllegalArgumentException("Angka JSON tidak valid: $teksAngka")
        }
    }
}
