package id.pla.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanduanTest {

    private val teks = PanduanPemasangan.semuaTeks()

    @Test
    fun `panduan memuat sebab blokir dan jadwalnya`() {
        assertTrue(teks.contains("dari Google, bukan dari Android"))
        assertTrue(teks.contains("1 Maret 2027"))
        assertTrue(teks.contains("tidak dihapus"))
    }

    @Test
    fun `langkah alur lanjutan lengkap dan berurutan`() {
        val langkah = PanduanPemasangan.bagian
            .first { it.bernomor }.langkah
        assertEquals(10, langkah.size)
        // Urutan wajib: Nomor bentukan -> Opsi pengembang -> nyalakan
        // -> konfirmasi penipu -> restart -> tunggu 24 jam ->
        // konfirmasi lagi -> pilih Selamanya -> Tetap instal.
        assertTrue(langkah[0].contains("Nomor bentukan 7 kali"))
        assertTrue(langkah[2].contains("Opsi pengembang"))
        assertTrue(langkah[3].contains("belum terverifikasi"))
        assertTrue(langkah[4].contains("penipu"))
        assertTrue(langkah[5].contains("Restart"))
        assertTrue(langkah[6].contains("Tunggu 24 jam"))
        assertTrue(langkah[7].contains("Sesudah 24 jam"))
        assertTrue(langkah[8].contains("Selamanya"))
        assertTrue(langkah[8].contains("cukup sekali"))
        assertTrue(langkah[9].contains("Tetap instal"))
    }

    @Test
    fun `peringatan penipu dan alternatif bantuan ada`() {
        assertTrue(teks.contains("orang asing"))
        assertTrue(teks.contains("tanda penipuan"))
        assertTrue(teks.contains("ADB"))
        assertTrue(teks.contains("sekali untuk satu HP"))
    }

    @Test
    fun `tidak ada langkah kosong`() {
        for (bagian in PanduanPemasangan.bagian) {
            assertTrue(bagian.judul.isNotBlank())
            assertTrue(bagian.langkah.isNotEmpty())
            for (langkah in bagian.langkah) {
                assertTrue(langkah.isNotBlank())
            }
        }
    }
}
