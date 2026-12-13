package id.pla.store

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.pm.PackageInstaller
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread

/**
 * PLA Store: toko aplikasi Lutfi Anwar.
 * Daftar vertikal rapi, satu aplikasi satu baris utuh, Bahasa Indonesia,
 * ramah TalkBack/CSR: satu baris satu pengumuman utuh.
 */
class MainActivity : Activity() {

    companion object {
        const val PREFS = "pla_store"
        private const val KUNCI_JENIS_HP = "jenis_hp"
        fun kunciVarianTerakhir(namaPaket: String) = "varian_terakhir_$namaPaket"
    }

    private lateinit var akarToko: LinearLayout
    private lateinit var judulToko: TextView
    private lateinit var wadahTombolAtas: LinearLayout
    private lateinit var tombolSegarkanToko: Button
    private lateinit var tombolPerbaruiToko: Button
    private lateinit var prosesToko: ProsesBaris
    private var rilisTokoTerbaru: RilisToko? = null
    private var versiTokoTerakhirDiumumkan: Long = 0L
    private lateinit var wadahDaftar: LinearLayout
    private lateinit var gulirDaftar: ScrollView
    private lateinit var wadahDetail: LinearLayout
    private lateinit var teksStatusAtas: TextView
    private var katalog: Katalog? = null

    /** Paket yang halaman detailnya sedang terbuka, null bila di beranda. */
    private var detailTerbukaPaket: String? = null

    /** Keadaan proses per paket: status teks + pengunduh aktif. */
    private class ProsesBaris(
        val teksStatus: TextView,
        val bilahKemajuan: ProgressBar,
        val tombolUtama: Button,
        val tombolBatal: Button,
        val tombolLain: List<Button> = emptyList(),
        var pengunduh: Downloader? = null,
        var sedangProses: Boolean = false
    ) {
        fun aturTombolAktif(aktif: Boolean) {
            tombolUtama.isEnabled = aktif
            tombolLain.forEach { it.isEnabled = aktif }
        }
    }

    private val prosesPerPaket = mutableMapOf<String, ProsesBaris>()
    private val aplikasiPerPaket = mutableMapOf<String, Aplikasi>()

    private val penerimaStatusPasang = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Installer.ACTION_STATUS) return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
            val namaPaket = intent.getStringExtra(Installer.EXTRA_PACKAGE) ?: return
            val labelVarian = intent.getStringExtra(Installer.EXTRA_LABEL_VARIAN)
            val aksi = intent.getStringExtra(Installer.EXTRA_AKSI) ?: Installer.AKSI_PASANG
            val proses = prosesPerPaket[namaPaket] ?: return
            val namaAplikasi = aplikasiPerPaket[namaPaket]?.nama ?: namaPaket
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    proses.teksStatus.visibility = View.VISIBLE
                    proses.teksStatus.text = if (aksi == Installer.AKSI_UNINSTALL) {
                        "Menghapus: menunggu persetujuan Anda di layar sistem."
                    } else {
                        "Memasang: menunggu persetujuan Anda di layar sistem."
                    }
                    @Suppress("DEPRECATION")
                    val intentKonfirmasi = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (intentKonfirmasi != null) {
                        intentKonfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intentKonfirmasi)
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    proses.sedangProses = false
                    if (aksi == Installer.AKSI_UNINSTALL) {
                        umumkan("$namaAplikasi selesai dihapus.")
                    } else {
                        // Memori cerdas: ingat varian yang berhasil terpasang.
                        if (!labelVarian.isNullOrBlank()) {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(kunciVarianTerakhir(namaPaket), labelVarian)
                                .apply()
                        }
                        umumkan("$namaAplikasi selesai, berhasil terpasang.")
                    }
                    // Keadaan tombol langsung berubah tanpa segarkan manual:
                    // detail yang terbuka digambar ulang, beranda dimuat ulang.
                    segarkanTampilanSesudahProses(namaPaket)
                }
                else -> {
                    proses.sedangProses = false
                    val sebab = Installer.pesanStatus(
                        status,
                        intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    )
                    proses.teksStatus.visibility = View.VISIBLE
                    proses.teksStatus.text = "Gagal: $sebab"
                    proses.bilahKemajuan.visibility = View.GONE
                    proses.tombolBatal.visibility = View.GONE
                    proses.aturTombolAktif(true)
                    umumkan(
                        if (aksi == Installer.AKSI_UNINSTALL) {
                            "$namaAplikasi gagal dihapus. $sebab"
                        } else {
                            "$namaAplikasi gagal dipasang. $sebab"
                        }
                    )
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val akar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        akarToko = akar
        val judul = TextView(this).apply {
            text = "PLA Store"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            contentDescription = "PLA Store, toko aplikasi Lutfi Anwar"
        }
        judulToko = judul
        akar.addView(judul)

        val perangkat64 = KatalogLoader.perangkat64Bit()
        // Memori cerdas: ingat jenis HP pengguna.
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KUNCI_JENIS_HP, if (perangkat64) "64-bit" else "32-bit")
            .apply()

        teksStatusAtas = TextView(this).apply {
            text = "HP ${if (perangkat64) "64-bit" else "32-bit"} • berkas dipilih otomatis"
            textSize = 14f
            setPadding(0, dp(4), 0, dp(4))
        }
        akar.addView(teksStatusAtas)

        val tombolSegarkan = Button(this).apply {
            text = "Segarkan"
            contentDescription = "Segarkan daftar aplikasi"
            setOnClickListener { muatDanTampilkan() }
        }
        tombolSegarkanToko = tombolSegarkan
        // Update diri (perintah Lutfi 12 Des 2026): tombol
        // "Perbarui PLA Store" di sebelah Segarkan, hanya tampil bila
        // ada versi toko lebih baru. Bila sudah terbaru, disembunyikan
        // supaya beranda tetap bersih.
        val tombolPerbarui = Button(this).apply {
            text = "Perbarui PLA Store"
            contentDescription = "Perbarui PLA Store"
            visibility = View.GONE
            setOnClickListener { mulaiUpdateToko() }
        }
        tombolPerbaruiToko = tombolPerbarui
        wadahTombolAtas = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                tombolSegarkan,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(
                tombolPerbarui,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        akar.addView(
            wadahTombolAtas,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        // Kemajuan update diri toko: bilah, status, dan Batal.
        val bilahToko = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            contentDescription = "Kemajuan unduhan PLA Store"
        }
        akar.addView(bilahToko)
        val statusToko = TextView(this).apply {
            textSize = 15f
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        akar.addView(statusToko)
        val batalToko = Button(this).apply {
            text = "Batal"
            contentDescription = "Batal mengunduh PLA Store"
            visibility = View.GONE
        }
        akar.addView(
            batalToko,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        prosesToko = ProsesBaris(statusToko, bilahToko, tombolPerbarui, batalToko)
        batalToko.setOnClickListener { prosesToko.pengunduh?.batalkan() }

        wadahDaftar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gulirDaftar = ScrollView(this).apply { addView(wadahDaftar) }
        wadahDetail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val gulirDetail = ScrollView(this).apply { addView(wadahDetail); visibility = View.GONE }
        akar.addView(
            gulirDetail,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        akar.addView(
            gulirDaftar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        setContentView(akar)

        val filter = IntentFilter(Installer.ACTION_STATUS)
        // Penerima status pemasangan hanya untuk aplikasi sendiri di
        // semua versi Android, tidak pernah diekspor ke aplikasi lain.
        ContextCompat.registerReceiver(
            this, penerimaStatusPasang, filter, ContextCompat.RECEIVER_NOT_EXPORTED
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        UpdateCheckWorker.jadwalkan(this)
        muatDanTampilkan()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(penerimaStatusPasang)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun dp(nilai: Int): Int = (nilai * resources.displayMetrics.density).toInt()

    private fun umumkan(teks: String) {
        akarToko.announceForAccessibility(teks)
    }

    /**
     * Kepala beranda (judul toko, tulisan jenis HP, tombol Segarkan)
     * hanya tampil di beranda. Di halaman detail kepala itu disembunyikan
     * supaya bersih ala Google Play Store.
     */
    private fun aturKepalaBeranda(tampil: Boolean) {
        val visibilitas = if (tampil) View.VISIBLE else View.GONE
        judulToko.visibility = visibilitas
        teksStatusAtas.visibility = visibilitas
        wadahTombolAtas.visibility = visibilitas
    }

    /** Sesudah pasang/uninstall selesai, gambar ulang tampilan saat ini. */
    private fun segarkanTampilanSesudahProses(namaPaket: String) {
        val katalogSaatIni = katalog
        val aplikasi = aplikasiPerPaket[namaPaket]
        if (detailTerbukaPaket == namaPaket && katalogSaatIni != null && aplikasi != null) {
            bukaDetail(aplikasi, katalogSaatIni, KatalogLoader.perangkat64Bit())
        } else {
            muatDanTampilkan()
        }
    }

    /**
     * Memeriksa versi PLA Store terbaru (setiap toko dibuka dan setiap
     * Segarkan ditekan). Bila ada yang lebih baru, tombol
     * "Perbarui PLA Store" tampil di sebelah Segarkan dan diumumkan
     * sekali per versi; bila sudah terbaru tombol disembunyikan.
     */
    private fun periksaUpdateToko() {
        if (prosesToko.sedangProses) return
        thread {
            val rilis = KatalogLoader.muatRilisTokoTerbaru()
            runOnUiThread {
                if (prosesToko.sedangProses) return@runOnUiThread
                if (rilis != null) rilisTokoTerbaru = rilis
                val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, packageName)
                val tampil = StoreLogic.tombolPerbaruiTokoTampil(
                    kodeTerpasang, rilisTokoTerbaru
                )
                tombolPerbaruiToko.visibility = if (tampil) View.VISIBLE else View.GONE
                val rilisSaatIni = rilisTokoTerbaru
                if (tampil && rilisSaatIni != null) {
                    tombolPerbaruiToko.contentDescription =
                        StoreLogic.labelTombolPerbaruiToko(rilisSaatIni)
                    if (rilisSaatIni.versionCode != versiTokoTerakhirDiumumkan) {
                        versiTokoTerakhirDiumumkan = rilisSaatIni.versionCode
                        umumkan(
                            "Ada pembaruan PLA Store versi ${rilisSaatIni.versionName}. " +
                                "Tombol Perbarui PLA Store ada di sebelah tombol Segarkan."
                        )
                    }
                }
            }
        }
    }

    /** Sekali ketuk: unduh dan pasang PLA Store terbaru menimpa diri sendiri. */
    private fun mulaiUpdateToko() {
        val rilis = rilisTokoTerbaru ?: return
        val katalogSaatIni = katalog ?: return
        val aplikasiToko = Aplikasi(
            nama = "PLA Store",
            packageName = packageName,
            repo = "pla-store",
            catatan = "",
            ikonUrl = "",
            varian = listOf(
                Varian(
                    label = "Universal",
                    abi = "universal",
                    repo = "pla-store",
                    status = "terbit",
                    versionName = rilis.versionName,
                    versionCode = rilis.versionCode,
                    ukuranByte = rilis.ukuranByte,
                    url = rilis.url
                )
            )
        )
        aplikasiPerPaket[packageName] = aplikasiToko
        prosesPerPaket[packageName] = prosesToko
        mulaiUnduhDanPasang(
            aplikasiToko, aplikasiToko.varian.first(), katalogSaatIni, prosesToko
        )
    }

    private fun muatDanTampilkan() {
        periksaUpdateToko()
        teksStatusAtas.text = "Memuat…"
        thread {
            val hasil = try {
                KatalogLoader.muat(this)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (hasil == null) {
                    teksStatusAtas.text = "Gagal memuat. Periksa internet, lalu tekan Segarkan."
                    umumkan(teksStatusAtas.text.toString())
                } else {
                    katalog = hasil
                    tampilkanKatalog(hasil)
                }
            }
        }
    }

    private fun tampilkanKatalog(katalog: Katalog) {
        wadahDaftar.removeAllViews()
        prosesPerPaket.clear()
        aplikasiPerPaket.clear()
        // Proses update diri toko jangan ikut terhapus gambar ulang katalog.
        prosesPerPaket[packageName] = prosesToko
        aplikasiPerPaket[packageName] = Aplikasi(
            nama = "PLA Store", packageName = packageName, repo = "pla-store",
            catatan = "", ikonUrl = "", varian = emptyList()
        )
        val perangkat64 = KatalogLoader.perangkat64Bit()
        val labelBitHp = if (perangkat64) "64-bit" else "32-bit"
        teksStatusAtas.text = "HP $labelBitHp • berkas dipilih otomatis"

        for (aplikasi in katalog.aplikasi) {
            aplikasiPerPaket[aplikasi.packageName] = aplikasi
            wadahDaftar.addView(buatBaris(aplikasi, katalog, perangkat64))
        }
        if (katalog.aplikasi.isEmpty()) {
            wadahDaftar.addView(TextView(this).apply {
                text = "Belum ada aplikasi di katalog."
                textSize = 16f
            })
        }
    }

    private fun buatBaris(aplikasi: Aplikasi, katalog: Katalog, perangkat64: Boolean): View {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val varian = StoreLogic.pilihVarian(
            aplikasi,
            perangkat64,
            prefs.getString(kunciVarianTerakhir(aplikasi.packageName), null)
        )
        val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, aplikasi.packageName)
        val namaVersiTerpasang = KatalogLoader.versionNameTerpasang(this, aplikasi.packageName)
        val keadaan = StoreLogic.keadaan(kodeTerpasang, varian)
        val teksTombol = StoreLogic.teksTombol(keadaan)

        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(14))
            isFocusable = true
        }

        // Kepala baris ala Play Store: ikon + nama, tanpa teks berlebih.
        val kepala = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val ikon = TextView(this).apply {
            text = aplikasi.nama.take(1).uppercase()
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF1565C0.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        kepala.addView(ikon)
        val namaDanPengembang = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        namaDanPengembang.addView(TextView(this).apply {
            text = aplikasi.nama
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
        })
        namaDanPengembang.addView(TextView(this).apply {
            text = "M Lutfi Anwar"
            textSize = 13f
        })
        kepala.addView(namaDanPengembang)
        baris.addView(kepala)

        // Keterangan singkat satu baris: status • versi • ukuran • label bit.
        val keteranganSingkat = buildList {
            add(StoreLogic.keteranganKeadaan(keadaan))
            if (varian != null && varian.versionName.isNotBlank()) {
                add("versi ${varian.versionName}")
            }
            if (varian != null && varian.ukuranByte > 0) {
                add(StoreLogic.formatMB(varian.ukuranByte))
            }
            if (varian != null) add(varian.label)
        }.joinToString(" • ")
        val keteranganVersi = buildString {
            append(StoreLogic.keteranganKeadaan(keadaan))
            if (varian != null) {
                append(", berkas ${varian.label} untuk HP ini")
                if (varian.versionName.isNotBlank()) {
                    append(", versi terbaru ${varian.versionName}")
                }
                if (varian.ukuranByte > 0) {
                    append(", ukuran ${StoreLogic.formatMB(varian.ukuranByte)}")
                }
            }
            if (kodeTerpasang != null && !namaVersiTerpasang.isNullOrBlank()) {
                append(", terpasang versi $namaVersiTerpasang")
            }
            append(".")
        }
        baris.addView(TextView(this).apply {
            text = keteranganSingkat
            textSize = 14f
            setPadding(0, dp(6), 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })

        val bilahKemajuan = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            contentDescription = "Kemajuan unduhan ${aplikasi.nama}"
        }
        baris.addView(bilahKemajuan)

        val teksStatus = TextView(this).apply {
            textSize = 15f
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        baris.addView(teksStatus)

        val tombolUtama = Button(this).apply {
            text = teksTombol
            contentDescription = "$teksTombol ${aplikasi.nama}"
            isEnabled = keadaan == Keadaan.BELUM_TERPASANG ||
                keadaan == Keadaan.ADA_PEMBARUAN ||
                keadaan == Keadaan.SUDAH_TERBARU
        }
        baris.addView(
            tombolUtama,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val tombolBatal = Button(this).apply {
            text = "Batal"
            contentDescription = "Batal mengunduh ${aplikasi.nama}"
            visibility = View.GONE
        }
        baris.addView(
            tombolBatal,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val proses = ProsesBaris(teksStatus, bilahKemajuan, tombolUtama, tombolBatal)
        prosesPerPaket[aplikasi.packageName] = proses

        tombolBatal.setOnClickListener {
            proses.pengunduh?.batalkan()
        }
        tombolUtama.setOnClickListener {
            when (keadaan) {
                Keadaan.SUDAH_TERBARU -> bukaAplikasi(aplikasi)
                Keadaan.BELUM_TERPASANG, Keadaan.ADA_PEMBARUAN -> {
                    if (varian != null) mulaiUnduhDanPasang(aplikasi, varian, katalog, proses)
                }
                else -> { /* tombol nonaktif untuk keadaan lain */ }
            }
        }

        // Satu baris satu pengumuman utuh untuk pembaca layar.
        baris.contentDescription =
            "${aplikasi.nama}, oleh M Lutfi Anwar. $keteranganVersi Tombol: $teksTombol. " +
                "Ketuk untuk membuka detail dan catatan pembaruan."
        baris.setOnClickListener { bukaDetail(aplikasi, katalog, perangkat64) }

        // Garis pemisah antarbaris.
        val pemisah = View(this).apply {
            setBackgroundColor(0xFFCCCCCC.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
            )
        }
        val pembungkus = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            addView(baris)
            addView(pemisah)
        }
        return pembungkus
    }


    /**
     * Halaman detail aplikasi ala Google Play Store: catatan pembaruan
     * ("Yang baru") hanya tampil di sini, tidak memenuhi daftar utama
     * maupun layar unduhan.
     */
    private fun bukaDetail(aplikasi: Aplikasi, katalog: Katalog, perangkat64: Boolean) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val varian = StoreLogic.pilihVarian(
            aplikasi,
            perangkat64,
            prefs.getString(kunciVarianTerakhir(aplikasi.packageName), null)
        )
        val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, aplikasi.packageName)
        val keadaan = StoreLogic.keadaan(kodeTerpasang, varian)
        detailTerbukaPaket = aplikasi.packageName
        // Kepala beranda disembunyikan: detail bersih ala Play Store.
        aturKepalaBeranda(false)

        // Kepala detail: hanya Kembali, nama aplikasi, M Lutfi Anwar.
        val kepala = StoreLogic.elemenKepalaDetail(aplikasi.nama)
        wadahDetail.removeAllViews()
        wadahDetail.addView(Button(this).apply {
            text = kepala[0]
            contentDescription = "Kembali ke daftar aplikasi"
            setOnClickListener {
                detailTerbukaPaket = null
                wadahDetail.visibility = View.GONE
                (wadahDetail.parent as View).visibility = View.GONE
                gulirDaftar.visibility = View.VISIBLE
                aturKepalaBeranda(true)
                katalog.let { tampilkanKatalog(it) }
            }
        })
        wadahDetail.addView(TextView(this).apply {
            text = kepala[1]
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(2))
        })
        wadahDetail.addView(TextView(this).apply {
            text = kepala[2]
            textSize = 14f
            contentDescription = "Pengembang: M Lutfi Anwar"
            setPadding(0, 0, 0, dp(4))
        })
        val keteranganSingkat = buildList {
            add(StoreLogic.keteranganKeadaan(keadaan))
            if (varian != null && varian.versionName.isNotBlank()) {
                add("versi ${varian.versionName}")
            }
            if (varian != null && varian.ukuranByte > 0) {
                add(StoreLogic.formatMB(varian.ukuranByte))
            }
            if (varian != null) add(varian.label)
        }.joinToString(" • ")
        wadahDetail.addView(TextView(this).apply {
            text = keteranganSingkat
            textSize = 15f
        })

        val bilahKemajuan = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            contentDescription = "Kemajuan unduhan ${aplikasi.nama}"
        }
        wadahDetail.addView(bilahKemajuan)
        val teksStatus = TextView(this).apply {
            textSize = 15f
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        wadahDetail.addView(teksStatus)

        // Tombol detail ala Play Store: sesudah terpasang ada Uninstall
        // dan Buka; Perbarui aplikasi tampil menonjol bila ada versi baru.
        val daftarTombol = StoreLogic.tombolDetail(keadaan)
        val tombolPerTeks = mutableMapOf<String, Button>()
        for (teks in daftarTombol) {
            tombolPerTeks[teks] = Button(this).apply {
                text = teks
                contentDescription = "$teks ${aplikasi.nama}"
                isEnabled = keadaan == Keadaan.BELUM_TERPASANG ||
                    keadaan == Keadaan.ADA_PEMBARUAN ||
                    keadaan == Keadaan.SUDAH_TERBARU
            }
        }
        // Tombol utama (Instal/Perbarui, atau Buka bila hanya itu) selebar layar.
        val teksUtama = daftarTombol.firstOrNull {
            it == "Instal aplikasi" || it == "Perbarui aplikasi"
        } ?: daftarTombol.first()
        val tombolUtama = tombolPerTeks.getValue(teksUtama)
        if (teksUtama == "Instal aplikasi" || teksUtama == "Perbarui aplikasi" ||
            !tombolPerTeks.containsKey("Uninstall")
        ) {
            wadahDetail.addView(
                tombolUtama,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        // Pasangan Uninstall dan Buka berdampingan seperti Play Store.
        val tombolUninstall = tombolPerTeks["Uninstall"]
        val tombolBuka = tombolPerTeks["Buka"]
        if (tombolUninstall != null && tombolBuka != null) {
            val barisTombol = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            barisTombol.addView(
                tombolUninstall,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            barisTombol.addView(
                tombolBuka,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            wadahDetail.addView(barisTombol)
        }
        val tombolBatal = Button(this).apply {
            text = "Batal"
            contentDescription = "Batal mengunduh ${aplikasi.nama}"
            visibility = View.GONE
        }
        wadahDetail.addView(tombolBatal)
        val proses = ProsesBaris(
            teksStatus, bilahKemajuan, tombolUtama, tombolBatal,
            tombolPerTeks.values.filter { it !== tombolUtama }
        )
        prosesPerPaket[aplikasi.packageName] = proses
        tombolBatal.setOnClickListener { proses.pengunduh?.batalkan() }
        tombolUtama.setOnClickListener {
            when (teksUtama) {
                "Buka" -> bukaAplikasi(aplikasi)
                "Instal aplikasi", "Perbarui aplikasi" -> {
                    if (varian != null) mulaiUnduhDanPasang(aplikasi, varian, katalog, proses)
                }
                else -> { }
            }
        }
        tombolBuka?.setOnClickListener { bukaAplikasi(aplikasi) }
        tombolUninstall?.setOnClickListener {
            if (!proses.sedangProses) {
                proses.sedangProses = true
                proses.aturTombolAktif(false)
                teksStatus.visibility = View.VISIBLE
                teksStatus.text =
                    "Menghapus ${aplikasi.nama}: menunggu persetujuan Anda di layar sistem."
                umumkan("Menghapus ${aplikasi.nama}.")
                try {
                    Installer.uninstall(this, aplikasi.packageName)
                } catch (e: Exception) {
                    proses.sedangProses = false
                    proses.aturTombolAktif(true)
                    teksStatus.text =
                        "Gagal: penghapusan tidak bisa dimulai. ${e.message ?: ""}".trim()
                    umumkan(teksStatus.text.toString())
                }
            }
        }

        wadahDetail.addView(TextView(this).apply {
            text = "Yang baru"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(6))
        })
        wadahDetail.addView(TextView(this).apply {
            text = aplikasi.catatan.ifBlank {
                "${aplikasi.nama} update kali ini: belum ada catatan pembaruan."
            }
            textSize = 15f
        })

        gulirDaftar.visibility = View.GONE
        (wadahDetail.parent as View).visibility = View.VISIBLE
        wadahDetail.visibility = View.VISIBLE
        umumkan(
            "Detail ${aplikasi.nama}, oleh M Lutfi Anwar. $keteranganSingkat. " +
                "Tombol: ${daftarTombol.joinToString(", ")}."
        )
    }

    private fun bukaAplikasi(aplikasi: Aplikasi) {
        val intent = packageManager.getLaunchIntentForPackage(aplikasi.packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            umumkan("${aplikasi.nama} tidak bisa dibuka dari toko.")
        }
    }

    private fun mulaiUnduhDanPasang(
        aplikasi: Aplikasi,
        varian: Varian,
        katalog: Katalog,
        proses: ProsesBaris
    ) {
        if (proses.sedangProses) return

        if (!StoreLogic.urlUnduhanResmi(varian.url)) {
            proses.teksStatus.visibility = View.VISIBLE
            proses.teksStatus.text =
                "Gagal: alamat unduhan ${aplikasi.nama} tidak resmi, " +
                    "unduhan ditolak demi keamanan."
            umumkan(proses.teksStatus.text.toString())
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            proses.teksStatus.visibility = View.VISIBLE
            proses.teksStatus.text =
                "Gagal: PLA Store belum diizinkan memasang aplikasi. " +
                    "Izinkan dulu di layar pengaturan yang terbuka, lalu coba lagi."
            umumkan(proses.teksStatus.text.toString())
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
            }
            return
        }

        proses.sedangProses = true
        proses.aturTombolAktif(false)
        proses.tombolBatal.visibility = View.VISIBLE
        proses.bilahKemajuan.visibility = View.VISIBLE
        proses.bilahKemajuan.progress = 0
        proses.teksStatus.visibility = View.VISIBLE
        proses.teksStatus.text = "Menunggu: menyiapkan unduhan ${aplikasi.nama} ${varian.label}…"
        umumkan("Mengunduh ${aplikasi.nama}, berkas ${varian.label}.")

        val pengunduh = Downloader()
        proses.pengunduh = pengunduh
        val penanda = StoreLogic.PenandaKemajuan()
        val tujuan = File(File(cacheDir, "apks"), "${aplikasi.packageName}.apk")

        thread {
            val hasil = pengunduh.unduh(varian.url, tujuan) { terunduh, total, detik, kecepatan ->
                runOnUiThread {
                    val persen = StoreLogic.persenKemajuan(terunduh, total)
                    proses.bilahKemajuan.progress = persen
                    proses.teksStatus.text = StoreLogic.teksKemajuan(
                        terunduh, total, detik, kecepatan
                    )
                    penanda.tonggakBaru(persen)?.let { tonggak ->
                        umumkan(
                            "${aplikasi.nama} terunduh $tonggak persen, " +
                                "${StoreLogic.formatMB(terunduh)} dari ${StoreLogic.formatMB(total)}."
                        )
                    }
                }
            }
            runOnUiThread {
                proses.tombolBatal.visibility = View.GONE
                when (hasil) {
                    is Downloader.Hasil.Dibatalkan -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text = "Gagal: unduhan ${aplikasi.nama} dibatalkan."
                        proses.aturTombolAktif(true)
                        umumkan(proses.teksStatus.text.toString())
                    }
                    is Downloader.Hasil.Gagal -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text = "Gagal: ${hasil.sebab}"
                        proses.aturTombolAktif(true)
                        umumkan(proses.teksStatus.text.toString())
                    }
                    is Downloader.Hasil.Selesai -> {
                        proses.teksStatus.text =
                            "Memasang: memeriksa tanda tangan ${aplikasi.nama}…"
                        periksaDanPasang(aplikasi, varian, katalog, proses, hasil.berkas)
                    }
                }
            }
        }
    }

    private fun periksaDanPasang(
        aplikasi: Aplikasi,
        varian: Varian,
        katalog: Katalog,
        proses: ProsesBaris,
        berkasApk: File
    ) {
        thread {
            val daftarSidik = try {
                Installer.daftarSidikJari(this, berkasApk)
            } catch (_: Exception) {
                emptyList()
            }
            val paketApk = try {
                Installer.namaPaketApk(this, berkasApk)
            } catch (_: Exception) {
                null
            }
            val kodeApk = try {
                Installer.versionCodeApk(this, berkasApk)
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                when {
                    paketApk != aplikasi.packageName -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text =
                            "Gagal: berkas yang terunduh bukan ${aplikasi.nama}, pemasangan ditolak."
                        proses.aturTombolAktif(true)
                        umumkan(proses.teksStatus.text.toString())
                    }
                    !StoreLogic.apkLayakPasang(
                        paketApk, aplikasi.packageName,
                        kodeApk, varian.versionCode, daftarSidik
                    ) -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text =
                            "Gagal: tanda tangan atau versi ${aplikasi.nama} tidak cocok " +
                                "dengan kunci PLA resmi dan katalog, " +
                                "pemasangan ditolak demi keamanan."
                        proses.aturTombolAktif(true)
                        umumkan(proses.teksStatus.text.toString())
                    }
                    else -> {
                        // Sekali ketuk langsung sampai terpasang: senyap bila
                        // Android mengizinkan, konfirmasi sistem bila wajib.
                        val sudahTerpasang =
                            KatalogLoader.versionCodeTerpasang(this, aplikasi.packageName) != null
                        val senyap = StoreLogic.instalSenyapBoleh(
                            Build.VERSION.SDK_INT,
                            sudahTerpasang,
                            Installer.tokoPemasangTercatat(this, aplikasi.packageName)
                        )
                        proses.teksStatus.text = if (senyap) {
                            "Memasang ${aplikasi.nama} otomatis…"
                        } else {
                            "Memasang ${aplikasi.nama}… bila layar konfirmasi " +
                                "sistem muncul, setujui di sana."
                        }
                        umumkan("Memasang ${aplikasi.nama}.")
                        try {
                            Installer.pasang(
                                this, berkasApk, aplikasi.packageName, varian.label, senyap
                            )
                        } catch (e: Exception) {
                            proses.sedangProses = false
                            proses.bilahKemajuan.visibility = View.GONE
                            proses.teksStatus.text =
                                "Gagal: pemasangan tidak bisa dimulai. ${e.message ?: ""}".trim()
                            proses.aturTombolAktif(true)
                            umumkan(proses.teksStatus.text.toString())
                        }
                    }
                }
            }
        }
    }
}
