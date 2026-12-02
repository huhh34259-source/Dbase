package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.model.ExpiryHealth
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ReportExporter {

    private val dateFmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))

    fun generateCsvBytes(items: List<BahanBakuEntity>): ByteArray {
        val sb = StringBuilder()
        // UTF-8 BOM for Excel compatibility
        sb.append('\uFEFF')
        sb.appendLine(
            listOf(
                "ID", "Barcode", "Nama Bahan", "Kategori", "Stok", "Stok Minimum",
                "Satuan", "Gudang", "Rak", "Bin", "HPP (Rp)", "Total Nilai (Rp)",
                "Supplier", "Tanggal Kadaluarsa", "Status Stok", "Status Kadaluarsa"
            ).joinToString(",") { escapeCsv(it) }
        )
        items.forEach { item ->
            val stockStatus = if (item.isLowStock) "MENIPIS" else "AMAN"
            val expStatus = when (item.expiryHealth()) {
                ExpiryHealth.EXPIRED -> "EXPIRED"
                ExpiryHealth.EXPIRING_SOON -> "HAMPIR EXPIRED"
                ExpiryHealth.HEALTHY -> "BAIK"
                ExpiryHealth.NO_EXPIRY -> "-"
            }
            sb.appendLine(
                listOf(
                    item.id,
                    item.barcode,
                    item.nama,
                    item.kategori,
                    formatQtyPlain(item.stok),
                    formatQtyPlain(item.stokMinimum),
                    item.satuan,
                    item.gudang,
                    item.rak,
                    item.bin,
                    item.hpp.toLong().toString(),
                    item.totalValue.toLong().toString(),
                    item.supplierName,
                    item.tanggalKadaluarsa,
                    stockStatus,
                    expStatus
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun generatePdfBytes(
        items: List<BahanBakuEntity>,
        mutasiList: List<MutasiStokEntity> = emptyList(),
        reportTitle: String = "Laporan Inventaris Bahan Baku"
    ): ByteArray {
        val doc = PdfDocument()
        val pageWidth = 595 // A4 width in points (72 dpi)
        val pageHeight = 842

        val titlePaint = Paint().apply {
            color = Color.rgb(15, 61, 62)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(75, 93, 95)
            textSize = 10f
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(15, 61, 62)
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint().apply {
            color = Color.rgb(16, 29, 30)
            textSize = 8.5f
        }
        val alertTextPaint = Paint().apply {
            color = Color.rgb(180, 35, 24)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val altBgPaint = Paint().apply {
            color = Color.rgb(244, 247, 246)
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(203, 213, 210)
            strokeWidth = 0.7f
        }

        val totalVal = items.sumOf { it.totalValue }
        val lowCount = items.count { it.isLowStock }
        val expCount = items.count {
            it.expiryHealth() == ExpiryHealth.EXPIRED || it.expiryHealth() == ExpiryHealth.EXPIRING_SOON
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 42f

        fun drawHeader(c: Canvas, pNum: Int) {
            c.drawText(reportTitle, 32f, 40f, titlePaint)
            c.drawText(
                "Dicetak: ${dateFmt.format(Date())}  |  SKU: ${items.size}  |  Total Nilai HPP: ${formatRupiahShort(totalVal)}  |  Menipis: $lowCount  |  Exp: $expCount",
                32f,
                58f,
                subtitlePaint
            )
            c.drawLine(32f, 68f, pageWidth - 32f, 68f, dividerPaint)
            c.drawText("Halaman $pNum", pageWidth - 82f, pageHeight - 24f, subtitlePaint)
        }

        fun drawTableColumns(c: Canvas, topY: Float): Float {
            c.drawRect(32f, topY, pageWidth - 32f, topY + 22f, headerBgPaint)
            val ty = topY + 14.5f
            c.drawText("Nama Bahan", 38f, ty, headerTextPaint)
            c.drawText("Kategori", 168f, ty, headerTextPaint)
            c.drawText("Stok", 252f, ty, headerTextPaint)
            c.drawText("Lokasi (G/R/B)", 320f, ty, headerTextPaint)
            c.drawText("HPP", 435f, ty, headerTextPaint)
            c.drawText("Exp", 505f, ty, headerTextPaint)
            return topY + 24f
        }

        drawHeader(canvas, pageNum)
        y = drawTableColumns(canvas, 80f)

        items.forEachIndexed { idx, item ->
            if (y > pageHeight - 56f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, pageNum)
                y = drawTableColumns(canvas, 80f)
            }

            if (idx % 2 == 1) {
                canvas.drawRect(32f, y, pageWidth - 32f, y + 20f, altBgPaint)
            }
            val ty = y + 13.5f
            val paintToUse = if (item.isLowStock || item.expiryHealth() == ExpiryHealth.EXPIRED) alertTextPaint else rowTextPaint
            canvas.drawText(item.nama.take(24), 38f, ty, paintToUse)
            canvas.drawText(item.kategori.take(14), 168f, ty, rowTextPaint)
            canvas.drawText("${formatQtyPlain(item.stok)} ${item.satuan}", 252f, ty, paintToUse)
            canvas.drawText("${item.gudang.take(10)} ${item.rak}/${item.bin}".take(20), 320f, ty, rowTextPaint)
            canvas.drawText(formatRupiahShort(item.hpp), 435f, ty, rowTextPaint)
            canvas.drawText(item.tanggalKadaluarsa.ifBlank { "-" }.take(10), 505f, ty, rowTextPaint)
            canvas.drawLine(32f, y + 20f, pageWidth - 32f, y + 20f, dividerPaint)
            y += 20f
        }

        // Optional recent movements footer section if space permits
        if (mutasiList.isNotEmpty()) {
            if (y > pageHeight - 130f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, pageNum)
                y = 84f
            } else {
                y += 18f
            }
            canvas.drawText("Ringkasan Mutasi Terbaru (${mutasiList.take(15).size} transaksi)", 32f, y, titlePaint.apply { textSize = 12f })
            y += 14f
            mutasiList.take(15).forEach { m ->
                if (y > pageHeight - 40f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    drawHeader(canvas, pageNum)
                    y = 80f
                }
                val line = "${dateFmt.format(Date(m.timestamp))} | ${m.tipe} | ${m.bahanNama.take(22)} | ${formatQtyPlain(m.jumlah)} ${m.satuan} | ${m.approvalStatus}"
                canvas.drawText(line, 34f, y + 10f, rowTextPaint)
                y += 15f
            }
        }

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /**
     * Generates a valid multi-sheet OOXML (.xlsx) workbook using pure Kotlin ZipOutputStream.
     */
    fun generateXlsxBytes(
        items: List<BahanBakuEntity>,
        mutasi: List<MutasiStokEntity>,
        suppliers: List<SupplierEntity>,
        pembelian: List<PembelianEntity>,
        opnames: List<StockOpnameEntity>
    ): ByteArray {
        val sheets = listOf(
            "BahanBaku" to (listOf(
                listOf("ID", "Barcode", "Nama", "Kategori", "Stok", "Minimum", "Satuan", "Gudang", "Rak", "Bin", "HPP", "Supplier", "Kadaluarsa")
            ) + items.map {
                listOf(it.id, it.barcode, it.nama, it.kategori, formatQtyPlain(it.stok), formatQtyPlain(it.stokMinimum), it.satuan, it.gudang, it.rak, it.bin, it.hpp.toLong().toString(), it.supplierName, it.tanggalKadaluarsa)
            }),
            "MutasiStok" to (listOf(
                listOf("ID", "Bahan", "Tipe", "Jumlah", "Satuan", "Sebelum", "Sesudah", "Lokasi", "Catatan", "Operator", "Status", "Waktu")
            ) + mutasi.map {
                listOf(it.id, it.bahanNama, it.tipe, formatQtyPlain(it.jumlah), it.satuan, formatQtyPlain(it.stokSebelum), formatQtyPlain(it.stokSesudah), it.lokasiGudang, it.catatan, it.actorEmail, it.approvalStatus, dateFmt.format(Date(it.timestamp)))
            }),
            "Supplier" to (listOf(
                listOf("ID", "Nama", "Kategori", "WhatsApp", "Email", "Alamat", "Lead Time")
            ) + suppliers.map {
                listOf(it.id, it.nama, it.kategoriUtama, it.phoneWa, it.email, it.alamat, it.leadTimeHari.toString())
            }),
            "Pembelian" to (listOf(
                listOf("ID", "Supplier", "Bahan", "Qty", "Satuan", "Harga/Unit", "Total", "Referensi", "Tanggal")
            ) + pembelian.map {
                listOf(it.id, it.supplierNama, it.bahanNama, formatQtyPlain(it.qty), it.satuan, it.hargaPerUnit.toLong().toString(), it.totalHarga.toLong().toString(), it.noReferensi, dateFmt.format(Date(it.tanggal)))
            }),
            "StockOpname" to (listOf(
                listOf("ID", "Bahan", "Gudang", "Rak/Bin", "Sistem", "Fisik", "Selisih", "Nilai Selisih", "Catatan", "Tanggal")
            ) + opnames.map {
                listOf(it.id, it.bahanNama, it.gudang, it.rakBin, formatQtyPlain(it.stokSistem), formatQtyPlain(it.stokFisik), formatQtyPlain(it.selisih), it.nilaiSelisih.toLong().toString(), it.catatan, dateFmt.format(Date(it.timestamp)))
            })
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addEntry(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("\n") { idx ->
                """<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            addEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/contenttypes">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  $sheetOverrides
</Types>"""
            )

            addEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            val sheetTags = sheets.mapIndexed { idx, (name, _) ->
                """<sheet name="${escapeXml(name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
            }.joinToString("\n    ")

            addEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    $sheetTags
  </sheets>
</workbook>"""
            )

            val wbRels = sheets.indices.joinToString("\n  ") { idx ->
                """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
            }
            addEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $wbRels
</Relationships>"""
            )

            sheets.forEachIndexed { idx, (_, rows) ->
                addEntry("xl/worksheets/sheet${idx + 1}.xml", buildWorksheetXml(rows))
            }
        }
        return baos.toByteArray()
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            sb.append("""<row r="${rIdx + 1}">""")
            row.forEachIndexed { cIdx, value ->
                val ref = "${colLetter(cIdx)}${rIdx + 1}"
                val numeric = if (rIdx > 0) value.toDoubleOrNull() else null
                if (numeric != null && !value.startsWith("0") && value.length < 12) {
                    sb.append("""<c r="$ref"><v>$numeric</v></c>""")
                } else {
                    sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    fun writeToUri(context: Context, uri: Uri, bytes: ByteArray) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    fun shareFileViaChooser(context: Context, fileName: String, mimeType: String, bytes: ByteArray) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, fileName)
        outFile.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan / Simpan $fileName"))
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun escapeXml(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun formatQtyPlain(v: Double): String {
        return if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)
    }

    private fun formatRupiahShort(amount: Double): String {
        return "Rp" + String.format(Locale("id", "ID"), "%,.0f", amount)
    }
}
