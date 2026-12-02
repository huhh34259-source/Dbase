package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryChartEntry
import com.example.data.model.DailyMovementEntry
import com.example.data.model.SheetConnectionState
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.SlateTealPrimary
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusCriticalBg
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusHealthyBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.util.AlertIntentHelper

@Composable
fun SyncStatusPill(
    sheetState: SheetConnectionState,
    isOnline: Boolean,
    pendingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, text) = when {
        !isOnline -> Quad(
            StatusWarningBg,
            Color(0xFF92400E),
            Icons.Rounded.CloudOff,
            if (pendingCount > 0) "Offline ($pendingCount antre)" else "Mode Offline"
        )
        sheetState is SheetConnectionState.Syncing -> Quad(
            StatusInfoBg,
            Color(0xFF075985),
            Icons.Rounded.Sync,
            "Menyinkronkan..."
        )
        sheetState is SheetConnectionState.Connected -> Quad(
            StatusHealthyBg,
            Color(0xFF065F46),
            Icons.Rounded.CloudDone,
            "Sheets • ${sheetState.lastSyncedLabel}"
        )
        sheetState is SheetConnectionState.AccessDenied || sheetState is SheetConnectionState.NotFound -> Quad(
            StatusCriticalBg,
            Color(0xFF991B1B),
            Icons.Rounded.ErrorOutline,
            "Sheet Bermasalah"
        )
        sheetState is SheetConnectionState.SchemaMismatch -> Quad(
            StatusWarningBg,
            Color(0xFF92400E),
            Icons.Rounded.WarningAmber,
            "Mapping Kolom"
        )
        else -> Quad(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.CloudOff,
            if (pendingCount > 0) "Lokal ($pendingCount antre)" else "Belum Terhubung"
        )
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(17.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CategoryValueBarChart(
    entries: List<CategoryChartEntry>,
    modifier: Modifier = Modifier
) {
    val palette = listOf(SlateTealPrimary, AmberAccent, CobaltSecondary, StatusHealthy, StatusInfo)
    val maxVal = (entries.maxOfOrNull { it.totalValue } ?: 1.0).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        if (entries.isEmpty()) {
            Text(
                "Belum ada data kategori bahan untuk ditampilkan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            entries.take(5).forEachIndexed { idx, entry ->
                val ratio = (entry.totalValue / maxVal).toFloat().coerceIn(0.04f, 1f)
                val barColor = palette[idx % palette.size]
                Column(modifier = Modifier.padding(vertical = 5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${entry.category} (${entry.itemCount} SKU)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            AlertIntentHelper.formatRupiah(entry.totalValue),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = Color.Gray.copy(alpha = 0.14f),
                            size = size,
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        drawRoundRect(
                            color = barColor,
                            size = Size(size.width * ratio, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyMovementChart(
    days: List<DailyMovementEntry>,
    modifier: Modifier = Modifier
) {
    val maxQty = (days.maxOfOrNull { maxOf(it.masukQty, it.keluarQty) } ?: 1.0).coerceAtLeast(1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(StatusHealthy, "Stok Masuk")
            LegendDot(AmberAccent, "Stok Keluar")
        }
        Spacer(Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            val count = days.size.coerceAtLeast(1)
            val groupWidth = size.width / count
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(8f)
            val chartBottom = size.height - 8f
            val chartHeight = chartBottom - 8f

            days.forEachIndexed { idx, day ->
                val centerX = idx * groupWidth + groupWidth / 2f
                val masukH = ((day.masukQty / maxQty).toFloat() * chartHeight).coerceAtLeast(if (day.masukQty > 0) 6f else 2f)
                val keluarH = ((day.keluarQty / maxQty).toFloat() * chartHeight).coerceAtLeast(if (day.keluarQty > 0) 6f else 2f)

                drawRoundRect(
                    color = StatusHealthy,
                    topLeft = Offset(centerX - barWidth - 3f, chartBottom - masukH),
                    size = Size(barWidth, masukH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = AmberAccent,
                    topLeft = Offset(centerX + 3f, chartBottom - keluarH),
                    size = Size(barWidth, keluarH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            days.forEach { day ->
                Text(
                    day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
