package id.pla.store

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import id.pla.design.PlaEmptyState
import id.pla.design.PlaIcons
import id.pla.design.PlaInfoRow
import id.pla.design.PlaLiveStatus
import id.pla.design.PlaLoading
import id.pla.design.PlaProgress
import id.pla.design.PlaPrimaryButton
import id.pla.design.PlaScreen
import id.pla.design.PlaSecondaryButton
import id.pla.design.PlaSectionTitle
import id.pla.design.PlaSpacing
import id.pla.design.PlaTheme
import id.pla.design.PlaTopBar
import java.io.File
import kotlin.concurrent.thread

/**
 * PLA Store: toko aplikasi Lutfi Anwar.
 *
 * Layar memakai sistem desain PLA bersama (id.pla.design.PlaDesign,
 * sama persis dengan PLA Installer): Compose Material 3, token warna
 * terang/gelap mengikuti sistem, baris daftar seragam, tombol pil,
 * teks pendek. Beranda langsung daftar aplikasi; catatan pembaruan
 * di halaman detail; penjelasan panjang di Bantuan.
 *
 * Logika tidak berubah: katalog dari raw.githubusercontent dengan
 * cadangan salinan lalu assets, varian dipilih otomatis, unduh dan
 * pasang dari URL rilis langsung, sidik jari wajib diperiksa sebelum
 * memasang. Ramah tunanetra: satu baris satu perhentian pembaca
 * layar dengan pengumuman utuh pendek, tombol menyebut tindakan.
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val PREFS = "pla_store"
        private const val KUNCI_JENIS_HP = "jenis_hp"
        private const val KUNCI_VERSI_TERAKHIR_DIBUKA = "versi_terakhir_dibuka"
        private const val KUNCI_SUDAH_DIPERBARUI_KE = "sudah_diperbarui_ke_versi"
        fun kunciVarianTerakhir(namaPaket: String) = "varian_terakhir_$namaPaket"
    }

    /** Keadaan proses per paket, dibaca langsung oleh layar Compose. */
    private class ProsesBaris {
        var status by mutableStateOf<String?>(null)
        /** Hasil akhir penting: diumumkan sopan lewat live region. */
        var hasil by mutableStateOf<String?>(null)
        var persen by mutableStateOf(0)
        var tampilKemajuan by mutableStateOf(false)
        var tampilBatal by mutableStateOf(false)
        var tombolAktif by mutableStateOf(true)
        var sedangProses by mutableStateOf(false)
        var pengunduh: Downloader? = null

        fun aturTombolAktif(aktif: Boolean) {
            tombolAktif = aktif
        }

        fun selesai() {
            sedangProses = false
            tampilKemajuan = false
            tampilBatal = false
            tombolAktif = true
        }
    }

    private val prosesPerPaket = mutableStateMapOf<String, ProsesBaris>()
    private val aplikasiPerPaket = mutableMapOf<String, Aplikasi>()
    private val prosesToko = ProsesBaris()

    private var katalog by mutableStateOf<Katalog?>(null)
    private var memuat by mutableStateOf(true)
    private var gagalMuat by mutableStateOf(false)
    private var detailPaket by mutableStateOf<String?>(null)
    private var bantuanTerbuka by mutableStateOf(false)
    private var panduanTerbuka by mutableStateOf(false)
    private var penandaSegar by mutableStateOf(0)
    private var tampilPerbaruiToko by mutableStateOf(false)
    private var labelPerbaruiToko by mutableStateOf("Perbarui PLA Store")
    private var keteranganPerbaruiToko by mutableStateOf("")
    private var rilisTokoTerbaru: RilisToko? = null
    private var versiTokoTerakhirDiumumkan: Long = 0L
    /** Pengumuman umum terakhir, tinggal di layar sebagai live region. */
    private var statusUmum by mutableStateOf<String?>(null)
    /** Penanda persisten: PLA Store sudah diperbarui ke versi ini. */
    private var sudahDiperbaruiKeVersi by mutableStateOf<String?>(null)
    private var tampilKonfirmasiAturUlangKatalog by mutableStateOf(false)

    private fun prosesUntuk(namaPaket: String): ProsesBaris =
        prosesPerPaket.getOrPut(namaPaket) { ProsesBaris() }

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
                    proses.status = "Menunggu persetujuan di layar sistem"
                    proses.hasil = if (aksi == Installer.AKSI_UNINSTALL) {
                        "Menghapus $namaAplikasi: menunggu persetujuan di layar sistem"
                    } else {
                        "Memasang $namaAplikasi: menunggu persetujuan di layar sistem"
                    }
                    umumkan(
                        if (aksi == Installer.AKSI_UNINSTALL) {
                            "Menghapus $namaAplikasi: menunggu persetujuan Anda di layar sistem."
                        } else {
                            "Memasang $namaAplikasi: menunggu persetujuan Anda di layar sistem."
                        }
                    )
                    @Suppress("DEPRECATION")
                    val intentKonfirmasi = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (intentKonfirmasi != null) {
                        intentKonfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intentKonfirmasi)
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    proses.selesai()
                    proses.status = null
                    if (aksi == Installer.AKSI_UNINSTALL) {
                        proses.hasil = "$namaAplikasi selesai dihapus"
                        umumkan("$namaAplikasi selesai dihapus.")
                    } else {
                        proses.hasil = "$namaAplikasi berhasil terpasang"
                        // Memori cerdas: ingat varian yang berhasil terpasang.
                        if (!labelVarian.isNullOrBlank()) {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(kunciVarianTerakhir(namaPaket), labelVarian)
                                .apply()
                        }
                        umumkan("$namaAplikasi selesai, berhasil terpasang.")
                    }
                    // Keadaan tombol langsung berubah tanpa segarkan manual.
                    segarkanTampilanSesudahProses(namaPaket)
                }
                else -> {
                    proses.selesai()
                    val sebab = Installer.pesanStatus(
                        status,
                        intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    )
                    proses.status = "Gagal: $sebab"
                    proses.hasil = if (aksi == Installer.AKSI_UNINSTALL) {
                        "$namaAplikasi gagal dihapus. $sebab"
                    } else {
                        "$namaAplikasi gagal dipasang. $sebab"
                    }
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

        // Bilah status mengikuti token latar PLA terang/gelap.
        val night = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        window.statusBarColor = if (night) 0xFF101410.toInt() else 0xFFF7FAF5.toInt()
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !night

        val perangkat64 = KatalogLoader.perangkat64Bit()
        // Memori cerdas: ingat jenis HP pengguna.
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KUNCI_JENIS_HP, if (perangkat64) "64-bit" else "32-bit")
            .apply()

        prosesPerPaket[packageName] = prosesToko
        aplikasiPerPaket[packageName] = Aplikasi(
            nama = "PLA Store", packageName = packageName, repo = "pla-store",
            catatan = "", ikonUrl = "", varian = emptyList()
        )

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

        setContent {
            PlaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    LayarToko()
                }
            }
        }
        muatDanTampilkan()
        umumkanBilaBaruDiperbarui()
    }

    /**
     * Sesudah PLA Store memperbarui dirinya, proses lama diganti
     * Android. Pada pembukaan berikutnya umumkan versi barunya
     * supaya pengguna tahu update benar-benar masuk.
     */
    private fun umumkanBilaBaruDiperbarui() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        sudahDiperbaruiKeVersi = prefs.getString(KUNCI_SUDAH_DIPERBARUI_KE, null)
        val kodeKini = KatalogLoader.versionCodeTerpasang(this, packageName) ?: return
        val kodeLalu = prefs.getLong(KUNCI_VERSI_TERAKHIR_DIBUKA, 0L)
        prefs.edit().putLong(KUNCI_VERSI_TERAKHIR_DIBUKA, kodeKini).apply()
        if (kodeLalu > 0L && kodeLalu < kodeKini) {
            val nama = KatalogLoader.versionNameTerpasang(this, packageName)
            // Keadaan menetap di daftar/detail, bukan hanya
            // pengumuman sekali saat dibuka.
            sudahDiperbaruiKeVersi = nama
            prefs.edit().putString(KUNCI_SUDAH_DIPERBARUI_KE, nama).apply()
            prosesToko.hasil = "PLA Store sudah diperbarui ke versi $nama"
            window.decorView.postDelayed({
                umumkan(
                    "PLA Store sudah diperbarui ke versi $nama. " +
                        "Keadaannya bisa didengar di baris dan detail PLA Store."
                )
            }, 800)
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(penerimaStatusPasang)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    /**
     * Pengumuman penting lewat live region sopan (Standar Akses
     * PLA): status tinggal di layar dan bisa difokus ulang,
     * menggantikan announceForAccessibility sekali jalan.
     */
    private fun umumkan(teks: String) {
        statusUmum = teks
    }

    /** Sesudah pasang/uninstall selesai, gambar ulang tampilan saat ini. */
    private fun segarkanTampilanSesudahProses(namaPaket: String) {
        if (detailPaket == namaPaket) {
            penandaSegar++
        } else {
            muatDanTampilkan()
        }
    }

    /**
     * Memeriksa versi PLA Store terbaru (setiap toko dibuka dan setiap
     * Segarkan ditekan). Bila ada yang lebih baru, tombol
     * "Perbarui PLA Store" tampil di beranda dan diumumkan sekali per
     * versi; bila sudah terbaru tombol disembunyikan.
     */
    private fun periksaUpdateToko() {
        if (prosesToko.sedangProses) return
        thread {
            val dariApi = KatalogLoader.muatRilisTokoTerbaru()
            runOnUiThread {
                if (prosesToko.sedangProses) return@runOnUiThread
                // Dua sumber, ambil yang paling baru: GitHub API dan
                // entri PLA Store di katalog sendiri. Bila API kena
                // batas laju, katalog tetap memberi jalan update.
                val dariKatalog = katalog?.let { StoreLogic.rilisTokoDariKatalog(it) }
                rilisTokoTerbaru = StoreLogic.rilisTokoPalingBaru(
                    StoreLogic.rilisTokoPalingBaru(rilisTokoTerbaru, dariApi),
                    dariKatalog
                )
                tampilkanKartuUpdateToko()
            }
        }
    }

    /** Menampilkan atau menyembunyikan kartu Perbarui PLA Store. */
    private fun tampilkanKartuUpdateToko() {
        val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, packageName)
        val tampil = StoreLogic.tombolPerbaruiTokoTampil(
            kodeTerpasang, rilisTokoTerbaru
        )
        tampilPerbaruiToko = tampil
        val rilisSaatIni = rilisTokoTerbaru
        if (tampil && rilisSaatIni != null) {
            labelPerbaruiToko = StoreLogic.labelTombolPerbaruiToko(rilisSaatIni)
            val namaTerpasang =
                KatalogLoader.versionNameTerpasang(this, packageName)
            keteranganPerbaruiToko = buildList {
                if (!namaTerpasang.isNullOrBlank()) {
                    add("Terpasang versi $namaTerpasang")
                }
                add("tersedia versi ${rilisSaatIni.versionName}")
                if (rilisSaatIni.ukuranByte > 0) {
                    add(StoreLogic.formatMB(rilisSaatIni.ukuranByte))
                }
            }.joinToString(" • ")
            if (rilisSaatIni.versionCode != versiTokoTerakhirDiumumkan) {
                versiTokoTerakhirDiumumkan = rilisSaatIni.versionCode
                umumkan(
                    "Ada pembaruan PLA Store versi ${rilisSaatIni.versionName}. " +
                        "Tombol Perbarui PLA Store ada di beranda."
                )
            }
        }
    }

    /** Sekali ketuk: unduh dan pasang PLA Store terbaru menimpa diri sendiri. */
    private fun mulaiUpdateToko() {
        // Tidak pernah diam: bila data rilis belum ada, katakan dan
        // periksa lagi, jangan ketukan tanpa jawaban.
        val rilis = rilisTokoTerbaru
            ?: katalog?.let { StoreLogic.rilisTokoDariKatalog(it) }
        if (rilis == null) {
            umumkan("Memeriksa pembaruan PLA Store. Tunggu sebentar, lalu coba lagi.")
            periksaUpdateToko()
            return
        }
        rilisTokoTerbaru = rilis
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
                    url = rilis.url,
                    sha256 = rilis.sha256
                )
            )
        )
        aplikasiPerPaket[packageName] = aplikasiToko
        prosesPerPaket[packageName] = prosesToko
        mulaiUnduhDanPasang(
            aplikasiToko, aplikasiToko.varian.first(), katalog, prosesToko
        )
    }

    private fun muatDanTampilkan() {
        periksaUpdateToko()
        memuat = true
        thread {
            val hasilMuat = try {
                KatalogLoader.muatDenganStatus(this)
            } catch (e: Exception) {
                null
            }
            val hasil = hasilMuat?.katalog
            runOnUiThread {
                memuat = false
                if (hasil == null) {
                    gagalMuat = katalog == null
                    umumkan("Gagal memuat. Periksa internet, lalu tekan Segarkan.")
                } else {
                    gagalMuat = false
                    katalog = hasil
                    // Entri PLA Store di katalog ikut memberi jalan
                    // update diri, tanpa menunggu GitHub API.
                    rilisTokoTerbaru = StoreLogic.rilisTokoPalingBaru(
                        rilisTokoTerbaru, StoreLogic.rilisTokoDariKatalog(hasil)
                    )
                    tampilkanKartuUpdateToko()
                    for (aplikasi in hasil.aplikasi) {
                        aplikasiPerPaket[aplikasi.packageName] = aplikasi
                        prosesUntuk(aplikasi.packageName)
                    }
                    penandaSegar++
                    if (hasilMuat != null && hasilMuat.versiDitolak > 0) {
                        umumkan(
                            if (hasil.aplikasi.isEmpty()) {
                                "Katalog lama versi ${hasilMuat.versiDitolak} " +
                                    "ditolak demi keamanan. Buka Bantuan " +
                                    "untuk memulihkan katalog."
                            } else {
                                "Katalog lama versi ${hasilMuat.versiDitolak} " +
                                    "ditolak demi keamanan. Memakai katalog " +
                                    "versi ${hasil.versiKatalog}."
                            }
                        )
                    }
                }
            }
        }
    }

    // -----------------------------------------------------------------
    // Layar
    // -----------------------------------------------------------------

    @Composable
    private fun LayarToko() {
        // Dibaca supaya daftar/detail digambar ulang sesudah proses selesai.
        val penanda = penandaSegar
        if (penanda < 0) return
        val katalogSaatIni = katalog
        val aplikasiDetail = detailPaket?.let { paket ->
            katalogSaatIni?.aplikasi?.firstOrNull { it.packageName == paket }
        }
        BackHandler(
            enabled = bantuanTerbuka || panduanTerbuka || aplikasiDetail != null
        ) {
            when {
                panduanTerbuka -> panduanTerbuka = false
                bantuanTerbuka -> bantuanTerbuka = false
                else -> detailPaket = null
            }
        }
        // Nama panel unik per layar (Standar Akses PLA): pindah
        // layar terdengar di pembaca layar mana pun.
        val paneTitle = when {
            panduanTerbuka -> PanduanPemasangan.JUDUL_LAYAR
            bantuanTerbuka -> "Bantuan PLA Store"
            aplikasiDetail != null -> "Detail ${aplikasiDetail.nama}"
            else -> "Beranda PLA Store"
        }
        Column(modifier = Modifier.fillMaxSize()) {
            when {
                panduanTerbuka -> PlaTopBar(
                    title = PanduanPemasangan.JUDUL_LAYAR,
                    onBack = { panduanTerbuka = false }
                )
                bantuanTerbuka -> PlaTopBar(
                    title = "Bantuan",
                    onBack = { bantuanTerbuka = false }
                )
                aplikasiDetail != null && katalogSaatIni != null -> PlaTopBar(
                    title = aplikasiDetail.nama,
                    onBack = { detailPaket = null }
                )
                else -> PlaTopBar(
                    title = "PLA Store",
                    actionIcon = PlaIcons.Refresh,
                    actionLabel = "Segarkan daftar aplikasi",
                    onAction = { muatDanTampilkan() },
                    secondActionIcon = PlaIcons.Help,
                    secondActionLabel = "Bantuan",
                    onSecondAction = { bantuanTerbuka = true }
                )
            }
            // Status umum tinggal di luar panel layar supaya node
            // live region-nya tetap sama saat pindah layar dan
            // pengumuman lama tidak terulang.
            PlaLiveStatus(
                statusUmum,
                modifier = Modifier.padding(horizontal = PlaSpacing.screenMargin)
            )
            key(paneTitle) {
                PlaScreen(title = paneTitle) {
                    when {
                        panduanTerbuka -> LayarPanduan()
                        bantuanTerbuka -> LayarBantuan()
                        aplikasiDetail != null && katalogSaatIni != null ->
                            LayarDetail(aplikasiDetail, katalogSaatIni)
                        else -> LayarBeranda(katalogSaatIni)
                    }
                }
            }
        }
    }

    @Composable
    private fun LayarBeranda(katalogSaatIni: Katalog?) {
        val perangkat64 = KatalogLoader.perangkat64Bit()
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                if (memuat) "Memuat…" else
                    "HP ${if (perangkat64) "64-bit" else "32-bit"} • berkas otomatis",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(
                    horizontal = PlaSpacing.screenMargin,
                    vertical = PlaSpacing.s
                )
            )
            if (tampilPerbaruiToko) {
                KartuPerbaruiToko()
            }
            PlaSecondaryButton(
                text = PanduanPemasangan.JUDUL_LAYAR,
                onClick = { panduanTerbuka = true },
                modifier = Modifier.padding(
                    horizontal = PlaSpacing.screenMargin,
                    vertical = PlaSpacing.s
                )
            )
            when {
                katalogSaatIni == null && gagalMuat -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlaSpacing.screenMargin)
                    ) {
                        PlaEmptyState(
                            text = "Gagal memuat. Periksa internet.",
                            buttonText = "Coba lagi",
                            onButton = { muatDanTampilkan() }
                        )
                    }
                }
                katalogSaatIni == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = PlaSpacing.screenMargin,
                                vertical = PlaSpacing.xl
                            )
                    ) {
                        PlaLoading("Memuat daftar aplikasi")
                    }
                }
                katalogSaatIni.aplikasi.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlaSpacing.screenMargin)
                    ) {
                        PlaEmptyState(
                            text = "Belum ada aplikasi",
                            buttonText = "Segarkan",
                            onButton = { muatDanTampilkan() }
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = PlaSpacing.screenMargin,
                            vertical = PlaSpacing.s
                        )
                    ) {
                        items(
                            StoreLogic.urutkanDaftar(
                                katalogSaatIni.aplikasi,
                                pembaruanTokoTersedia = tampilPerbaruiToko
                            ),
                            key = { it.packageName }
                        ) { aplikasi ->
                            BarisAplikasi(aplikasi, katalogSaatIni, perangkat64)
                        }
                    }
                }
            }
        }
    }

    /** Pembaruan PLA Store sendiri: satu kartu tenang di atas daftar. */
    @Composable
    private fun KartuPerbaruiToko() {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PlaSpacing.screenMargin, vertical = PlaSpacing.s)
        ) {
            Column(modifier = Modifier.padding(PlaSpacing.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.onPrimaryContainer
                                    .copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            PlaIcons.Store,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(PlaSpacing.m))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Pembaruan PLA Store",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (keteranganPerbaruiToko.isNotBlank()) {
                            Text(
                                keteranganPerbaruiToko,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(PlaSpacing.m))
                PlaPrimaryButton(
                    text = "Perbarui PLA Store",
                    onClick = { mulaiUpdateToko() },
                    enabled = prosesToko.tombolAktif,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = labelPerbaruiToko
                        role = Role.Button
                        onClick(label = labelPerbaruiToko) {
                            mulaiUpdateToko(); true
                        }
                    }
                )
                BlokProses(prosesToko, "PLA Store")
            }
        }
    }

    /**
     * Baris daftar ala Google Play Store atas permintaan Bos: tanpa
     * tombol Instal/Perbarui/Buka di baris supaya tidak makan ruang.
     * Baris hanya nama dan keterangan keadaan pendek yang bisa
     * didengar; ketuk membuka detail, semua tombol ada di detail.
     */
    @Composable
    private fun BarisAplikasi(aplikasi: Aplikasi, katalog: Katalog, perangkat64: Boolean) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val varian = StoreLogic.pilihVarian(
            aplikasi,
            perangkat64,
            prefs.getString(kunciVarianTerakhir(aplikasi.packageName), null)
        )
        val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, aplikasi.packageName)
        val namaVersiTerpasang =
            KatalogLoader.versionNameTerpasang(this, aplikasi.packageName)
        val keadaan = StoreLogic.keadaan(kodeTerpasang, varian)
        val proses = prosesUntuk(aplikasi.packageName)

        val keteranganSingkat = keteranganSingkat(
            keadaan, varian, namaVersiTerpasang,
            if (aplikasi.packageName == packageName) sudahDiperbaruiKeVersi else null
        )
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

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(vertical = PlaSpacing.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PlaSpacing.menuRow)
                        .semantics(mergeDescendants = true) {
                            contentDescription = aplikasi.nama
                            stateDescription =
                                "oleh M Lutfi Anwar. $keteranganVersi"
                            role = Role.Button
                        }
                        .clickable(
                            onClickLabel = "Lihat detail ${aplikasi.nama}"
                        ) { detailPaket = aplikasi.packageName },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IkonHuruf(aplikasi.nama, 48)
                    Spacer(Modifier.width(PlaSpacing.m))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            aplikasi.nama,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            keteranganSingkat,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(PlaSpacing.s))
                Icon(
                    PlaIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            BlokProses(proses, aplikasi.nama)
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }

    @Composable
    private fun IkonHuruf(nama: String, ukuranDp: Int) {
        Box(
            modifier = Modifier
                .size(ukuranDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                nama.take(1).uppercase(),
                style = if (ukuranDp >= 64) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }

    /** Kemajuan, status pendek, dan Batal; hanya tampil saat ada proses. */
    @Composable
    private fun BlokProses(proses: ProsesBaris, namaAplikasi: String) {
        if (!proses.tampilKemajuan && proses.status == null &&
            proses.hasil == null && !proses.tampilBatal
        ) return
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = PlaSpacing.s),
            verticalArrangement = Arrangement.spacedBy(PlaSpacing.s)
        ) {
            if (proses.tampilKemajuan) {
                // Persen bisa ditanya dengan memfokus kemajuan ini;
                // tidak diumumkan tiap persen berubah.
                PlaProgress(
                    label = "Kemajuan unduhan $namaAplikasi",
                    percent = proses.persen
                )
            }
            proses.status?.let { status ->
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Hasil akhir diumumkan sopan sekali dan tinggal di
            // layar; status berjalan di atas tidak live supaya
            // persen unduhan tidak mengoceh.
            PlaLiveStatus(proses.hasil)
            if (proses.tampilBatal) {
                PlaSecondaryButton(
                    text = "Batal",
                    onClick = { proses.pengunduh?.batalkan() },
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = "Batal mengunduh $namaAplikasi"
                        role = Role.Button
                        onClick(label = "Batal mengunduh $namaAplikasi") {
                            proses.pengunduh?.batalkan(); true
                        }
                    }
                )
            }
        }
    }

    private fun keteranganSingkat(
        keadaan: Keadaan,
        varian: Varian?,
        namaVersiTerpasang: String? = null,
        sudahDiperbaruiKeVersi: String? = null
    ): String =
        buildList {
            // Versi terpasang kelihatan di baris, termasuk keadaan
            // "Sudah diperbarui ke versi ..." untuk PLA Store.
            add(
                StoreLogic.teksKeadaanTerpasang(
                    namaVersiTerpasang, keadaan, sudahDiperbaruiKeVersi
                )
            )
            if (varian != null && varian.versionName.isNotBlank() &&
                keadaan == Keadaan.ADA_PEMBARUAN
            ) {
                add("tersedia versi ${varian.versionName}")
            }
            if (varian != null && varian.ukuranByte > 0 &&
                keadaan != Keadaan.SUDAH_TERBARU
            ) {
                add(StoreLogic.formatMB(varian.ukuranByte))
            }
            if (varian != null) add(varian.label)
        }.joinToString(" • ")

    /**
     * Halaman detail ala Google Play Store: kepala ringkas, Lepas
     * aplikasi di kiri dan Buka/Perbarui di kanan sesudah terpasang,
     * rincian pendek, lalu "Yang baru" — catatan pembaruan hanya di
     * sini, tidak memenuhi daftar utama.
     */
    @Composable
    private fun LayarDetail(aplikasi: Aplikasi, katalog: Katalog) {
        val perangkat64 = KatalogLoader.perangkat64Bit()
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val varian = StoreLogic.pilihVarian(
            aplikasi,
            perangkat64,
            prefs.getString(kunciVarianTerakhir(aplikasi.packageName), null)
        )
        val kodeTerpasang = KatalogLoader.versionCodeTerpasang(this, aplikasi.packageName)
        val namaVersiTerpasang =
            KatalogLoader.versionNameTerpasang(this, aplikasi.packageName)
        val keadaan = StoreLogic.keadaan(kodeTerpasang, varian)
        val proses = prosesUntuk(aplikasi.packageName)
        val daftarTombol = StoreLogic.tombolDetail(
            keadaan, paketSendiri = aplikasi.packageName == packageName
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PlaSpacing.screenMargin)
                .padding(bottom = PlaSpacing.l)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = PlaSpacing.m)
                    .semantics(mergeDescendants = true) {
                        contentDescription = aplikasi.nama
                        stateDescription =
                            "oleh M Lutfi Anwar. " +
                                "${
                                    keteranganSingkat(
                                        keadaan, varian, namaVersiTerpasang,
                                        if (aplikasi.packageName == packageName) {
                                            sudahDiperbaruiKeVersi
                                        } else {
                                            null
                                        }
                                    )
                                }."
                        heading()
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                IkonHuruf(aplikasi.nama, 64)
                Spacer(Modifier.width(PlaSpacing.m))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        aplikasi.nama,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "M Lutfi Anwar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        keteranganSingkat(
                            keadaan, varian, namaVersiTerpasang,
                            if (aplikasi.packageName == packageName) {
                                sudahDiperbaruiKeVersi
                            } else {
                                null
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Urutan tombol persis pola Google Play Store atas
            // permintaan Bos: "Lepas aplikasi" di kiri, tombol utama
            // di kanan. Ada pembaruan: kanan "Perbarui" menggantikan
            // "Buka". Sudah terbaru: kanan "Buka". Label pembaca
            // layar tetap menyebut nama aplikasinya.
            fun labelSuaraTombol(teks: String): String = when (teks) {
                "Lepas aplikasi" -> "Lepas aplikasi ${aplikasi.nama}"
                "Perbarui" -> "Perbarui aplikasi ${aplikasi.nama}"
                else -> "$teks ${aplikasi.nama}"
            }
            fun aksiTombol(teks: String) {
                when (teks) {
                    "Lepas aplikasi" -> mulaiUninstall(aplikasi, proses)
                    "Buka" -> bukaAplikasi(aplikasi, proses)
                    else -> if (varian != null) {
                        mulaiUnduhDanPasang(aplikasi, varian, katalog, proses)
                    }
                }
            }
            if (daftarTombol.size == 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlaSpacing.s)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        PlaSecondaryButton(
                            text = daftarTombol[0],
                            onClick = { aksiTombol(daftarTombol[0]) },
                            enabled = proses.tombolAktif,
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = labelSuaraTombol(daftarTombol[0])
                                role = Role.Button
                                onClick(label = labelSuaraTombol(daftarTombol[0])) {
                                    aksiTombol(daftarTombol[0]); true
                                }
                            }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        PlaPrimaryButton(
                            text = daftarTombol[1],
                            onClick = { aksiTombol(daftarTombol[1]) },
                            enabled = proses.tombolAktif,
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = labelSuaraTombol(daftarTombol[1])
                                role = Role.Button
                                onClick(label = labelSuaraTombol(daftarTombol[1])) {
                                    aksiTombol(daftarTombol[1]); true
                                }
                            }
                        )
                    }
                }
            } else {
                val teks = daftarTombol.first()
                val nonaktif = teks == "Belum diterbitkan" ||
                    teks == "Belum tersedia untuk HP ini"
                PlaPrimaryButton(
                    text = teks,
                    onClick = { if (!nonaktif) aksiTombol(teks) },
                    enabled = !nonaktif && proses.tombolAktif,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = labelSuaraTombol(teks)
                        role = Role.Button
                        onClick(label = labelSuaraTombol(teks)) {
                            if (!nonaktif) aksiTombol(teks)
                            true
                        }
                    }
                )
            }

            BlokProses(proses, aplikasi.nama)

            if (varian != null) {
                PlaSectionTitle("Rincian")
                PlaInfoRow(
                    "Keadaan",
                    StoreLogic.teksKeadaanTerpasang(
                        namaVersiTerpasang, keadaan,
                        if (aplikasi.packageName == packageName) {
                            sudahDiperbaruiKeVersi
                        } else {
                            null
                        }
                    )
                )
                if (varian.versionName.isNotBlank()) {
                    PlaInfoRow("Versi terbaru", varian.versionName)
                }
                if (varian.ukuranByte > 0) {
                    PlaInfoRow("Ukuran", StoreLogic.formatMB(varian.ukuranByte))
                }
                PlaInfoRow("Berkas", varian.label)
                if (kodeTerpasang != null && !namaVersiTerpasang.isNullOrBlank()) {
                    PlaInfoRow("Terpasang", "versi $namaVersiTerpasang")
                }
            }

            PlaSectionTitle("Yang baru")
            Text(
                aplikasi.catatan.ifBlank {
                    "Belum ada catatan pembaruan."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    /** Penjelasan panjang tinggal di Bantuan, bukan di layar kerja. */
    @Composable
    private fun LayarBantuan() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PlaSpacing.screenMargin)
                .padding(bottom = PlaSpacing.l)
        ) {
            BagianBantuan(
                "Memasang aplikasi",
                "Ketuk nama aplikasi, lalu ketuk Instal aplikasi. " +
                    "Unduhan dan pemasangan berjalan sendiri. " +
                    "Setujui layar sistem bila muncul."
            )
            BagianBantuan(
                "Memperbarui",
                "Ada pembaruan berarti versi baru tersedia. Ketuk nama " +
                    "aplikasi, lalu ketuk Perbarui di kanan."
            )
            BagianBantuan(
                "Catatan pembaruan",
                "Ketuk nama aplikasi untuk melihat Yang baru."
            )
            BagianBantuan(
                "Berkas untuk HP ini",
                "PLA Store memilih berkas 64-bit atau 32-bit otomatis " +
                    "sesuai HP, dan mengingat berkas terakhir yang berhasil."
            )
            BagianBantuan(
                "Keamanan",
                "Hanya aplikasi bertanda tangan kunci PLA resmi yang " +
                    "dipasang, dan sidik berkasnya harus persis katalog. " +
                    "Katalog lama yang disajikan ulang ditolak. " +
                    "Berkas lain ditolak sebelum dipasang."
            )
            BagianBantuan(
                "Perbarui PLA Store",
                "PLA Store hanya menonjol di atas daftar bila ada " +
                    "pembaruan. Ketuk Perbarui, tahap mengunduh, " +
                    "memeriksa, memasang, dan selesai diumumkan. " +
                    "Sesudah diperbarui, PLA Store kembali ke tempat " +
                    "biasa di daftar dan keadaannya berbunyi Sudah " +
                    "diperbarui ke versi terpasang. Tidak ada " +
                    "pembaruan senyap."
            )
            BagianBantuan(
                "Memulihkan katalog",
                "Bila katalog lama ditolak dan daftar kosong, atur " +
                    "ulang pengaman katalog. Pakai hanya bila memang " +
                    "perlu menerima katalog bernomor lebih rendah."
            )
            PlaSecondaryButton(
                text = "Atur ulang pengaman katalog",
                onClick = { tampilKonfirmasiAturUlangKatalog = true },
                modifier = Modifier.padding(vertical = PlaSpacing.s)
            )
            if (tampilKonfirmasiAturUlangKatalog) {
                AlertDialog(
                    onDismissRequest = {
                        tampilKonfirmasiAturUlangKatalog = false
                    },
                    title = { Text("Atur ulang pengaman katalog?") },
                    text = {
                        Text(
                            "PLA Store akan melupakan katalog tertinggi " +
                                "yang pernah diterima, lalu memuat ulang."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            tampilKonfirmasiAturUlangKatalog = false
                            KatalogLoader.aturUlangPengamanKatalog(
                                this@MainActivity
                            )
                            umumkan(
                                "Pengaman katalog diatur ulang. " +
                                    "Memuat katalog lagi."
                            )
                            bantuanTerbuka = false
                            muatDanTampilkan()
                        }) { Text("Atur ulang") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            tampilKonfirmasiAturUlangKatalog = false
                            umumkan("Atur ulang pengaman katalog dibatalkan.")
                        }) { Text("Batal") }
                    }
                )
            }
            BagianBantuan(
                "Panduan pemasangan",
                "Bila Google memblokir pemasangan aplikasi PLA, buka " +
                    "tombol Panduan pemasangan di beranda. Isinya langkah " +
                    "alur lanjutan sekali per HP, bahasa sederhana."
            )
            BagianBantuan(
                "Versi toko ini",
                "PLA Store versi " +
                    (KatalogLoader.versionNameTerpasang(this@MainActivity, packageName) ?: "-") +
                    "."
            )
        }
    }

    @Composable
    private fun BagianBantuan(judul: String, isi: String) {
        PlaSectionTitle(judul)
        Text(isi, style = MaterialTheme.typography.bodyMedium)
    }

    /**
     * Panduan alur lanjutan: daftar vertikal, satu langkah satu
     * perhentian pembaca layar, tanpa teks menumpuk. Isi dari
     * PanduanPemasangan (data murni, diuji unit).
     */
    @Composable
    private fun LayarPanduan() {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = PlaSpacing.screenMargin,
                vertical = PlaSpacing.s
            )
        ) {
            item {
                Text(
                    PanduanPemasangan.JUDUL_PANDUAN,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(vertical = PlaSpacing.s)
                        .semantics { heading() }
                )
            }
            item {
                PlaSecondaryButton(
                    text = "Buka Pengaturan HP",
                    onClick = { bukaPengaturan(Settings.ACTION_SETTINGS) },
                    modifier = Modifier.padding(vertical = PlaSpacing.s)
                )
            }
            item {
                PlaSecondaryButton(
                    text = "Buka Opsi pengembang",
                    onClick = {
                        bukaPengaturan(
                            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                        )
                    },
                    modifier = Modifier.padding(vertical = PlaSpacing.s)
                )
            }
            for (bagian in PanduanPemasangan.bagian) {
                item {
                    PlaSectionTitle(bagian.judul)
                }
                items(bagian.langkah.withIndex().toList()) { (nomor, langkah) ->
                    Text(
                        if (bagian.bernomor) "Langkah ${nomor + 1}. $langkah"
                        else langkah,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = PlaSpacing.s)
                    )
                }
            }
        }
    }

    /** Pintas resmi ke Pengaturan; bila layarnya tidak ada, ke Pengaturan utama. */
    private fun bukaPengaturan(aksi: String) {
        try {
            startActivity(Intent(aksi))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
                umumkan("Pengaturan tidak bisa dibuka dari sini. Buka Pengaturan HP secara manual.")
            }
        }
    }

    // -----------------------------------------------------------------
    // Tindakan: buka, uninstall, unduh dan pasang (logika tidak berubah)
    // -----------------------------------------------------------------

    private fun bukaAplikasi(aplikasi: Aplikasi, proses: ProsesBaris) {
        val intent = packageManager.getLaunchIntentForPackage(aplikasi.packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            proses.status = "Tidak bisa dibuka dari toko"
            proses.hasil = "${aplikasi.nama} tidak bisa dibuka dari toko"
            umumkan("${aplikasi.nama} tidak bisa dibuka dari toko.")
        }
    }

    private fun mulaiUninstall(aplikasi: Aplikasi, proses: ProsesBaris) {
        if (proses.sedangProses) return
        proses.hasil = null
        proses.sedangProses = true
        proses.aturTombolAktif(false)
        proses.status = "Menunggu persetujuan di layar sistem"
        umumkan("Menghapus ${aplikasi.nama}.")
        try {
            Installer.uninstall(this, aplikasi.packageName)
        } catch (e: Exception) {
            proses.selesai()
            proses.status = "Gagal: penghapusan tidak bisa dimulai"
            proses.hasil = "Gagal menghapus ${aplikasi.nama}" 
            umumkan(
                "Gagal menghapus ${aplikasi.nama}. ${e.message ?: ""}".trim()
            )
        }
    }

    private fun mulaiUnduhDanPasang(
        aplikasi: Aplikasi,
        varian: Varian,
        katalog: Katalog?,
        proses: ProsesBaris
    ) {
        if (proses.sedangProses) return

        proses.hasil = null
        if (!StoreLogic.urlUnduhanResmi(varian.url)) {
            proses.status = "Gagal: alamat unduhan tidak resmi"
            proses.hasil = "${aplikasi.nama} gagal dipasang. Alamat unduhan tidak resmi"
            umumkan(
                "${aplikasi.nama} gagal dipasang. " +
                    "Alamat unduhan tidak resmi, unduhan ditolak demi keamanan."
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            proses.status = "Gagal: izin memasang belum diberikan"
            proses.hasil = "PLA Store belum diizinkan memasang aplikasi"
            umumkan(
                "PLA Store belum diizinkan memasang aplikasi. " +
                    "Izinkan dulu di layar pengaturan yang terbuka, lalu coba lagi."
            )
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
        proses.tampilBatal = true
        proses.tampilKemajuan = true
        proses.persen = 0
        proses.status = "Menyiapkan unduhan…"
        umumkan(
            "Mengunduh ${aplikasi.nama} versi ${varian.versionName}, " +
                "berkas ${varian.label}."
        )

        val pengunduh = Downloader()
        proses.pengunduh = pengunduh
        val penanda = StoreLogic.PenandaKemajuan()
        val tujuan = File(File(cacheDir, "apks"), "${aplikasi.packageName}.apk")

        thread {
            val hasil = pengunduh.unduh(varian.url, tujuan, varian.ukuranByte) { terunduh, total, detik, kecepatan ->
                runOnUiThread {
                    val persen = StoreLogic.persenKemajuan(terunduh, total)
                    proses.persen = persen
                    proses.status = StoreLogic.teksKemajuan(
                        terunduh, total, detik, kecepatan
                    )
                    penanda.tonggakBaru(persen)?.let { tonggak ->
                        umumkan(
                            "${aplikasi.nama} terunduh $tonggak persen, " +
                                "${StoreLogic.formatMB(terunduh)} dari " +
                                "${StoreLogic.formatMB(total)}."
                        )
                    }
                }
            }
            runOnUiThread {
                proses.tampilBatal = false
                when (hasil) {
                    is Downloader.Hasil.Dibatalkan -> {
                        proses.selesai()
                        proses.status = "Unduhan dibatalkan"
                        proses.hasil = "Unduhan ${aplikasi.nama} dibatalkan"
                        umumkan("Unduhan ${aplikasi.nama} dibatalkan.")
                    }
                    is Downloader.Hasil.Gagal -> {
                        proses.selesai()
                        proses.status = "Gagal: ${hasil.sebab}"
                        proses.hasil = "${aplikasi.nama} gagal diunduh. ${hasil.sebab}"
                        umumkan("${aplikasi.nama} gagal diunduh. ${hasil.sebab}")
                    }
                    is Downloader.Hasil.Selesai -> {
                        proses.status = "Memeriksa sidik berkas dan tanda tangan…"
                        umumkan(
                            "Unduhan ${aplikasi.nama} selesai. " +
                                "Memeriksa sidik berkas dan tanda tangan."
                        )
                        periksaDanPasang(aplikasi, varian, katalog, proses, hasil.berkas)
                    }
                }
            }
        }
    }

    private fun periksaDanPasang(
        aplikasi: Aplikasi,
        varian: Varian,
        katalog: Katalog?,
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
            val sha256Berkas = Installer.sha256Berkas(berkasApk)
            runOnUiThread {
                when {
                    paketApk != aplikasi.packageName -> {
                        proses.selesai()
                        proses.status = "Gagal: berkas bukan ${aplikasi.nama}"
                        proses.hasil = "Berkas yang terunduh bukan ${aplikasi.nama}, pemasangan ditolak"
                        umumkan(
                            "Berkas yang terunduh bukan ${aplikasi.nama}, " +
                                "pemasangan ditolak."
                        )
                    }
                    !StoreLogic.sha256Cocok(varian.sha256, sha256Berkas) -> {
                        proses.selesai()
                        proses.status = "Gagal: sidik berkas tidak cocok"
                        proses.hasil =
                            "Sidik berkas ${aplikasi.nama} tidak cocok katalog, pemasangan ditolak"
                        umumkan(
                            "Sidik berkas ${aplikasi.nama} tidak cocok " +
                                "dengan katalog, pemasangan ditolak " +
                                "demi keamanan."
                        )
                    }
                    !StoreLogic.apkLayakPasang(
                        paketApk, aplikasi.packageName,
                        kodeApk, varian.versionCode, daftarSidik,
                        varian.sha256, sha256Berkas
                    ) -> {
                        proses.selesai()
                        proses.status = "Gagal: tanda tangan tidak cocok"
                        proses.hasil = "Tanda tangan ${aplikasi.nama} tidak cocok, pemasangan ditolak"
                        umumkan(
                            "Tanda tangan atau versi ${aplikasi.nama} tidak cocok " +
                                "dengan kunci PLA resmi dan katalog, " +
                                "pemasangan ditolak demi keamanan."
                        )
                    }
                    else -> {
                        // Sekali ketuk langsung sampai terpasang: senyap bila
                        // Android mengizinkan, konfirmasi sistem bila wajib.
                        val sudahTerpasang =
                            KatalogLoader.versionCodeTerpasang(
                                this, aplikasi.packageName
                            ) != null
                        // Memperbarui diri sendiri selalu lewat
                        // persetujuan sistem, tidak pernah senyap:
                        // jalur senyap untuk paket sendiri tidak
                        // diandalkan Android dan bisa gagal diam-diam.
                        val senyap = aplikasi.packageName != packageName &&
                            StoreLogic.instalSenyapBoleh(
                                Build.VERSION.SDK_INT,
                                sudahTerpasang,
                                Installer.tokoPemasangTercatat(this, aplikasi.packageName)
                            )
                        proses.status = if (senyap) {
                            "Memasang otomatis…"
                        } else {
                            "Memasang… setujui layar sistem bila muncul"
                        }
                        umumkan(
                            "Memasang ${aplikasi.nama} versi " +
                                "${varian.versionName}." +
                                (if (senyap) "" else
                                    " Setujui layar sistem bila muncul.")
                        )
                        try {
                            Installer.pasang(
                                this, berkasApk, aplikasi.packageName,
                                varian.label, senyap
                            )
                        } catch (e: Exception) {
                            proses.selesai()
                            proses.status = "Gagal: pemasangan tidak bisa dimulai"
                            proses.hasil = "Pemasangan ${aplikasi.nama} tidak bisa dimulai"
                            umumkan(
                                "Pemasangan ${aplikasi.nama} tidak bisa dimulai. " +
                                    (e.message ?: "")
                            )
                        }
                    }
                }
            }
        }
    }
}
