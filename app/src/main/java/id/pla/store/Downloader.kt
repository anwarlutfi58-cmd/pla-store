package id.pla.store

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pengunduh APK dari aset GitHub Releases tanpa token.
 * Kemajuan dilaporkan dengan angka nyata: byte terunduh, total byte,
 * waktu berjalan, dan kecepatan. Tombol Batal benar-benar membatalkan:
 * koneksi diputus dan berkas sebagian dihapus.
 */
class Downloader {

    @Volatile
    var dibatalkan: Boolean = false
        private set

    @Volatile
    private var koneksi: HttpURLConnection? = null

    fun batalkan() {
        dibatalkan = true
        try {
            koneksi?.disconnect()
        } catch (_: Exception) {
        }
    }

    sealed interface Hasil {
        data class Selesai(val berkas: File) : Hasil
        object Dibatalkan : Hasil
        data class Gagal(val sebab: String) : Hasil
    }

    /**
     * Mengunduh [url] ke [tujuan]. [onKemajuan] dipanggil berkala dengan
     * (terunduh, total, detikBerjalan, bytePerDetik). Jalankan di thread latar.
     */
    fun unduh(
        url: String,
        tujuan: File,
        onKemajuan: (terunduh: Long, total: Long, detikBerjalan: Long, bytePerDetik: Long) -> Unit
    ): Hasil {
        dibatalkan = false
        // Keamanan: hanya unduh dari GitHub Releases resmi akun Lutfi.
        if (!StoreLogic.urlUnduhanResmi(url)) {
            return Hasil.Gagal(
                "Alamat unduhan tidak resmi, unduhan ditolak demi keamanan."
            )
        }
        tujuan.parentFile?.mkdirs()
        val berkasSebagian = File(tujuan.parentFile, tujuan.name + ".sebagian")
        var conn: HttpURLConnection? = null
        try {
            // Pengalihan diikuti manual dan hanya ke host resmi GitHub,
            // supaya unduhan tidak bisa dibelokkan ke server asing.
            var alamat = url
            var kode = -1
            var pengalihan = 0
            while (true) {
                conn = (URL(alamat).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "PLA-Store")
                }
                koneksi = conn
                kode = conn.responseCode
                if (kode in 300..399) {
                    val tujuanPengalihan = conn.getHeaderField("Location")
                    conn.disconnect()
                    pengalihan++
                    if (tujuanPengalihan.isNullOrBlank() || pengalihan > 5 ||
                        !StoreLogic.urlPengalihanResmi(tujuanPengalihan)
                    ) {
                        return Hasil.Gagal(
                            "Pengalihan unduhan tidak resmi, unduhan ditolak demi keamanan."
                        )
                    }
                    alamat = tujuanPengalihan
                    continue
                }
                break
            }
            if (kode !in 200..299) {
                return Hasil.Gagal("Server menjawab kode $kode saat mengunduh.")
            }
            val koneksiAktif = conn
                ?: return Hasil.Gagal("Koneksi unduhan tidak tersedia.")
            val total = koneksiAktif.contentLengthLong
            val mulai = System.currentTimeMillis()
            var terunduh = 0L
            var laporanTerakhir = 0L
            koneksiAktif.inputStream.use { input ->
                FileOutputStream(berkasSebagian).use { output ->
                    val penyangga = ByteArray(64 * 1024)
                    while (true) {
                        if (dibatalkan) {
                            berkasSebagian.delete()
                            return Hasil.Dibatalkan
                        }
                        val dibaca = input.read(penyangga)
                        if (dibaca < 0) break
                        output.write(penyangga, 0, dibaca)
                        terunduh += dibaca
                        val sekarang = System.currentTimeMillis()
                        if (sekarang - laporanTerakhir >= 200 || terunduh == total) {
                            laporanTerakhir = sekarang
                            val detik = (sekarang - mulai) / 1000
                            val kecepatan = if (sekarang > mulai) {
                                terunduh * 1000 / (sekarang - mulai)
                            } else 0L
                            onKemajuan(terunduh, total, detik, kecepatan)
                        }
                    }
                }
            }
            if (dibatalkan) {
                berkasSebagian.delete()
                return Hasil.Dibatalkan
            }
            if (total > 0 && terunduh != total) {
                berkasSebagian.delete()
                return Hasil.Gagal(
                    "Unduhan tidak lengkap: ${StoreLogic.formatMB(terunduh)} dari ${StoreLogic.formatMB(total)}."
                )
            }
            if (tujuan.exists()) tujuan.delete()
            if (!berkasSebagian.renameTo(tujuan)) {
                berkasSebagian.copyTo(tujuan, overwrite = true)
                berkasSebagian.delete()
            }
            val detikTotal = (System.currentTimeMillis() - mulai) / 1000
            onKemajuan(terunduh, if (total > 0) total else terunduh, detikTotal, 0L)
            return Hasil.Selesai(tujuan)
        } catch (e: Exception) {
            berkasSebagian.delete()
            return if (dibatalkan) {
                Hasil.Dibatalkan
            } else {
                Hasil.Gagal("Unduhan gagal: ${e.message ?: "koneksi bermasalah"}.")
            }
        } finally {
            koneksi = null
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }
}
