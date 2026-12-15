package id.pla.store

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Memuat manifes katalog PLA Store tanpa token dari raw.githubusercontent.
 * Urutan: unduh terbaru -> simpan salinan -> bila gagal pakai salinan
 * terakhir -> bila belum ada pakai katalog bawaan di aset aplikasi.
 */
object KatalogLoader {

    const val URL_KATALOG =
        "https://raw.githubusercontent.com/anwarlutfi58-cmd/pla-store/main/katalog.json"

    /** Release PLA Store terbaru, dibaca tanpa token (repo publik). */
    const val URL_RILIS_TOKO_TERBARU =
        "https://api.github.com/repos/anwarlutfi58-cmd/pla-store/releases/latest"

    /**
     * Memeriksa versi PLA Store terbaru dari GitHub Releases.
     * Null bila jaringan gagal atau respons tidak mengikuti skema
     * rilis toko — toko tidak menawarkan update yang tidak jelas.
     */
    fun muatRilisTokoTerbaru(): RilisToko? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(URL_RILIS_TOKO_TERBARU).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "PLA-Store")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (conn.responseCode !in 200..299) {
                null
            } else {
                StoreLogic.parseRilisTokoTerbaru(
                    conn.inputStream.bufferedReader().use { it.readText() }
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /** Hasil muat katalog, termasuk kabar penolakan katalog lama. */
    data class HasilMuat(
        val katalog: Katalog,
        /** Versi katalog lama yang ditolak anti-rollback, 0 bila tidak ada. */
        val versiDitolak: Int = 0,
        /** True bila yang dipakai salinan terakhir yang diterima. */
        val memakaiSalinan: Boolean = false
    )

    // Sama dengan MainActivity.PREFS; backup aplikasi mati, jadi
    // keadaan anti-rollback ini tinggal di HP ini saja.
    private const val PREFS = "pla_store"
    private const val KUNCI_VERSI_KATALOG_TERTINGGI = "versi_katalog_tertinggi"
    private const val KUNCI_ABAIKAN_LANTAI_BAWAAN = "abaikan_lantai_katalog_bawaan"

    fun muat(context: Context): Katalog = muatDenganStatus(context).katalog

    /**
     * Memuat katalog dengan anti-rollback: katalog yang versinya
     * lebih rendah dari tertinggi yang pernah diterima HP ini
     * ditolak dan tidak menimpa salinan. Lantai awalnya versi
     * katalog bawaan aplikasi, jadi katalog lebih lama dari
     * bawaan pun tidak diterima pada pemasangan pertama.
     */
    fun muatDenganStatus(context: Context): HasilMuat {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val bawaan = try {
            StoreLogic.parseKatalog(
                context.assets.open("katalog.json").bufferedReader().use { it.readText() }
            )
        } catch (_: Exception) {
            null
        }
        var tertinggi = prefs.getInt(KUNCI_VERSI_KATALOG_TERTINGGI, 0)
        if (!prefs.getBoolean(KUNCI_ABAIKAN_LANTAI_BAWAAN, false) &&
            bawaan != null && bawaan.versiKatalog > tertinggi
        ) {
            tertinggi = bawaan.versiKatalog
            prefs.edit().putInt(KUNCI_VERSI_KATALOG_TERTINGGI, tertinggi).commit()
        }
        var versiDitolak = 0
        val teksBaru = unduhTeks()
        if (teksBaru != null) {
            try {
                val katalog = StoreLogic.parseKatalog(teksBaru)
                if (StoreLogic.katalogDiterima(katalog.versiKatalog, tertinggi)) {
                    simpanSalinan(context, teksBaru)
                    prefs.edit()
                        .putInt(
                            KUNCI_VERSI_KATALOG_TERTINGGI,
                            maxOf(tertinggi, katalog.versiKatalog)
                        )
                        .remove(KUNCI_ABAIKAN_LANTAI_BAWAAN)
                        .commit()
                    return HasilMuat(katalog)
                }
                // Katalog lama disajikan ulang: tolak, jangan simpan.
                versiDitolak = katalog.versiKatalog
            } catch (_: Exception) {
                // Manifes baru rusak: jatuh ke salinan lama di bawah.
            }
        }
        bacaSalinan(context)?.let { teks ->
            try {
                val salinan = StoreLogic.parseKatalog(teks)
                if (StoreLogic.katalogDiterima(salinan.versiKatalog, tertinggi)) {
                    return HasilMuat(salinan, versiDitolak, memakaiSalinan = true)
                }
            } catch (_: Exception) {
            }
        }
        if (bawaan != null &&
            StoreLogic.katalogDiterima(bawaan.versiKatalog, tertinggi)
        ) {
            return HasilMuat(bawaan, versiDitolak)
        }
        // Tidak ada katalog yang boleh diterima: daftar kosong dan
        // pengumuman jelas, bukan diam-diam memakai katalog lama.
        // Pemulihan ada di Bantuan: Atur ulang pengaman katalog.
        return HasilMuat(
            Katalog(
                versiKatalog = tertinggi,
                diperbarui = "",
                sidikJariWajib = StoreLogic.SIDIK_JARI_PLA,
                aplikasi = emptyList()
            ),
            versiDitolak
        )
    }

    fun versiKatalogTertinggi(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KUNCI_VERSI_KATALOG_TERTINGGI, 0)

    /**
     * Jalan pemulihan bila Bos memang perlu menerima katalog
     * bernomor lebih rendah (mis. penomoran katalog diatur ulang):
     * lupakan versi tertinggi dan salinan, dan abaikan lantai
     * katalog bawaan satu kali sampai katalog baru diterima.
     * Hanya dari tombol Bantuan dengan konfirmasi, tidak otomatis.
     */
    fun aturUlangPengamanKatalog(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KUNCI_VERSI_KATALOG_TERTINGGI)
            .putBoolean(KUNCI_ABAIKAN_LANTAI_BAWAAN, true)
            .commit()
        try {
            berkasSalinan(context).delete()
        } catch (_: Exception) {
        }
    }

    private fun unduhTeks(): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(URL_KATALOG).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "PLA-Store")
            }
            if (conn.responseCode !in 200..299) {
                null
            } else {
                conn.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun berkasSalinan(context: Context) = File(context.filesDir, "katalog-salinan.json")

    private fun simpanSalinan(context: Context, teks: String) {
        try {
            berkasSalinan(context).writeText(teks)
        } catch (_: Exception) {
        }
    }

    private fun bacaSalinan(context: Context): String? = try {
        berkasSalinan(context).takeIf { it.exists() }?.readText()
    } catch (_: Exception) {
        null
    }

    /** versionCode aplikasi terpasang, atau null bila belum terpasang. */
    fun versionCodeTerpasang(context: Context, namaPaket: String): Long? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(namaPaket, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(namaPaket, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun versionNameTerpasang(context: Context, namaPaket: String): String? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(namaPaket, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(namaPaket, 0)
            }
            info.versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** HP 64-bit bila mendukung ABI 64-bit. */
    fun perangkat64Bit(): Boolean = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
}
