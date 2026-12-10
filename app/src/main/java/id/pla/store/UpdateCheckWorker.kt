package id.pla.store

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Pemeriksaan pembaruan berkala di latar belakang.
 * Bila ada aplikasi terpasang yang versi barunya tersedia di katalog,
 * pengguna diberi tahu lewat notifikasi Bahasa Indonesia.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val katalog = KatalogLoader.muat(applicationContext)
            val perangkat64 = KatalogLoader.perangkat64Bit()
            val prefs = applicationContext.getSharedPreferences(
                MainActivity.PREFS, Context.MODE_PRIVATE
            )
            val adaPembaruan = katalog.aplikasi.filter { aplikasi ->
                val varian = StoreLogic.pilihVarian(
                    aplikasi,
                    perangkat64,
                    prefs.getString(MainActivity.kunciVarianTerakhir(aplikasi.packageName), null)
                )
                val terpasang = KatalogLoader.versionCodeTerpasang(
                    applicationContext, aplikasi.packageName
                )
                StoreLogic.keadaan(terpasang, varian) == Keadaan.ADA_PEMBARUAN
            }
            if (adaPembaruan.isNotEmpty()) {
                tampilkanNotifikasi(adaPembaruan.map { it.nama })
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun tampilkanNotifikasi(namaAplikasi: List<String>) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pembaruan aplikasi",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Pemberitahuan bila ada pembaruan aplikasi PLA"
            }
            manager.createNotificationChannel(channel)
        }
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val teks = if (namaAplikasi.size == 1) {
            "Pembaruan tersedia: ${namaAplikasi[0]}. Buka PLA Store untuk memperbarui."
        } else {
            "Pembaruan tersedia untuk ${namaAplikasi.size} aplikasi: " +
                namaAplikasi.joinToString(", ") +
                ". Buka PLA Store untuk memperbarui."
        }
        val notifikasi = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("PLA Store")
            .setContentText(teks)
            .setStyle(NotificationCompat.BigTextStyle().bigText(teks))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(1001, notifikasi)
        } catch (_: SecurityException) {
            // Izin notifikasi belum diberikan; pemeriksaan tetap berjalan diam-diam.
        }
    }

    companion object {
        private const val CHANNEL_ID = "pembaruan_pla_store"
        private const val NAMA_KERJA = "cek_pembaruan_pla_store"

        fun jadwalkan(context: Context) {
            val permintaan = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                12, TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAMA_KERJA,
                ExistingPeriodicWorkPolicy.KEEP,
                permintaan
            )
        }
    }
}
