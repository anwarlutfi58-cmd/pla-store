package id.pla.store

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Pemeriksaan sidik jari sertifikat APK dan pemasangan memakai
 * PackageInstaller Session, mengikuti pola PLA Installer.
 * APK yang sidik jarinya bukan kunci PLA resmi ditolak sebelum dipasang.
 */
object Installer {

    const val ACTION_STATUS = "id.pla.store.INSTALL_STATUS"
    const val EXTRA_PACKAGE = "paket"
    const val EXTRA_LABEL_VARIAN = "label_varian"
    const val EXTRA_AKSI = "aksi"
    const val AKSI_PASANG = "pasang"
    const val AKSI_UNINSTALL = "uninstall"

    /** Sidik jari SHA-256 semua penandatangan APK, format berkolon huruf besar. */
    fun daftarSidikJari(context: Context, berkasApk: File): List<String> {
        val pm = context.packageManager
        val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(
                berkasApk.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(berkasApk.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: return emptyList()

        val sertifikat: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.map { it.toByteArray() } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() } ?: emptyList()
        }
        return sertifikat.map { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString(":") { "%02X".format(it) }
        }
    }

    /** SHA-256 isi berkas APK, huruf kecil, untuk dicocokkan katalog. */
    fun sha256Berkas(berkasApk: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(berkasApk).use { input ->
            val penyangga = ByteArray(64 * 1024)
            while (true) {
                val dibaca = input.read(penyangga)
                if (dibaca < 0) break
                digest.update(penyangga, 0, dibaca)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        null
    }

    fun namaPaketApk(context: Context, berkasApk: File): String? {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(berkasApk.absolutePath, 0)
        return info?.packageName
    }

    /** versionCode di dalam berkas APK unduhan, untuk anti penurunan versi. */
    fun versionCodeApk(context: Context, berkasApk: File): Long? {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(berkasApk.absolutePath, 0)
            ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    /**
     * Apakah PLA Store adalah pemasang tercatat (installer-of-record)
     * aplikasi ini. Syarat Android agar update boleh senyap.
     */
    fun tokoPemasangTercatat(context: Context, namaPaket: String): Boolean {
        val pm = context.packageManager
        val pemasang = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(namaPaket).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(namaPaket)
            }
        } catch (_: Exception) {
            null
        }
        if (pemasang == context.packageName) return true
        // Android 14+: pemilik update (update owner) juga berhak
        // update senyap, walau pemasang tercatatnya aplikasi lain.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pemilik = try {
                pm.getInstallSourceInfo(namaPaket).updateOwnerPackageName
            } catch (_: Exception) {
                null
            }
            if (pemilik == context.packageName) return true
        }
        return false
    }

    /** targetSdk di dalam berkas APK unduhan, untuk syarat senyap Android. */
    fun targetSdkApk(context: Context, berkasApk: File): Int? {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(berkasApk.absolutePath, 0)
            ?: return null
        return info.applicationInfo?.targetSdkVersion
    }

    private fun pengirimStatus(
        context: Context,
        kodePermintaan: Int,
        namaPaket: String,
        aksi: String,
        labelVarian: String?
    ): PendingIntent {
        val intent = Intent(ACTION_STATUS).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_PACKAGE, namaPaket)
            putExtra(EXTRA_AKSI, aksi)
            if (labelVarian != null) putExtra(EXTRA_LABEL_VARIAN, labelVarian)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
        return PendingIntent.getBroadcast(context, kodePermintaan, intent, flags)
    }

    /**
     * Memulai sesi pemasangan. Hasilnya datang lewat broadcast
     * [ACTION_STATUS] yang diterima MainActivity.
     *
     * Satu pencet: di Android 12+ selalu meminta
     * USER_ACTION_NOT_REQUIRED untuk semua jalur (instal katalog,
     * perbarui katalog, memperbarui PLA Store sendiri). Bila
     * syarat senyap Android terpenuhi, pemasangan selesai tanpa
     * ketukan kedua; bila tidak, Android mengirim
     * STATUS_PENDING_USER_ACTION dan MainActivity langsung
     * membuka satu konfirmasi sistem itu. Android di bawah 12
     * tidak punya pilihan ini, konfirmasi sistem selalu tampil.
     */
    fun pasang(
        context: Context,
        berkasApk: File,
        namaPaket: String,
        labelVarian: String
    ) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            StoreLogic.mintaTanpaAksiPengguna(Build.VERSION.SDK_INT)
        ) {
            params.setRequireUserAction(
                PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Jujur: PLA Store memang bertindak sebagai toko.
            // setPackageSource baru ada di API 33.
            params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
        }
        params.setAppPackageName(namaPaket)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            FileInputStream(berkasApk).use { input ->
                session.openWrite("package", 0, berkasApk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val pi = pengirimStatus(context, sessionId, namaPaket, AKSI_PASANG, labelVarian)
            session.commit(pi.intentSender)
        }
    }

    /**
     * Menghapus aplikasi lewat jalur sistem PackageInstaller.
     * Android menampilkan konfirmasi sistemnya; hasilnya datang lewat
     * broadcast [ACTION_STATUS] dengan aksi [AKSI_UNINSTALL].
     */
    fun uninstall(context: Context, namaPaket: String) {
        val pi = pengirimStatus(
            context, namaPaket.hashCode(), namaPaket, AKSI_UNINSTALL, null
        )
        context.packageManager.packageInstaller.uninstall(namaPaket, pi.intentSender)
    }

    /** Menerjemahkan kode status PackageInstaller ke Bahasa Indonesia yang jelas. */
    fun pesanStatus(status: Int, pesanSistem: String?): String = when (status) {
        PackageInstaller.STATUS_SUCCESS -> "Berhasil terpasang."
        PackageInstaller.STATUS_FAILURE_ABORTED -> "Pemasangan dibatalkan pengguna."
        PackageInstaller.STATUS_FAILURE_BLOCKED ->
            "Pemasangan diblokir sistem. ${pesanSistem ?: ""}".trim()
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            "Pemasangan konflik: paket sudah ada dengan tanda tangan berbeda."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
            "APK tidak kompatibel dengan HP ini."
        PackageInstaller.STATUS_FAILURE_INVALID ->
            "Berkas APK tidak valid atau rusak. ${pesanSistem ?: ""}".trim()
        PackageInstaller.STATUS_FAILURE_STORAGE ->
            "Penyimpanan tidak cukup untuk memasang."
        else -> "Pemasangan gagal. ${pesanSistem ?: "Sebab tidak diketahui."}".trim()
    }
}
