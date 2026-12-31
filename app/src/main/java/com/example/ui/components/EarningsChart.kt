package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Gig
import com.example.data.GigStatus
import com.example.data.formatCompactCurrency
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald600
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DailyEarningBucket(
    val label: String,
    val paidCents: Long,
    val requestedCents: Long,
)

@Composable
fun WeeklyEarningsChart(
    gigs: List<Gig>,
    modifier: Modifier = Modifier,
) {
    val buckets = remember(gigs) {
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        val dayStarts = (6 downTo 0).map { offset ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -offset)
            c.timeInMillis to dayFmt.format(c.time)
        }
        val dayMs = 24L * 60L * 60L * 1000L

        dayStarts.map { (startMs, label) ->
            val endMs = startMs + dayMs
            var paid = 0L
            var req = 0L
            gigs.forEach { gig ->
                val tsMs = (gig.paidAt ?: gig.requestedAt ?: gig.createdAt)?.toDate()?.time ?: return@forEach
                if (tsMs in startMs until endMs) {
                    when (gig.parsedStatus) {
                        GigStatus.PAID -> paid += gig.amountCents
                        GigStatus.REQUESTED -> req += gig.amountCents
                        GigStatus.DRAFT -> {}
                    }
                }
            }
            DailyEarningBucket(label = label, paidCents = paid, requestedCents = req)
        }
    }

    val maxVal = remember(buckets) {
        (buckets.maxOfOrNull { it.paidCents + it.requestedCents } ?: 0L).coerceAtLeast(1000L)
    }
    val weekPaid = remember(buckets) { buckets.sumOf { it.paidCents } }
    val weekReq = remember(buckets) { buckets.sumOf { it.requestedCents } }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val paidColor = Emerald600
    val pendingColor = Amber500

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(
                        text = "Last 7 Days",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Paid ${formatCompactCurrency(weekPaid)} · Pending ${formatCompactCurrency(weekReq)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChartLegendDot(color = paidColor, label = "Paid")
                    ChartLegendDot(color = pendingColor, label = "Pending")
                }
            }

            Spacer(Modifier.height(20.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val h = size.height
                val w = size.width
                val slotWidth = w / buckets.size
                val barWidth = (slotWidth * 0.44f).coerceAtMost(28.dp.toPx())
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                // Horizontal guide lines
                listOf(0.0f, 0.5f, 1.0f).forEach { fraction ->
                    val y = h - (h * fraction)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                buckets.forEachIndexed { index, bucket ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val left = centerX - barWidth / 2f
                    val paidH = (bucket.paidCents.toFloat() / maxVal.toFloat()) * (h - 8.dp.toPx())
                    val reqH = (bucket.requestedCents.toFloat() / maxVal.toFloat()) * (h - 8.dp.toPx())

                    // Subtle empty track pill
                    drawRoundRect(
                        color = gridColor.copy(alpha = 0.35f),
                        topLeft = Offset(left, h - 6.dp.toPx()),
                        size = Size(barWidth, 6.dp.toPx()),
                        cornerRadius = corner,
                    )

                    if (paidH > 0f) {
                        drawRoundRect(
                            color = paidColor,
                            topLeft = Offset(left, h - paidH),
                            size = Size(barWidth, paidH),
                            cornerRadius = corner,
                        )
                    }
                    if (reqH > 0f) {
                        val gap = if (paidH > 0f) 3.dp.toPx() else 0f
                        val topY = (h - paidH - gap - reqH).coerceAtLeast(0f)
                        val drawH = (h - paidH - gap - topY).coerceAtLeast(0f)
                        if (drawH > 0f) {
                            drawRoundRect(
                                color = pendingColor,
                                topLeft = Offset(left, topY),
                                size = Size(barWidth, drawH),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                buckets.forEach { bucket ->
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
