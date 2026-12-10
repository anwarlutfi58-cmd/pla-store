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

    fun namaPaketApk(context: Context, berkasApk: File): String? {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(berkasApk.absolutePath, 0)
        return info?.packageName
    }

    /**
     * Memulai sesi pemasangan. Hasilnya datang lewat broadcast
     * [ACTION_STATUS] yang diterima MainActivity.
     */
    fun pasang(context: Context, berkasApk: File, namaPaket: String, labelVarian: String) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            // Jujur: PLA Store memang bertindak sebagai toko.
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
            val intent = Intent(ACTION_STATUS).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_PACKAGE, namaPaket)
                putExtra(EXTRA_LABEL_VARIAN, labelVarian)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
            val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pi.intentSender)
        }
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
