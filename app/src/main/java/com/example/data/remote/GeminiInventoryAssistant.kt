package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.model.DashboardSummary
import com.example.util.AlertIntentHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiExtractedMaterial(
    val nama: String,
    val kategori: String,
    val satuan: String,
    val stokPerkiraan: Double,
    val supplierName: String,
    val tanggalKadaluarsa: String
)

sealed interface AiStreamEvent {
    data class Chunk(val accumulatedText: String) : AiStreamEvent
    data class Completed(val finalText: String) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

class GeminiInventoryAssistant {

    companion object {
        private const val TAG = "GeminiInventoryAI"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 60_000L
    }

    private val advisorModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content {
                text(
                    "Kamu adalah Analis Gudang Bahan Baku senior untuk aplikasi GudangBahan. " +
                        "Berikan saran yang ringkas, terstruktur dalam poin Bahasa Indonesia yang jelas, " +
                        "fokus pada stok kritis, risiko kadaluarsa, optimasi HPP, penataan rak, dan prioritas reorder."
                )
            }
        )
    }

    private val extractionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "nama" to Schema.string(description = "Nama bahan baku yang terdeteksi dari foto label/kemasan"),
                "kategori" to Schema.string(description = "Kategori bahan, misal: Bahan Kering, Cairan, Bumbu, Kemasan, Dairy"),
                "satuan" to Schema.string(description = "Satuan ukur, misal: kg, g, L, ml, pcs, sak, karton"),
                "stokPerkiraan" to Schema.double(description = "Perkiraan jumlah/berat per kemasan sebagai angka"),
                "supplierName" to Schema.string(description = "Nama produsen atau supplier jika terlihat, kosongkan jika tidak ada"),
                "tanggalKadaluarsa" to Schema.string(description = "Tanggal kadaluarsa format yyyy-MM-dd jika terlihat, kosongkan jika tidak ada")
            ),
            optionalProperties = listOf("supplierName", "tanggalKadaluarsa")
        )
    }

    private val visionExtractionModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
            }
        )
    }

    fun streamInventoryQuestion(
        question: String,
        summary: DashboardSummary,
        items: List<BahanBakuEntity>,
        recentMovements: List<MutasiStokEntity>
    ): Flow<AiStreamEvent> = flow {
        val contextSnapshot = buildInventoryPromptContext(summary, items, recentMovements)
        val fullPrompt = """
            Data inventaris gudang saat ini:
            $contextSnapshot

            Pertanyaan / Permintaan Pengguna:
            $question
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(TIMEOUT_MS) {
                advisorModel.generateContentStream(fullPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(AiStreamEvent.Chunk(accumulated.toString()))
                    }
                }
            }
            if (accumulated.isNotBlank()) {
                emit(AiStreamEvent.Completed(accumulated.toString()))
            } else {
                emit(AiStreamEvent.Error("Model Gemini tidak mengembalikan jawaban. Coba ulangi pertanyaan."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out", e)
            emit(AiStreamEvent.Error("Permintaan AI melebihi batas waktu 60 detik. Periksa koneksi lalu coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini streaming failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Gagal memproses analisis Gemini."))
        }
    }

    suspend fun extractMaterialFromPhoto(bitmap: Bitmap): Result<AiExtractedMaterial> {
        return try {
            val response = withTimeout(TIMEOUT_MS) {
                visionExtractionModel.generateContent(
                    content {
                        image(bitmap)
                        text(
                            "Identifikasi bahan baku atau label kemasan pada foto ini. " +
                                "Keluarkan JSON terstruktur untuk mengisi form inventaris gudang dalam Bahasa Indonesia."
                        )
                    }
                )
            }
            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("Gemini tidak mengembalikan data JSON."))
            val json = JSONObject(jsonText)
            Result.success(
                AiExtractedMaterial(
                    nama = json.optString("nama", "").trim(),
                    kategori = json.optString("kategori", "Umum").trim().ifBlank { "Umum" },
                    satuan = json.optString("satuan", "kg").trim().ifBlank { "kg" },
                    stokPerkiraan = json.optDouble("stokPerkiraan", 1.0).coerceAtLeast(0.0),
                    supplierName = json.optString("supplierName", "").trim(),
                    tanggalKadaluarsa = json.optString("tanggalKadaluarsa", "").trim()
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision extraction timed out", e)
            Result.failure(IllegalStateException("Analisis foto melebihi batas waktu 60 detik."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision extraction failed", e)
            Result.failure(e)
        }
    }

    private fun buildInventoryPromptContext(
        summary: DashboardSummary,
        items: List<BahanBakuEntity>,
        movements: List<MutasiStokEntity>
    ): String {
        val topLowStock = items.filter { it.isLowStock }.take(15).joinToString("\n") {
            "- ${it.nama} [${it.locationCode}]: stok ${AlertIntentHelper.formatQty(it.stok)}/${AlertIntentHelper.formatQty(it.stokMinimum)} ${it.satuan}, HPP ${AlertIntentHelper.formatRupiah(it.hpp)}, Supplier: ${it.supplierName.ifBlank { "-" }}"
        }.ifBlank { "- Tidak ada stok menipis" }

        val expiring = items.filter { it.tanggalKadaluarsa.isNotBlank() }
            .sortedBy { it.daysUntilExpiry() ?: Long.MAX_VALUE }
            .take(10)
            .joinToString("\n") {
                "- ${it.nama}: exp ${it.tanggalKadaluarsa} (sisa ${it.daysUntilExpiry() ?: "-"} hari), stok ${AlertIntentHelper.formatQty(it.stok)} ${it.satuan}"
            }.ifBlank { "- Tidak ada data tanggal kadaluarsa" }

        val topValued = items.sortedByDescending { it.totalValue }.take(10).joinToString("\n") {
            "- ${it.nama} (${it.kategori}): nilai ${AlertIntentHelper.formatRupiah(it.totalValue)}, stok ${AlertIntentHelper.formatQty(it.stok)} ${it.satuan}"
        }.ifBlank { "- Belum ada item bahan" }

        val recentMoves = movements.take(10).joinToString("\n") {
            "- ${it.tipe} ${AlertIntentHelper.formatQty(it.jumlah)} ${it.satuan} ${it.bahanNama} (${it.approvalStatus})"
        }.ifBlank { "- Belum ada mutasi terbaru" }

        return """
            Ringkasan: Total SKU=${summary.totalSku}, Nilai HPP=${AlertIntentHelper.formatRupiah(summary.totalInventoryValue)}, Stok Menipis=${summary.lowStockCount}, Expired=${summary.expiredCount}, Segera Expired=${summary.expiringSoonCount}, Pending Approval=${summary.pendingApprovalCount}.
            Stok Menipis:
            $topLowStock
            Kadaluarsa Terdekat:
            $expiring
            Nilai Tertinggi:
            $topValued
            Mutasi Terakhir:
            $recentMoves
        """.trimIndent()
    }
}
