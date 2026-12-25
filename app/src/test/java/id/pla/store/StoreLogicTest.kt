package id.pla.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreLogicTest {

    private val katalogContoh = """
        {
          "versiKatalog": 1,
          "diperbarui": "11 Desember 2026",
          "sidikJariWajib": "3C:F4:FF:F1:73:AF:5E:17:D9:F3:18:F3:B8:71:E0:56:22:7B:A1:CA:BA:54:3F:EF:25:E7:A3:51:E1:13:C2:8F",
          "aplikasi": [
            {
              "nama": "pla-Manager",
              "package": "com.pla.manajer",
              "repo": "pla-Manager",
              "catatan": "pla-Manager update kali ini: pemutar musik diperbaiki.",
              "ikon": "",
              "varian": [
                {"label": "64-bit", "abi": "arm64-v8a", "repo": "pla-Manager",
                 "status": "terbit", "versionName": "1.4.0", "versionCode": 10020,
                 "ukuranByte": 70540026,
                 "sha256": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                 "url": "https://github.com/anwarlutfi58-cmd/pla-Manager/releases/download/v1.4.0/pla-manager-64bit.apk"},
                {"label": "32-bit", "abi": "armeabi-v7a", "repo": "pla-Manager-C30",
                 "status": "terbit", "versionName": "1.4.0", "versionCode": 10020,
                 "ukuranByte": 36500000,
                 "url": "https://github.com/anwarlutfi58-cmd/pla-Manager-C30/releases/download/v1.4.0/pla-manager-32bit.apk"}
              ]
            },
            {
              "nama": "PLA Game",
              "package": "com.pla.game",
              "repo": "pla-game",
              "catatan": "PLA Game update kali ini: belum diterbitkan di PLA Store.",
              "ikon": "",
              "varian": [
                {"label": "Universal", "abi": "universal", "repo": "pla-game",
                 "status": "belum_diterbitkan", "versionName": "1.0", "versionCode": 1,
                 "ukuranByte": 0, "url": ""}
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsingManifesBerhasil() {
        val katalog = StoreLogic.parseKatalog(katalogContoh)
        assertEquals(1, katalog.versiKatalog)
        assertEquals(2, katalog.aplikasi.size)
        val manajer = katalog.aplikasi[0]
        assertEquals("pla-Manager", manajer.nama)
        assertEquals("com.pla.manajer", manajer.packageName)
        assertEquals(2, manajer.varian.size)
        assertEquals("64-bit", manajer.varian[0].label)
        assertEquals(10020L, manajer.varian[0].versionCode)
        assertTrue(manajer.varian[0].sudahTerbit)
        assertEquals("a".repeat(64), manajer.varian[0].sha256)
        assertFalse(katalog.aplikasi[1].varian[0].sudahTerbit)
        assertEquals(StoreLogic.SIDIK_JARI_PLA, katalog.sidikJariWajib)
    }

    @Test
    fun hp64BitMendapatBerkas64Bit() {
        val manajer = StoreLogic.parseKatalog(katalogContoh).aplikasi[0]
        val varian = StoreLogic.pilihVarian(manajer, perangkat64Bit = true, labelTerakhir = null)
        assertEquals("64-bit", varian?.label)
    }

    @Test
    fun hp32BitMendapatBerkas32Bit() {
        val manajer = StoreLogic.parseKatalog(katalogContoh).aplikasi[0]
        val varian = StoreLogic.pilihVarian(manajer, perangkat64Bit = false, labelTerakhir = null)
        assertEquals("32-bit", varian?.label)
    }

    @Test
    fun memoriCerdasMenghormatiVarianTerakhirYangCocok() {
        val manajer = StoreLogic.parseKatalog(katalogContoh).aplikasi[0]
        val varian = StoreLogic.pilihVarian(manajer, perangkat64Bit = true, labelTerakhir = "32-bit")
        assertEquals("32-bit", varian?.label)
    }

    @Test
    fun hp32BitTidakPernahDisajikanBerkas64Bit() {
        val hanya64 = Aplikasi(
            nama = "Contoh", packageName = "com.contoh", repo = "contoh",
            catatan = "", ikonUrl = "",
            varian = listOf(
                Varian("64-bit", "arm64-v8a", "contoh", "terbit", "2.0", 20, 1000, "https://x/y.apk")
            )
        )
        assertNull(StoreLogic.pilihVarian(hanya64, perangkat64Bit = false, labelTerakhir = null))
        assertEquals(
            Keadaan.TIDAK_TERSEDIA_UNTUK_HP_INI,
            StoreLogic.keadaan(null, null)
        )
    }

    @Test
    fun varianUniversalUntukSemuaHp() {
        val game = StoreLogic.parseKatalog(katalogContoh).aplikasi[1]
        assertEquals(
            "Universal",
            StoreLogic.pilihVarian(game, perangkat64Bit = true, labelTerakhir = null)?.label
        )
        assertEquals(
            "Universal",
            StoreLogic.pilihVarian(game, perangkat64Bit = false, labelTerakhir = null)?.label
        )
    }

    @Test
    fun perbandinganVersionCodeMenentukanKeadaan() {
        val varian = Varian(
            "Universal", "universal", "r", "terbit", "2.0", 20, 1000, "https://x/y.apk"
        )
        assertEquals(Keadaan.BELUM_TERPASANG, StoreLogic.keadaan(null, varian))
        assertEquals(Keadaan.ADA_PEMBARUAN, StoreLogic.keadaan(19, varian))
        assertEquals(Keadaan.SUDAH_TERBARU, StoreLogic.keadaan(20, varian))
        assertEquals(Keadaan.SUDAH_TERBARU, StoreLogic.keadaan(21, varian))
        val belumTerbit = varian.copy(status = "belum_diterbitkan", url = "")
        assertEquals(Keadaan.BELUM_TERBIT, StoreLogic.keadaan(null, belumTerbit))
        assertEquals(Keadaan.BELUM_TERBIT, StoreLogic.keadaan(1, belumTerbit))
    }

    @Test
    fun nusantaraAiTerpasangSamaDenganKatalogBerbunyiBuka() {
        // Kasus nyata 12 Des 2026: Nusantara AI v1.0.31 (versionCode 31)
        // sudah terpasang dan sama dengan katalog. Begitu paketnya
        // terdeteksi (QUERY_ALL_PACKAGES + <queries>), keadaannya
        // SUDAH_TERBARU: tanpa tombol di daftar, detail Lepas aplikasi + Buka,
        // bukan "Instal aplikasi".
        val varian = Varian(
            "Universal", "universal", "Nusantara", "terbit", "1.0.31", 31, 1000,
            "https://x/nusantara.apk"
        )
        val keadaan = StoreLogic.keadaan(31, varian)
        assertEquals(Keadaan.SUDAH_TERBARU, keadaan)
        assertEquals("Buka", StoreLogic.teksTombol(keadaan))
        assertEquals(listOf("Lepas aplikasi", "Buka"), StoreLogic.tombolDetail(keadaan))
    }

    @Test
    fun kataTombolPersisPerKeadaan() {
        assertEquals("Instal aplikasi", StoreLogic.teksTombol(Keadaan.BELUM_TERPASANG))
        assertEquals("Perbarui", StoreLogic.teksTombol(Keadaan.ADA_PEMBARUAN))
        assertEquals("Buka", StoreLogic.teksTombol(Keadaan.SUDAH_TERBARU))
        assertEquals("Sudah terbaru", StoreLogic.keteranganKeadaan(Keadaan.SUDAH_TERBARU))
    }

    @Test
    fun tombolDetailSesuaiKeadaanAlaPlayStore() {
        // Belum terpasang: hanya Instal aplikasi.
        assertEquals(
            listOf("Instal aplikasi"),
            StoreLogic.tombolDetail(Keadaan.BELUM_TERPASANG)
        )
        // Terpasang + ada versi baru, pola Play Store: Lepas
        // aplikasi di kiri, Perbarui di kanan menggantikan Buka.
        assertEquals(
            listOf("Lepas aplikasi", "Perbarui"),
            StoreLogic.tombolDetail(Keadaan.ADA_PEMBARUAN)
        )
        // Terpasang + sudah terbaru: Lepas aplikasi di kiri, Buka di kanan.
        assertEquals(
            listOf("Lepas aplikasi", "Buka"),
            StoreLogic.tombolDetail(Keadaan.SUDAH_TERBARU)
        )
    }

    @Test
    fun instalSenyapHanyaBilaSyaratAndroidTerpenuhi() {
        // Android 12+ + update + toko pemasang tercatat: senyap boleh.
        assertTrue(StoreLogic.instalSenyapBoleh(31, sudahTerpasang = true, tokoPemasangTercatat = true))
        assertTrue(StoreLogic.instalSenyapBoleh(34, sudahTerpasang = true, tokoPemasangTercatat = true))
        // Instal pertama selalu konfirmasi sistem.
        assertFalse(StoreLogic.instalSenyapBoleh(34, sudahTerpasang = false, tokoPemasangTercatat = true))
        // Aplikasi lama dipasang bukan dari toko: konfirmasi sistem.
        assertFalse(StoreLogic.instalSenyapBoleh(34, sudahTerpasang = true, tokoPemasangTercatat = false))
        // Android di bawah 12: konfirmasi sistem.
        assertFalse(StoreLogic.instalSenyapBoleh(30, sudahTerpasang = true, tokoPemasangTercatat = true))
    }

    @Test
    fun satuPencetSelaluMintaTanpaAksiPenggunaDiAndroid12() {
        // Permintaan senyap selalu dikirim di Android 12+, untuk
        // instal pertama maupun update; Android yang memutuskan
        // dan menampilkan satu konfirmasi sistem bila wajib.
        assertTrue(StoreLogic.mintaTanpaAksiPengguna(31))
        assertTrue(StoreLogic.mintaTanpaAksiPengguna(35))
        assertFalse(StoreLogic.mintaTanpaAksiPengguna(30))
    }

    @Test
    fun memperbaruiDiriSendiriBolehSenyap() {
        // Android mengizinkan aplikasi memperbarui dirinya
        // sendiri senyap, walau pemasang tercatatnya bukan toko.
        assertTrue(
            StoreLogic.instalSenyapBoleh(
                34, sudahTerpasang = true, tokoPemasangTercatat = false,
                memperbaruiDiriSendiri = true, targetSdkApk = 34
            )
        )
        // Instal pertama dirinya sendiri tetap konfirmasi.
        assertFalse(
            StoreLogic.instalSenyapBoleh(
                34, sudahTerpasang = false, tokoPemasangTercatat = false,
                memperbaruiDiriSendiri = true, targetSdkApk = 34
            )
        )
    }

    @Test
    fun targetSdkApkDiBawahBatasAndroidTidakSenyap() {
        // Batas targetSdk naik tiap Android: APK target 29 senyap
        // di Android 12, tidak lagi di Android 14 (batas 31).
        assertTrue(
            StoreLogic.instalSenyapBoleh(
                31, sudahTerpasang = true, tokoPemasangTercatat = true,
                targetSdkApk = 29
            )
        )
        assertFalse(
            StoreLogic.instalSenyapBoleh(
                34, sudahTerpasang = true, tokoPemasangTercatat = true,
                targetSdkApk = 29
            )
        )
        assertEquals(29, StoreLogic.targetSdkMinimumSenyap(31))
        assertEquals(30, StoreLogic.targetSdkMinimumSenyap(33))
        assertEquals(31, StoreLogic.targetSdkMinimumSenyap(34))
        assertEquals(33, StoreLogic.targetSdkMinimumSenyap(35))
        assertEquals(34, StoreLogic.targetSdkMinimumSenyap(36))
        assertEquals(35, StoreLogic.targetSdkMinimumSenyap(37))
    }

    @Test
    fun kepalaDetailBersihTanpaPernakPernikBeranda() {
        val kepala = StoreLogic.elemenKepalaDetail("pla-Manager")
        // Kembali + nama SEKALI + pembuat; tanpa judul pengulang,
        // tanpa versi/ukuran, tanpa pernak-pernik beranda.
        assertEquals(
            listOf("Kembali", "pla-Manager", "M Lutfi Anwar"), kepala
        )
        assertEquals(1, kepala.count { it == "pla-Manager" })
        assertFalse(kepala.any { it.contains("64-bit") || it.contains("32-bit") })
        assertFalse(kepala.any { it.contains("Segarkan") || it.contains("PLA Store") })
    }

    @Test
    fun catatanYangBaruTidakTerpotongTengahKalimat() {
        val panjang = "Nusantara AI update kali ini: kumpulan doa " +
            "ditambah menjadi lima puluh lima doa dalam delapan " +
            "kelompok, lengkap dengan Arab, latin, arti, dan " +
            "sumbernya, supaya mudah dijelajahi pembaca layar."
        assertTrue(panjang.length > 120)
        assertEquals(panjang, StoreLogic.catatanYangBaru(panjang))
        assertFalse(StoreLogic.catatanYangBaru(panjang).endsWith("…"))
        assertEquals(
            "Belum ada catatan pembaruan.",
            StoreLogic.catatanYangBaru("  ")
        )
    }

    @Test
    fun deskripsiDipisahPerParagrafDanBagian() {
        val blok = StoreLogic.pisahDeskripsi(
            "Paragraf pertama baris satu\nmasih paragraf pertama.\n\n\n" +
                "## Fitur utama\n" +
                "- Butir satu\n- Butir dua\n\n" +
                "Paragraf penutup."
        )
        assertEquals(
            listOf(
                BlokDeskripsi.Paragraf(
                    "Paragraf pertama baris satu masih paragraf pertama."
                ),
                BlokDeskripsi.Judul("Fitur utama"),
                BlokDeskripsi.Paragraf("- Butir satu"),
                BlokDeskripsi.Paragraf("- Butir dua"),
                BlokDeskripsi.Paragraf("Paragraf penutup.")
            ),
            blok
        )
    }

    @Test
    fun deskripsiKosongDanBarisTunggal() {
        assertEquals(emptyList<BlokDeskripsi>(), StoreLogic.pisahDeskripsi(""))
        assertEquals(
            emptyList<BlokDeskripsi>(),
            StoreLogic.pisahDeskripsi("  \n\n\n  ")
        )
        assertEquals(
            listOf(BlokDeskripsi.Paragraf("Satu baris saja.")),
            StoreLogic.pisahDeskripsi("Satu baris saja.")
        )
        // Judul bagian tanpa isi tidak menghasilkan paragraf kosong.
        assertEquals(
            listOf(BlokDeskripsi.Judul("Bagian")),
            StoreLogic.pisahDeskripsi("## Bagian\n\n")
        )
    }

    @Test
    fun deskripsiSangatPanjangPakaiBacaSelengkapnya() {
        val paragrafPanjang = "Kalimat penjelasan yang cukup panjang. ".repeat(8)
        val blok = StoreLogic.pisahDeskripsi(
            (1..6).joinToString("\n\n") { "Paragraf $it. $paragrafPanjang" }
        )
        assertEquals(6, blok.size)
        assertTrue(StoreLogic.deskripsiPerluSelengkapnya(blok))
        // Ringkasan awal = paragraf utuh pertama, tidak dipotong.
        val ringkasan = StoreLogic.ringkasanDeskripsi(blok)
        assertEquals(StoreLogic.MAKS_BLOK_RINGKASAN, ringkasan.size)
        assertEquals(blok.first(), ringkasan.first())
        assertFalse(
            (ringkasan.last() as BlokDeskripsi.Paragraf).teks.endsWith("…")
        )
        // Deskripsi pendek tampil utuh tanpa tombol.
        val pendek = StoreLogic.pisahDeskripsi("Singkat saja.\n\nDua paragraf.")
        assertFalse(StoreLogic.deskripsiPerluSelengkapnya(pendek))
    }

    @Test
    fun katalogTanpaDeskripsiTetapTerbaca() {
        val lama = StoreLogic.parseKatalog(
            """{"versiKatalog":1,"aplikasi":[{"nama":"A","package":"a.b","catatan":"c"}]}"""
        )
        assertEquals("", lama.aplikasi.first().deskripsi)
        val baru = StoreLogic.parseKatalog(
            """{"versiKatalog":2,"aplikasi":[{"nama":"A","package":"a.b","deskripsi":"Satu.\n\nDua."}]}"""
        )
        assertEquals("Satu.\n\nDua.", baru.aplikasi.first().deskripsi)
    }

    @Test
    fun labelTerbacaSekaliTidakDobel() {
        assertEquals(
            "Nusantara AI, M Lutfi Anwar",
            StoreLogic.labelSekali("Nusantara AI", "M Lutfi Anwar")
        )
        assertEquals(
            "Emoji",
            StoreLogic.labelSekali("Emoji", "emoji")
        )
        assertEquals(
            "Buka, Nusantara AI",
            StoreLogic.labelSekali("Buka", "", "Nusantara AI.")
        )
    }

    private val rilisTokoContoh = """
        {
          "tag_name": "v1.0.21",
          "name": "PLA Store v1.0.21",
          "assets": [
            {"name": "PLA-Store-v1.0.21.apk", "size": 1885000,
             "digest": "sha256:BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB",
             "browser_download_url": "https://github.com/anwarlutfi58-cmd/pla-store/releases/download/v1.0.21/PLA-Store-v1.0.21.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun parsingRilisTokoTerbaruBerhasil() {
        val rilis = StoreLogic.parseRilisTokoTerbaru(rilisTokoContoh)
        assertEquals("1.0.21", rilis?.versionName)
        // Skema workflow toko: versionCode = 10000 + nomor run pada tag.
        assertEquals(10021L, rilis?.versionCode)
        assertEquals(1885000L, rilis?.ukuranByte)
        assertTrue(rilis!!.url.endsWith("PLA-Store-v1.0.21.apk"))
        assertEquals("b".repeat(64), rilis.sha256)
    }

    @Test
    fun parsingRilisTokoTidakValidDitolak() {
        // Tag bukan skema versi toko.
        assertNull(StoreLogic.parseRilisTokoTerbaru("""{"tag_name":"mata-netra-v1.2.3","assets":[]}"""))
        // Aset APK toko tidak ada.
        assertNull(
            StoreLogic.parseRilisTokoTerbaru(
                """{"tag_name":"v1.0.21","assets":[{"name":"lain.apk","size":1,"browser_download_url":"https://x/lain.apk"}]}"""
            )
        )
        // URL unduhan kosong.
        assertNull(
            StoreLogic.parseRilisTokoTerbaru(
                """{"tag_name":"v1.0.21","assets":[{"name":"PLA-Store-v1.0.21.apk","size":1,"browser_download_url":""}]}"""
            )
        )
        // JSON rusak.
        assertNull(StoreLogic.parseRilisTokoTerbaru("bukan json"))
    }

    @Test
    fun updateTokoTersediaHanyaBilaLebihBaru() {
        val rilis = StoreLogic.parseRilisTokoTerbaru(rilisTokoContoh)
        // Toko terpasang lebih lama: update tersedia, tombol tampil.
        assertTrue(StoreLogic.updateTokoTersedia(10020, rilis))
        assertTrue(StoreLogic.tombolPerbaruiTokoTampil(10020, rilis))
        // Sudah sama dengan terbaru: tidak ada update, tombol sembunyi.
        assertFalse(StoreLogic.updateTokoTersedia(10021, rilis))
        assertFalse(StoreLogic.tombolPerbaruiTokoTampil(10021, rilis))
        // Terpasang lebih baru dari rilis (mis. build percobaan): sembunyi.
        assertFalse(StoreLogic.tombolPerbaruiTokoTampil(10022, rilis))
        // Rilis tidak diketahui / versi terpasang tidak diketahui: sembunyi.
        assertFalse(StoreLogic.tombolPerbaruiTokoTampil(10020, null))
        assertFalse(StoreLogic.tombolPerbaruiTokoTampil(null, rilis))
    }

    @Test
    fun labelTombolPerbaruiTokoMenyebutVersiBaru() {
        val rilis = StoreLogic.parseRilisTokoTerbaru(rilisTokoContoh)!!
        val label = StoreLogic.labelTombolPerbaruiToko(rilis)
        assertTrue(label.startsWith("Perbarui PLA Store ke versi 1.0.21"))
        assertTrue(label.contains("MB"))
    }

    @Test
    fun sidikJariResmiDiterima() {
        assertTrue(StoreLogic.sidikCocok(listOf(StoreLogic.SIDIK_JARI_PLA)))
        // Tanpa kolon dan huruf kecil tetap sama.
        assertTrue(
            StoreLogic.sidikCocok(
                listOf(StoreLogic.SIDIK_JARI_PLA.replace(":", "").lowercase())
            )
        )
    }

    @Test
    fun sidikJariTidakCocokDitolak() {
        val palsu = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:" +
            "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"
        assertFalse(StoreLogic.sidikCocok(listOf(palsu)))
        // Satu penandatangan resmi + satu asing tetap ditolak.
        assertFalse(StoreLogic.sidikCocok(listOf(StoreLogic.SIDIK_JARI_PLA, palsu)))
        // Tanpa penandatangan ditolak.
        assertFalse(StoreLogic.sidikCocok(emptyList()))
    }

    @Test
    fun teksKemajuanBerisiAngkaNyata() {
        val teks = StoreLogic.teksKemajuan(
            terunduh = 13_000_000,
            total = 48_234_496, // 46,0 MB
            detikBerjalan = 8,
            bytePerDetik = 1_600_000
        )
        assertTrue(teks.contains("persen"))
        assertTrue(teks.contains("dari 46,0 MB"))
        assertTrue(teks.contains("berjalan 8 detik"))
        assertTrue(teks.contains("perkiraan sisa"))
        assertTrue(teks.contains("kecepatan"))
        assertEquals("12,4 MB", StoreLogic.formatMB(13_000_000))
    }

    @Test
    fun pengumumanHanyaPadaTonggak25Persen() {
        val penanda = StoreLogic.PenandaKemajuan()
        assertNull(penanda.tonggakBaru(10))
        assertEquals(25, penanda.tonggakBaru(26))
        assertNull(penanda.tonggakBaru(30))
        assertEquals(50, penanda.tonggakBaru(50))
        assertEquals(75, penanda.tonggakBaru(80))
        assertEquals(100, penanda.tonggakBaru(100))
        assertNull(penanda.tonggakBaru(100))
    }

    @Test
    fun urlUnduhanHanyaGitHubReleasesResmi() {
        assertTrue(
            StoreLogic.urlUnduhanResmi(
                "https://github.com/anwarlutfi58-cmd/pla-store/releases/download/v1.0.21/PLA-Store-v1.0.21.apk"
            )
        )
        assertTrue(
            StoreLogic.urlUnduhanResmi(
                "https://github.com/anwarlutfi58-cmd/Nusantara/releases/download/v1.0.34/Nusantara-AI-v1.0.34.apk"
            )
        )
        // HTTP, host asing, akun asing, dan bukan Releases ditolak.
        assertFalse(
            StoreLogic.urlUnduhanResmi(
                "http://github.com/anwarlutfi58-cmd/pla-store/releases/download/v1/PLA-Store.apk"
            )
        )
        assertFalse(StoreLogic.urlUnduhanResmi("https://contoh.com/PLA-Store.apk"))
        assertFalse(
            StoreLogic.urlUnduhanResmi(
                "https://github.com/orang-lain/pla-store/releases/download/v1/PLA-Store.apk"
            )
        )
        assertFalse(
            StoreLogic.urlUnduhanResmi(
                "https://github.com/anwarlutfi58-cmd/pla-store/archive/main.zip"
            )
        )
        assertFalse(StoreLogic.urlUnduhanResmi(""))
    }

    @Test
    fun urlPengalihanHanyaHostResmiGitHub() {
        assertTrue(
            StoreLogic.urlPengalihanResmi(
                "https://objects.githubusercontent.com/github-production-release-asset/1/PLA-Store.apk"
            )
        )
        assertTrue(
            StoreLogic.urlPengalihanResmi(
                "https://release-assets.githubusercontent.com/github-production-release-asset/1/PLA-Store.apk"
            )
        )
        assertTrue(
            StoreLogic.urlPengalihanResmi(
                "https://release-assets.githubusercontent.com/github-production-release-asset/1/PLA-Store.apk?sig=abc"
            )
        )
        assertFalse(StoreLogic.urlPengalihanResmi("https://contoh.com/PLA-Store.apk"))
        assertFalse(
            StoreLogic.urlPengalihanResmi("http://objects.githubusercontent.com/PLA-Store.apk")
        )
        assertFalse(
            StoreLogic.urlPengalihanResmi("https://githubusercontent.com.evil.com/PLA-Store.apk")
        )
    }

    @Test
    fun apkLayakPasangMemeriksaPaketVersiDanSidik() {
        val sidik = listOf(StoreLogic.SIDIK_JARI_PLA)
        val hash = "c".repeat(64)
        assertTrue(
            StoreLogic.apkLayakPasang("com.lutfi.nusantaraai", "com.lutfi.nusantaraai", 34, 34, sidik, hash, hash)
        )
        // Paket berbeda ditolak.
        assertFalse(
            StoreLogic.apkLayakPasang("com.palsu.app", "com.lutfi.nusantaraai", 34, 34, sidik, hash, hash)
        )
        // Penurunan versi ditolak.
        assertFalse(
            StoreLogic.apkLayakPasang("com.lutfi.nusantaraai", "com.lutfi.nusantaraai", 33, 34, sidik, hash, hash)
        )
        // Sidik asing ditolak.
        assertFalse(
            StoreLogic.apkLayakPasang(
                "com.lutfi.nusantaraai", "com.lutfi.nusantaraai", 34, 34,
                listOf("AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:" +
                    "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"),
                hash, hash
            )
        )
        assertFalse(
            StoreLogic.apkLayakPasang(null, "com.lutfi.nusantaraai", 34, 34, sidik, hash, hash)
        )
    }

    @Test
    fun sidikJariWajibDipakuBukanDariKatalog() {
        // Katalog yang diubah penyerang tidak bisa mengganti kunci resmi.
        val katalog = StoreLogic.parseKatalog(
            """{"versiKatalog":99,"sidikJariWajib":"AA:BB","aplikasi":[]}"""
        )
        assertEquals(StoreLogic.SIDIK_JARI_PLA, katalog.sidikJariWajib)
    }

    @Test
    fun rilisTokoDariUrlAsingDitolak() {
        assertNull(
            StoreLogic.parseRilisTokoTerbaru(
                """{"tag_name":"v1.0.21","assets":[{"name":"PLA-Store-v1.0.21.apk","size":1,""" +
                    """"browser_download_url":"https://contoh.com/PLA-Store-v1.0.21.apk"}]}"""
            )
        )
    }

    @Test
    fun rilisTokoDariKatalogSendiri() {
        val katalog = StoreLogic.parseKatalog(
            """
            {"versiKatalog": 24, "diperbarui": "2026-12-14", "aplikasi": [
              {"nama": "PLA Store", "package": "id.pla.store", "repo": "pla-store",
               "catatan": "", "ikon": "",
               "varian": [{"label": "Universal", "abi": "universal",
                 "repo": "pla-store", "status": "terbit",
                 "versionName": "1.0.39", "versionCode": 10039,
                 "ukuranByte": 6843480,
                 "sha256": "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD",
                 "url": "https://github.com/anwarlutfi58-cmd/pla-store/releases/download/v1.0.39/PLA-Store-v1.0.39.apk"}]}
            ]}
            """.trimIndent()
        )
        val rilis = StoreLogic.rilisTokoDariKatalog(katalog)
        assertEquals("1.0.39", rilis?.versionName)
        assertEquals(10039L, rilis?.versionCode)
        assertEquals(6843480L, rilis?.ukuranByte)
        assertEquals("d".repeat(64), rilis?.sha256)
        // Katalog tanpa entri toko: tidak ada rilis dari katalog.
        val kosong = StoreLogic.parseKatalog(
            """{"versiKatalog": 1, "diperbarui": "", "aplikasi": []}"""
        )
        assertNull(StoreLogic.rilisTokoDariKatalog(kosong))
        // Sumber paling baru menang.
        val lama = RilisToko("1.0.38", 10038, 1886547, "https://x")
        assertEquals(rilis, StoreLogic.rilisTokoPalingBaru(lama, rilis))
        assertEquals(rilis, StoreLogic.rilisTokoPalingBaru(rilis, lama))
        assertEquals(rilis, StoreLogic.rilisTokoPalingBaru(null, rilis))
    }

    @Test
    fun detailTokoSendiriTanpaLepasAplikasi() {
        assertEquals(
            listOf("Perbarui"),
            StoreLogic.tombolDetail(Keadaan.ADA_PEMBARUAN, paketSendiri = true)
        )
        assertEquals(
            listOf("Buka"),
            StoreLogic.tombolDetail(Keadaan.SUDAH_TERBARU, paketSendiri = true)
        )
        assertEquals(
            listOf("Lepas aplikasi", "Perbarui"),
            StoreLogic.tombolDetail(Keadaan.ADA_PEMBARUAN, paketSendiri = false)
        )
    }

    @Test
    fun katalogLamaDitolakAntiRollback() {
        assertTrue(StoreLogic.katalogDiterima(34, 33))
        assertTrue(StoreLogic.katalogDiterima(33, 33))
        assertFalse(StoreLogic.katalogDiterima(32, 33))
        assertFalse(StoreLogic.katalogDiterima(0, 0))
    }

    @Test
    fun hashBerkasWajibPersisKatalog() {
        val hash = "e".repeat(64)
        assertTrue(StoreLogic.sha256Sah(hash))
        assertTrue(StoreLogic.sha256Cocok(hash, hash.uppercase()))
        assertFalse(StoreLogic.sha256Cocok(hash, "f".repeat(64)))
        assertFalse(StoreLogic.sha256Cocok("", hash))
        assertFalse(StoreLogic.sha256Cocok(hash, null))
        assertFalse(StoreLogic.sha256Sah("abc"))
    }

    @Test
    fun plaStoreHanyaDiAtasBilaAdaPembaruan() {
        fun app(nama: String, paket: String) =
            Aplikasi(nama, paket, "r", "", "", emptyList())
        val daftar = listOf(
            app("PLA Store", "id.pla.store"),
            app("PLA Game", "com.pla.game"),
            app("Nusantara AI", "com.lutfi.nusantaraai")
        )
        // Sudah diperbarui: PLA Store menghilang dari daftar.
        assertEquals(
            listOf("PLA Game", "Nusantara AI"),
            StoreLogic.urutkanDaftar(daftar, pembaruanTokoTersedia = false)
                .map { it.nama }
        )
        // Ada pembaruan: menonjol di paling atas.
        assertEquals(
            listOf("PLA Store", "PLA Game", "Nusantara AI"),
            StoreLogic.urutkanDaftar(daftar, pembaruanTokoTersedia = true)
                .map { it.nama }
        )
    }

    @Test
    fun keadaanSudahDiperbaruiTinggalDiDaftarDetail() {
        assertEquals(
            "Sudah diperbarui",
            StoreLogic.teksKeadaanTerpasang(
                "1.0.49", Keadaan.SUDAH_TERBARU, "1.0.49"
            )
        )
        assertEquals(
            "Ada pembaruan",
            StoreLogic.teksKeadaanTerpasang(
                "1.0.48", Keadaan.ADA_PEMBARUAN, "1.0.48"
            )
        )
        assertEquals(
            "Terpasang",
            StoreLogic.teksKeadaanTerpasang(
                "1.0.49", Keadaan.SUDAH_TERBARU, null
            )
        )
    }

    private fun appContoh(nama: String, kategori: String) = Aplikasi(
        nama = nama,
        packageName = "id.pla." + nama.lowercase().replace(" ", ""),
        repo = "repo",
        catatan = "",
        ikonUrl = "",
        varian = emptyList(),
        kategori = kategori
    )

    @Test
    fun kelompokKategoriBerurutanTanpaKelompokKosong() {
        // Urutan katalog seperti sekarang; Media Sosial belum ada
        // isinya sehingga tidak boleh tampil sebagai kelompok kosong.
        val daftar = listOf(
            appContoh("PLA Manager", "Alat Bantu"),
            appContoh("PLA Game", "Game"),
            appContoh("PLA Player", "Musik dan Audio"),
            appContoh("PLA Voice Keyboard", "Aksesibilitas"),
            appContoh("PLA Installer", "Alat Bantu"),
            appContoh("Nusantara AI", "Islami")
        )
        val kelompok = StoreLogic.kelompokkan(daftar)
        assertEquals(
            listOf(
                "Alat Bantu", "Game", "Musik dan Audio",
                "Aksesibilitas", "Islami"
            ),
            kelompok.map { it.first }
        )
        assertFalse(kelompok.any { it.first == "Media Sosial" })
        // Urutan relatif di dalam kelompok tetap urutan katalog.
        assertEquals(
            listOf("PLA Manager", "PLA Installer"),
            kelompok.first { it.first == "Alat Bantu" }.second.map { it.nama }
        )
        // Tidak ada aplikasi hilang atau dobel.
        assertEquals(
            daftar.map { it.nama }.sorted(),
            kelompok.flatMap { it.second }.map { it.nama }.sorted()
        )
    }

    @Test
    fun kategoriKosongAtauAsingMasukLainnyaPalingBawah() {
        val kelompok = StoreLogic.kelompokkan(
            listOf(
                appContoh("Lama", ""),
                appContoh("PLA Game", "Game"),
                appContoh("Asing", "Kategori Ngawur")
            )
        )
        assertEquals(listOf("Game", "Lainnya"), kelompok.map { it.first })
        assertEquals(
            listOf("Lama", "Asing"),
            kelompok.last().second.map { it.nama }
        )
    }

    @Test
    fun menuKelompokSendiriSendiriTanpaKelompokKosong() {
        // Menu kelompok beranda seperti WhatsApp (koreksi Bos
        // 17 Des 2026): satu baris satu kelompok, Media Sosial
        // kosong tidak tampil, Lainnya hanya bila ada isinya.
        val daftar = listOf(
            appContoh("PLA Manager", "Alat Bantu"),
            appContoh("PLA Game", "Game"),
            appContoh("PLA Player", "Musik dan Audio"),
            appContoh("PLA Voice Keyboard", "Aksesibilitas"),
            appContoh("PLA Installer", "Alat Bantu"),
            appContoh("Nusantara AI", "Islami")
        )
        val menu = StoreLogic.menuKelompok(daftar)
        assertEquals(
            listOf(
                "Alat Bantu", "Game", "Musik dan Audio",
                "Aksesibilitas", "Islami"
            ),
            menu.map { it.kategori }
        )
        assertFalse(menu.any { it.kategori == "Media Sosial" })
        assertFalse(menu.any { it.kategori == "Lainnya" })
        // Jumlah per kelompok benar.
        assertEquals(
            listOf(2, 1, 1, 1, 1), menu.map { it.jumlah }
        )
        assertEquals(
            daftar.size, menu.sumOf { it.jumlah }
        )
    }

    @Test
    fun isiHalamanKelompokHanyaKelompokItu() {
        val daftar = listOf(
            appContoh("PLA Manager", "Alat Bantu"),
            appContoh("PLA Game", "Game"),
            appContoh("PLA Player", "Musik dan Audio"),
            appContoh("PLA Installer", "Alat Bantu"),
            appContoh("Asing", "Kategori Ngawur")
        )
        // Ketuk Game: hanya PLA Game, tidak ada aplikasi lain.
        assertEquals(
            listOf("PLA Game"),
            StoreLogic.isiKelompok(daftar, "Game").map { it.nama }
        )
        // Urutan relatif di dalam kelompok tetap urutan katalog.
        assertEquals(
            listOf("PLA Manager", "PLA Installer"),
            StoreLogic.isiKelompok(daftar, "Alat Bantu").map { it.nama }
        )
        // Kategori asing masuk Lainnya, kelompok kosong isinya kosong.
        assertEquals(
            listOf("Asing"),
            StoreLogic.isiKelompok(daftar, "Lainnya").map { it.nama }
        )
        assertTrue(
            StoreLogic.isiKelompok(daftar, "Media Sosial").isEmpty()
        )
    }

    @Test
    fun keteranganMenuKelompokJumlahDanPembaruan() {
        assertEquals(
            "1 aplikasi", StoreLogic.keteranganMenuKelompok(1, 0)
        )
        assertEquals(
            "4 aplikasi, 2 ada pembaruan",
            StoreLogic.keteranganMenuKelompok(4, 2)
        )
        // Jumlah pembaruan dihitung dari paket yang ada
        // pembaruannya, per kelompoknya sendiri.
        val daftar = listOf(
            appContoh("PLA Manager", "Alat Bantu"),
            appContoh("PLA Game", "Game"),
            appContoh("PLA Installer", "Alat Bantu")
        )
        val menu = StoreLogic.menuKelompok(
            daftar,
            paketAdaPembaruan = setOf("id.pla.plagame")
        )
        assertEquals(
            0, menu.first { it.kategori == "Alat Bantu" }.jumlahPembaruan
        )
        assertEquals(
            1, menu.first { it.kategori == "Game" }.jumlahPembaruan
        )
    }

    @Test
    fun kategoriTerbacaDariKatalog() {
        val json = """
            {"versiKatalog": 43, "diperbarui": "16 Desember 2026",
             "aplikasi": [
               {"nama": "PLA Game", "package": "com.pla.game",
                "repo": "pla-game", "catatan": "x", "ikon": "",
                "kategori": "Game", "varian": []},
               {"nama": "Lama", "package": "id.pla.lama",
                "repo": "lama", "catatan": "x", "ikon": "",
                "varian": []}
             ]}
        """.trimIndent()
        val katalog = StoreLogic.parseKatalog(json)
        assertEquals("Game", katalog.aplikasi[0].kategori)
        assertEquals("", katalog.aplikasi[1].kategori)
        assertTrue("Media Sosial" in StoreLogic.KATEGORI_SAH)
    }

    // ---------- Notifikasi pembaruan cerdas (25 Des 2026) ----------

    private fun pembaruan(nama: String, paket: String, kode: Long) =
        StoreLogic.PembaruanTersedia(nama, paket, kode)

    @Test
    fun notifikasiPembaruanSamaTidakDiulang() {
        val tersedia = listOf(pembaruan("PLA Game", "com.pla.game", 10015))
        // Pertama kali: diberitahukan.
        val pertama = StoreLogic.pembaruanUntukDiberitahukan(tersedia, emptyMap())
        assertEquals(tersedia, pertama)
        // Tanda disimpan; pemeriksaan pagi/malam berikutnya: diam.
        val tanda = StoreLogic.gabungTandaNotifikasi(emptyMap(), pertama)
        assertTrue(
            StoreLogic.pembaruanUntukDiberitahukan(tersedia, tanda).isEmpty()
        )
        // Tanda bertahan lewat simpan/baca teks (digeser pun tetap diam).
        val tandaBaca = StoreLogic.decodeTandaNotifikasi(
            StoreLogic.encodeTandaNotifikasi(tanda)
        )
        assertEquals(tanda, tandaBaca)
        assertTrue(
            StoreLogic.pembaruanUntukDiberitahukan(tersedia, tandaBaca).isEmpty()
        )
    }

    @Test
    fun notifikasiPembaruanLebihBaruDiberitahukanLagi() {
        val tanda = mapOf("com.pla.game" to 10015L)
        val lebihBaru = listOf(pembaruan("PLA Game", "com.pla.game", 10016))
        assertEquals(
            lebihBaru,
            StoreLogic.pembaruanUntukDiberitahukan(lebihBaru, tanda)
        )
        // Paket lain yang baru ada pembaruannya ikut diberitahukan,
        // yang sama tidak diulang.
        val campuran = listOf(
            pembaruan("PLA Game", "com.pla.game", 10015),
            pembaruan("PLA Player", "com.pla.player", 10063)
        )
        assertEquals(
            listOf(campuran[1]),
            StoreLogic.pembaruanUntukDiberitahukan(campuran, tanda)
        )
    }

    @Test
    fun notifikasiTanpaPembaruanTidakMuncul() {
        assertTrue(
            StoreLogic.pembaruanUntukDiberitahukan(emptyList(), emptyMap())
                .isEmpty()
        )
        // Versi katalog sama/lebih rendah dari tanda: tidak muncul.
        val lama = listOf(pembaruan("PLA Game", "com.pla.game", 10014))
        assertTrue(
            StoreLogic.pembaruanUntukDiberitahukan(
                lama, mapOf("com.pla.game" to 10015L)
            ).isEmpty()
        )
        // Keadaan sungguhan: belum terpasang / sudah terbaru bukan
        // pembaruan, hanya terpasang lebih lama dari katalog.
        val varian = Varian(
            "Universal", "universal", "pla-game", "terbit",
            "1.0.15", 10015, 1000, "https://contoh.invalid/a.apk"
        )
        assertEquals(Keadaan.BELUM_TERPASANG, StoreLogic.keadaan(null, varian))
        assertEquals(Keadaan.SUDAH_TERBARU, StoreLogic.keadaan(10015, varian))
        assertEquals(Keadaan.SUDAH_TERBARU, StoreLogic.keadaan(10016, varian))
        assertEquals(Keadaan.ADA_PEMBARUAN, StoreLogic.keadaan(10014, varian))
    }

    @Test
    fun notifikasiBatasWaktuDanTeks() {
        // Hilang sendiri sekitar 10 menit.
        assertEquals(600_000L, StoreLogic.BATAS_TAMPIL_NOTIFIKASI_MS)
        assertEquals(
            "Pembaruan tersedia: PLA Game. " +
                "Ketuk untuk membuka PLA Store dan memperbarui.",
            StoreLogic.teksNotifikasiPembaruan(
                listOf(pembaruan("PLA Game", "com.pla.game", 10015))
            )
        )
        val teksBanyak = StoreLogic.teksNotifikasiPembaruan(
            listOf(
                pembaruan("PLA Game", "com.pla.game", 10015),
                pembaruan("PLA Player", "com.pla.player", 10063)
            )
        )
        assertTrue(teksBanyak.contains("2 aplikasi"))
        assertTrue(teksBanyak.contains("PLA Game, PLA Player"))
    }
}
