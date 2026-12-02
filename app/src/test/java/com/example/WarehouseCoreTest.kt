package com.example

import com.example.data.local.BahanBakuEntity
import com.example.data.model.ExpiryHealth
import com.example.data.remote.GoogleSheetsDriveClient
import com.example.util.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class WarehouseCoreTest {

    @Test
    fun `detectColumnMapping maps Indonesian and English aliases accurately`() {
        val headers = listOf("Kode", "Nama Barang", "Jenis", "Qty", "Satuan", "Gudang", "Rak", "Bin", "Harga", "Expired")
        val (confident, mapping) = GoogleSheetsDriveClient.detectColumnMapping(headers)
        assertTrue(confident)
        assertEquals(1, mapping.namaCol)
        assertEquals(3, mapping.stokCol)
        assertEquals(4, mapping.satuanCol)
        assertEquals(5, mapping.gudangCol)
        assertEquals(6, mapping.rakCol)
        assertEquals(7, mapping.binCol)
        assertEquals(8, mapping.hppCol)
        assertEquals(9, mapping.kadaluarsaCol)
    }

    @Test
    fun `detectColumnMapping flags mismatched sheet when essential columns missing`() {
        val foreignHeaders = listOf("Timestamp", "Email", "Catatan")
        val (confident, _) = GoogleSheetsDriveClient.detectColumnMapping(foreignHeaders)
        assertFalse(confident)
    }

    @Test
    fun `csv and xlsx exports generate valid structured bytes`() {
        val items = listOf(
            BahanBakuEntity(
                id = "BHN-01",
                barcode = "899123456",
                nama = "Tepung Terigu Protein Tinggi",
                kategori = "Bahan Kering",
                stok = 12.0,
                stokMinimum = 20.0,
                satuan = "kg",
                gudang = "Gudang Utama",
                rak = "R-01",
                bin = "B-2",
                hpp = 14500.0,
                supplierName = "PT Bogasari",
                tanggalKadaluarsa = "2020-01-01"
            )
        )

        assertTrue(items.first().isLowStock)
        assertEquals(ExpiryHealth.EXPIRED, items.first().expiryHealth())

        val csv = ReportExporter.generateCsvBytes(items).toString(Charsets.UTF_8)
        assertTrue(csv.contains("Tepung Terigu Protein Tinggi"))
        assertTrue(csv.contains("MENIPIS"))
        assertTrue(csv.contains("EXPIRED"))

        val xlsxBytes = ReportExporter.generateXlsxBytes(items, emptyList(), emptyList(), emptyList(), emptyList())
        val entries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("xl/workbook.xml"))
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"))
    }
}
