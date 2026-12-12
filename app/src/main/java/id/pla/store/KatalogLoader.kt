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

    fun muat(context: Context): Katalog {
        val teksBaru = unduhTeks()
        if (teksBaru != null) {
            try {
                val katalog = StoreLogic.parseKatalog(teksBaru)
                simpanSalinan(context, teksBaru)
                return katalog
            } catch (_: Exception) {
                // Manifes baru rusak: jatuh ke salinan lama di bawah.
            }
        }
        bacaSalinan(context)?.let { teks ->
            try {
                return StoreLogic.parseKatalog(teks)
            } catch (_: Exception) {
            }
        }
        val bawaan = context.assets.open("katalog.json").bufferedReader().use { it.readText() }
        return StoreLogic.parseKatalog(bawaan)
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
