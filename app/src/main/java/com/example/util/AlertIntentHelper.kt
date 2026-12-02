package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.BahanBakuEntity
import com.example.data.model.ExpiryHealth
import com.example.data.model.ReorderSuggestion
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

object AlertIntentHelper {

    private const val CHANNEL_ID = "gudang_stock_alerts"

    fun formatRupiah(amount: Double): String {
        val fmt = NumberFormat.getCurrencyInstance(Locale("id", "ID"))
        fmt.maximumFractionDigits = 0
        return fmt.format(amount)
    }

    fun formatQty(qty: Double): String {
        return if (qty % 1.0 == 0.0) qty.toLong().toString()
        else String.format(Locale("id", "ID"), "%.2f", qty)
    }

    fun buildLowStockAndExpiryMessage(items: List<BahanBakuEntity>): String {
        val low = items.filter { it.isLowStock }
        val exp = items.filter {
            it.expiryHealth() == ExpiryHealth.EXPIRED || it.expiryHealth() == ExpiryHealth.EXPIRING_SOON
        }
        return buildString {
            appendLine("*PERINGATAN INVENTARIS GUDANG BAHAN*")
            appendLine()
            if (low.isNotEmpty()) {
                appendLine("Stok Menipis (${low.size} item):")
                low.take(15).forEach {
                    appendLine("• ${it.nama}: ${formatQty(it.stok)} ${it.satuan} (Min: ${formatQty(it.stokMinimum)}) [${it.rak}/${it.bin}]")
                }
                appendLine()
            }
            if (exp.isNotEmpty()) {
                appendLine("Kadaluarsa / Hampir Expired (${exp.size} item):")
                exp.take(15).forEach {
                    appendLine("• ${it.nama}: Exp ${it.tanggalKadaluarsa} (Sisa ${formatQty(it.stok)} ${it.satuan})")
                }
            }
            if (low.isEmpty() && exp.isEmpty()) {
                appendLine("Semua stok dalam kondisi aman & tidak ada item mendekati kadaluarsa.")
            }
        }
    }

    fun buildReorderMessage(suggestion: ReorderSuggestion): String {
        return buildString {
            appendLine("Halo ${suggestion.supplierName.ifBlank { "Supplier" }},")
            appendLine("Kami ingin melakukan pemesanan ulang bahan baku berikut:")
            appendLine("• Bahan: ${suggestion.nama}")
            appendLine("• Jumlah Pesan: ${formatQty(suggestion.recommendedQty)} ${suggestion.satuan}")
            appendLine("• Estimasi Nilai: ${formatRupiah(suggestion.estimatedCost)}")
            appendLine("Mohon konfirmasi ketersediaan & jadwal pengiriman. Terima kasih.")
        }
    }

    fun sendWhatsApp(context: Context, phone: String, message: String) {
        val normalized = phone.replace(Regex("[^0-9]"), "").let {
            when {
                it.startsWith("0") -> "62" + it.drop(1)
                else -> it
            }
        }
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = if (normalized.isNotBlank()) {
            Uri.parse("https://wa.me/$normalized?text=$encoded")
        } else {
            Uri.parse("https://wa.me/?text=$encoded")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Kirim Notifikasi"))
        }
    }

    fun sendEmail(context: Context, email: String, subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Kirim Email Peringatan"))
        }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            context.startActivity(Intent.createChooser(fallback, "Kirim Email"))
        }
    }

    fun postLocalStockNotification(context: Context, lowCount: Int, expCount: Int) {
        if (lowCount == 0 && expCount == 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Peringatan Stok & Kadaluarsa",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Peringatan GudangBahan")
            .setContentText("$lowCount bahan stok menipis, $expCount bahan mendekati/lewat kadaluarsa.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(1001, notification)
        }
    }
}
