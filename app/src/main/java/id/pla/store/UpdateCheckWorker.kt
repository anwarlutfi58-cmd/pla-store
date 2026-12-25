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
 *
 * Notifikasi cerdas (perintah Bos 25 Des 2026): hanya muncul bila
 * ada pembaruan sungguhan (aplikasi terpasang dan katalog lebih
 * baru), pembaruan yang sama diberitahukan SEKALI saja — tanda
 * paket+versionCode terakhir yang diberitahukan disimpan, jadi
 * pemeriksaan berikutnya pagi/malam tidak mengulanginya, dan
 * menggeser notifikasi tidak memunculkannya lagi. Baru
 * diberitahukan lagi bila ada pembaruan yang lebih baru.
 * Notifikasi hilang sendiri sesudah sekitar 10 menit dan
 * dibatalkan saat PLA Store dibuka. Satu notifikasi ringkas saja.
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
            val tersedia = katalog.aplikasi.mapNotNull { aplikasi ->
                val varian = StoreLogic.pilihVarian(
                    aplikasi,
                    perangkat64,
                    prefs.getString(MainActivity.kunciVarianTerakhir(aplikasi.packageName), null)
                )
                val terpasang = KatalogLoader.versionCodeTerpasang(
                    applicationContext, aplikasi.packageName
                )
                if (varian != null &&
                    StoreLogic.keadaan(terpasang, varian) == Keadaan.ADA_PEMBARUAN
                ) {
                    StoreLogic.PembaruanTersedia(
                        nama = aplikasi.nama,
                        packageName = aplikasi.packageName,
                        versionCodeKatalog = varian.versionCode
                    )
                } else {
                    null
                }
            }
            val sudahDiberitahukan = StoreLogic.decodeTandaNotifikasi(
                prefs.getString(KUNCI_TANDA_NOTIFIKASI, null)
            )
            val baru = StoreLogic.pembaruanUntukDiberitahukan(
                tersedia, sudahDiberitahukan
            )
            if (baru.isEmpty()) {
                // Tidak ada yang baru: jangan tampilkan apa pun.
                // Notifikasi lama yang mungkin masih menggantung
                // (mis. pembaruan sudah selesai) dibersihkan.
                batalkanNotifikasi(applicationContext)
            } else if (tampilkanNotifikasi(baru)) {
                // Tanda disimpan hanya bila notifikasi benar-benar
                // ditampilkan; sesudah ini pembaruan yang sama tidak
                // diberitahukan lagi, termasuk bila digeser pengguna.
                prefs.edit().putString(
                    KUNCI_TANDA_NOTIFIKASI,
                    StoreLogic.encodeTandaNotifikasi(
                        StoreLogic.gabungTandaNotifikasi(sudahDiberitahukan, baru)
                    )
                ).apply()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    /** Mengembalikan true bila notifikasi benar-benar ditampilkan. */
    private fun tampilkanNotifikasi(
        baru: List<StoreLogic.PembaruanTersedia>
    ): Boolean {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
            ?: return false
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
        val teks = StoreLogic.teksNotifikasiPembaruan(baru)
        val notifikasi = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("PLA Store")
            .setContentText(teks)
            .setStyle(NotificationCompat.BigTextStyle().bigText(teks))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            // Muncul sebentar lalu hilang sendiri sekitar 10 menit.
            .setTimeoutAfter(StoreLogic.BATAS_TAMPIL_NOTIFIKASI_MS)
            .build()
        return try {
            manager.notify(ID_NOTIFIKASI, notifikasi)
            true
        } catch (_: SecurityException) {
            // Izin notifikasi belum diberikan; tanda tidak disimpan
            // supaya pembaruan tetap diberitahukan bila izin kelak ada.
            false
        }
    }

    companion object {
        private const val CHANNEL_ID = "pembaruan_pla_store"
        private const val NAMA_KERJA = "cek_pembaruan_pla_store"
        private const val KUNCI_TANDA_NOTIFIKASI = "notifikasi_pembaruan_terakhir"
        const val ID_NOTIFIKASI = 1001

        /** Toko dibuka = notifikasi pembaruan tidak diperlukan lagi. */
        fun batalkanNotifikasi(context: Context) {
            try {
                context.getSystemService(NotificationManager::class.java)
                    ?.cancel(ID_NOTIFIKASI)
            } catch (_: Exception) {
                // Tidak ada notifikasi yang perlu dibatalkan.
            }
        }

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
