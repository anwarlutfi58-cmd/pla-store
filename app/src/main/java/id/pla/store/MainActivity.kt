package id.pla.store

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

    private lateinit var wadahDaftar: LinearLayout
    private lateinit var gulirDaftar: ScrollView
    private lateinit var wadahDetail: LinearLayout
    private lateinit var teksStatusAtas: TextView
    private var katalog: Katalog? = null

    /** Keadaan proses per paket: status teks + pengunduh aktif. */
    private class ProsesBaris(
        val teksStatus: TextView,
        val bilahKemajuan: ProgressBar,
        val tombolUtama: Button,
        val tombolBatal: Button,
        var pengunduh: Downloader? = null,
        var sedangProses: Boolean = false
    )

    private val prosesPerPaket = mutableMapOf<String, ProsesBaris>()
    private val aplikasiPerPaket = mutableMapOf<String, Aplikasi>()

    private val penerimaStatusPasang = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Installer.ACTION_STATUS) return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
            val namaPaket = intent.getStringExtra(Installer.EXTRA_PACKAGE) ?: return
            val labelVarian = intent.getStringExtra(Installer.EXTRA_LABEL_VARIAN)
            val proses = prosesPerPaket[namaPaket] ?: return
            val namaAplikasi = aplikasiPerPaket[namaPaket]?.nama ?: namaPaket
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    proses.teksStatus.text = "Memasang: menunggu persetujuan Anda di layar sistem."
                    @Suppress("DEPRECATION")
                    val intentKonfirmasi = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (intentKonfirmasi != null) {
                        intentKonfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intentKonfirmasi)
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    proses.sedangProses = false
                    // Memori cerdas: ingat varian yang berhasil terpasang.
                    if (!labelVarian.isNullOrBlank()) {
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(kunciVarianTerakhir(namaPaket), labelVarian)
                            .apply()
                    }
                    proses.teksStatus.text = "Selesai: $namaAplikasi berhasil terpasang."
                    proses.bilahKemajuan.visibility = View.GONE
                    proses.tombolBatal.visibility = View.GONE
                    umumkan("$namaAplikasi selesai, berhasil terpasang.")
                    muatDanTampilkan()
                }
                else -> {
                    proses.sedangProses = false
                    val sebab = Installer.pesanStatus(
                        status,
                        intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    )
                    proses.teksStatus.text = "Gagal: $sebab"
                    proses.bilahKemajuan.visibility = View.GONE
                    proses.tombolBatal.visibility = View.GONE
                    proses.tombolUtama.isEnabled = true
                    umumkan("$namaAplikasi gagal dipasang. $sebab")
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
        val judul = TextView(this).apply {
            text = "PLA Store"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            contentDescription = "PLA Store, toko aplikasi Lutfi Anwar"
        }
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
        akar.addView(
            tombolSegarkan,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(penerimaStatusPasang, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(penerimaStatusPasang, filter)
        }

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
        teksStatusAtas.announceForAccessibility(teks)
    }

    private fun muatDanTampilkan() {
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
        val teksTombol = StoreLogic.teksTombol(keadaan)

        wadahDetail.removeAllViews()
        wadahDetail.addView(Button(this).apply {
            text = "Kembali"
            contentDescription = "Kembali ke daftar aplikasi"
            setOnClickListener {
                wadahDetail.visibility = View.GONE
                (wadahDetail.parent as View).visibility = View.GONE
                gulirDaftar.visibility = View.VISIBLE
                katalog.let { tampilkanKatalog(it) }
            }
        })
        wadahDetail.addView(TextView(this).apply {
            text = aplikasi.nama
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(2))
        })
        wadahDetail.addView(TextView(this).apply {
            text = "M Lutfi Anwar"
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

        val tombolUtama = Button(this).apply {
            text = teksTombol
            contentDescription = "$teksTombol ${aplikasi.nama}"
            isEnabled = keadaan == Keadaan.BELUM_TERPASANG ||
                keadaan == Keadaan.ADA_PEMBARUAN ||
                keadaan == Keadaan.SUDAH_TERBARU
        }
        wadahDetail.addView(tombolUtama)
        val tombolBatal = Button(this).apply {
            text = "Batal"
            contentDescription = "Batal mengunduh ${aplikasi.nama}"
            visibility = View.GONE
        }
        wadahDetail.addView(tombolBatal)
        val proses = ProsesBaris(teksStatus, bilahKemajuan, tombolUtama, tombolBatal)
        prosesPerPaket[aplikasi.packageName] = proses
        tombolBatal.setOnClickListener { proses.pengunduh?.batalkan() }
        tombolUtama.setOnClickListener {
            when (keadaan) {
                Keadaan.SUDAH_TERBARU -> bukaAplikasi(aplikasi)
                Keadaan.BELUM_TERPASANG, Keadaan.ADA_PEMBARUAN -> {
                    if (varian != null) mulaiUnduhDanPasang(aplikasi, varian, katalog, proses)
                }
                else -> { }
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
        umumkan("Detail ${aplikasi.nama}, oleh M Lutfi Anwar. $keteranganSingkat")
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
        proses.tombolUtama.isEnabled = false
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
                        proses.tombolUtama.isEnabled = true
                        umumkan(proses.teksStatus.text.toString())
                    }
                    is Downloader.Hasil.Gagal -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text = "Gagal: ${hasil.sebab}"
                        proses.tombolUtama.isEnabled = true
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
            runOnUiThread {
                when {
                    paketApk != aplikasi.packageName -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text =
                            "Gagal: berkas yang terunduh bukan ${aplikasi.nama}, pemasangan ditolak."
                        proses.tombolUtama.isEnabled = true
                        umumkan(proses.teksStatus.text.toString())
                    }
                    !StoreLogic.sidikCocok(daftarSidik, katalog.sidikJariWajib) -> {
                        proses.sedangProses = false
                        proses.bilahKemajuan.visibility = View.GONE
                        proses.teksStatus.text =
                            "Gagal: tanda tangan ${aplikasi.nama} tidak cocok dengan kunci PLA resmi, " +
                                "pemasangan ditolak demi keamanan."
                        proses.tombolUtama.isEnabled = true
                        umumkan(proses.teksStatus.text.toString())
                    }
                    else -> {
                        proses.teksStatus.text = "Memasang ${aplikasi.nama}…"
                        umumkan("Memasang ${aplikasi.nama}.")
                        try {
                            Installer.pasang(
                                this, berkasApk, aplikasi.packageName, varian.label
                            )
                        } catch (e: Exception) {
                            proses.sedangProses = false
                            proses.bilahKemajuan.visibility = View.GONE
                            proses.teksStatus.text =
                                "Gagal: pemasangan tidak bisa dimulai. ${e.message ?: ""}".trim()
                            proses.tombolUtama.isEnabled = true
                            umumkan(proses.teksStatus.text.toString())
                        }
                    }
                }
            }
        }
    }
}
