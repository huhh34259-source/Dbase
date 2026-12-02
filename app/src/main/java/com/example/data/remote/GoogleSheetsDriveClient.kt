package com.example.data.remote

import com.example.data.model.ColumnMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

sealed interface SheetsApiResult<out T> {
    data class Success<T>(val data: T) : SheetsApiResult<T>
    data class HttpError(val code: Int, val message: String) : SheetsApiResult<Nothing>
    data class NetworkError(val message: String) : SheetsApiResult<Nothing>
}

data class SpreadsheetMetadata(
    val title: String,
    val sheetTabs: List<String>
)

class GoogleSheetsDriveClient(private val client: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getSpreadsheetMetadata(
        accessToken: String,
        spreadsheetId: String
    ): SheetsApiResult<SpreadsheetMetadata> = withContext(Dispatchers.IO) {
        val url =
            "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?fields=properties.title,sheets.properties.title"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        executeJson(req) { json ->
            val title = json.optJSONObject("properties")?.optString("title", "Spreadsheet") ?: "Spreadsheet"
            val sheetsArr = json.optJSONArray("sheets") ?: JSONArray()
            val tabs = buildList {
                for (i in 0 until sheetsArr.length()) {
                    val tabTitle = sheetsArr.optJSONObject(i)
                        ?.optJSONObject("properties")
                        ?.optString("title")
                    if (!tabTitle.isNullOrBlank()) add(tabTitle)
                }
            }
            SpreadsheetMetadata(title = title, sheetTabs = tabs)
        }
    }

    suspend fun readRange(
        accessToken: String,
        spreadsheetId: String,
        rangeA1: String
    ): SheetsApiResult<List<List<String>>> = withContext(Dispatchers.IO) {
        val encodedRange = URLEncoder.encode(rangeA1, "UTF-8").replace("+", "%20")
        val url = "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        executeJson(req) { json ->
            val values = json.optJSONArray("values") ?: JSONArray()
            val rows = mutableListOf<List<String>>()
            for (i in 0 until values.length()) {
                val rowArr = values.optJSONArray(i) ?: continue
                val row = mutableListOf<String>()
                for (j in 0 until rowArr.length()) {
                    row.add(rowArr.optString(j, ""))
                }
                rows.add(row)
            }
            rows
        }
    }

    suspend fun writeRange(
        accessToken: String,
        spreadsheetId: String,
        rangeA1: String,
        rows: List<List<String>>
    ): SheetsApiResult<Unit> = withContext(Dispatchers.IO) {
        val encodedRange = URLEncoder.encode(rangeA1, "UTF-8").replace("+", "%20")
        val url =
            "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange?valueInputOption=USER_ENTERED"

        val valuesJson = JSONArray()
        rows.forEach { r ->
            val rowArr = JSONArray()
            r.forEach { cell -> rowArr.put(cell) }
            valuesJson.put(rowArr)
        }
        val bodyObj = JSONObject().apply {
            put("range", rangeA1)
            put("majorDimension", "ROWS")
            put("values", valuesJson)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .put(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        executeJson(req) { Unit }
    }

    suspend fun clearRange(
        accessToken: String,
        spreadsheetId: String,
        rangeA1: String
    ): SheetsApiResult<Unit> = withContext(Dispatchers.IO) {
        val encodedRange = URLEncoder.encode(rangeA1, "UTF-8").replace("+", "%20")
        val url =
            "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange:clear"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .post("{}".toRequestBody(jsonMediaType))
            .build()

        executeJson(req) { Unit }
    }

    suspend fun createTabsIfMissing(
        accessToken: String,
        spreadsheetId: String,
        existingTabs: List<String>,
        requiredTabs: List<String>
    ): SheetsApiResult<List<String>> = withContext(Dispatchers.IO) {
        val missing = requiredTabs.filter { reqTab ->
            existingTabs.none { it.equals(reqTab, ignoreCase = true) }
        }
        if (missing.isEmpty()) return@withContext SheetsApiResult.Success(emptyList())

        val requestsArr = JSONArray()
        missing.forEach { tabName ->
            val addSheetObj = JSONObject().apply {
                put(
                    "addSheet",
                    JSONObject().put(
                        "properties",
                        JSONObject().put("title", tabName)
                    )
                )
            }
            requestsArr.put(addSheetObj)
        }

        val bodyObj = JSONObject().put("requests", requestsArr)
        val url = "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId:batchUpdate"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        executeJson(req) { missing }
    }

    suspend fun findOrCreateDriveFolder(
        accessToken: String,
        folderName: String
    ): SheetsApiResult<String> = withContext(Dispatchers.IO) {
        val escaped = folderName.replace("'", "\\'")
        val query = "name='$escaped' and mimeType='application/vnd.google-apps.folder' and trashed=false"
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val searchUrl =
            "https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=files(id,name)"

        val searchReq = Request.Builder()
            .url(searchUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        when (val searchRes = executeJson(searchReq) { json ->
            val arr = json.optJSONArray("files")
            if (arr != null && arr.length() > 0) arr.optJSONObject(0)?.optString("id") else null
        }) {
            is SheetsApiResult.Success -> {
                val existingId = searchRes.data
                if (!existingId.isNullOrBlank()) {
                    return@withContext SheetsApiResult.Success(existingId)
                }
            }
            is SheetsApiResult.HttpError -> return@withContext searchRes
            is SheetsApiResult.NetworkError -> return@withContext searchRes
        }

        val meta = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val createReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(meta.toString().toRequestBody(jsonMediaType))
            .build()

        executeJson(createReq) { json -> json.optString("id", "") }
    }

    suspend fun uploadFileToDrive(
        accessToken: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        folderId: String? = null
    ): SheetsApiResult<String> = withContext(Dispatchers.IO) {
        val metadata = JSONObject().apply {
            put("name", fileName)
            if (!folderId.isNullOrBlank()) {
                put("parents", JSONArray().put(folderId))
            }
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addPart(
                okhttp3.Headers.headersOf("Content-Type", "application/json; charset=UTF-8"),
                metadata.toString().toRequestBody(jsonMediaType)
            )
            .addPart(
                okhttp3.Headers.headersOf("Content-Type", mimeType),
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(body)
            .build()

        executeJson(req) { json ->
            val webLink = json.optString("webViewLink", "")
            val id = json.optString("id", "")
            webLink.ifBlank { "https://drive.google.com/file/d/$id/view" }
        }
    }

    private fun <T> executeJson(request: Request, parser: (JSONObject) -> T): SheetsApiResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: response.message
                    SheetsApiResult.HttpError(response.code, errMsg)
                } else {
                    val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
                    SheetsApiResult.Success(parser(json))
                }
            }
        } catch (e: IOException) {
            SheetsApiResult.NetworkError(e.localizedMessage ?: "Tidak ada koneksi internet")
        } catch (e: Exception) {
            SheetsApiResult.NetworkError(e.localizedMessage ?: "Kesalahan parsing respons Google API")
        }
    }

    companion object {
        /**
         * Inspects row 1 headers of an arbitrary sheet and attempts smart alias matching.
         * Returns Pair(isConfidentMatch, suggestedMapping).
         */
        fun detectColumnMapping(headers: List<String>): Pair<Boolean, ColumnMapping> {
            if (headers.isEmpty()) return false to ColumnMapping()
            val normalized = headers.map { it.trim().lowercase() }

            fun findIndex(vararg keywords: String): Int {
                normalized.forEachIndexed { idx, h ->
                    if (keywords.any { kw -> h == kw || h.contains(kw) }) return idx
                }
                return -1
            }

            val idIdx = findIndex("id", "sku", "kode bahan")
            val barcodeIdx = findIndex("barcode", "qr", "ean", "upc")
            val namaIdx = findIndex("nama", "name", "bahan", "barang", "item", "material", "produk")
            val katIdx = findIndex("kategori", "category", "jenis", "tipe", "kelompok")
            val stokIdx = findIndex("stok", "stock", "qty", "jumlah", "saldo", "sisa")
            val minIdx = findIndex("min", "minimum", "batas", "reorder", "safety")
            val satIdx = findIndex("satuan", "unit", "uom")
            val gudangIdx = findIndex("gudang", "warehouse", "lokasi", "cabang")
            val rakIdx = findIndex("rak", "rack", "shelf")
            val binIdx = findIndex("bin", "slot", "laci", "posisi")
            val hppIdx = findIndex("hpp", "harga", "price", "cost", "nilai")
            val supIdx = findIndex("supplier", "pemasok", "vendor")
            val expIdx = findIndex("kadaluarsa", "expired", "exp", "tgl exp", "expiry")
            val fotoIdx = findIndex("foto", "photo", "gambar", "image", "img")
            val updIdx = findIndex("updated", "diubah", "timestamp")

            val confident = namaIdx >= 0 && stokIdx >= 0
            val mapping = ColumnMapping(
                idCol = if (idIdx >= 0) idIdx else 0,
                barcodeCol = if (barcodeIdx >= 0) barcodeIdx else 1,
                namaCol = if (namaIdx >= 0) namaIdx else 2,
                kategoriCol = if (katIdx >= 0) katIdx else 3,
                stokCol = if (stokIdx >= 0) stokIdx else 4,
                stokMinimumCol = if (minIdx >= 0) minIdx else 5,
                satuanCol = if (satIdx >= 0) satIdx else 6,
                gudangCol = if (gudangIdx >= 0) gudangIdx else 7,
                rakCol = if (rakIdx >= 0) rakIdx else 8,
                binCol = if (binIdx >= 0) binIdx else 9,
                hppCol = if (hppIdx >= 0) hppIdx else 10,
                supplierCol = if (supIdx >= 0) supIdx else 11,
                kadaluarsaCol = if (expIdx >= 0) expIdx else 12,
                fotoUriCol = if (fotoIdx >= 0) fotoIdx else 13,
                updatedAtCol = if (updIdx >= 0) updIdx else 14
            )
            return confident to mapping
        }
    }
}
