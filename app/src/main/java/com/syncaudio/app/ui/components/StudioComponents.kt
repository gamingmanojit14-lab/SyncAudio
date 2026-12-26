package com.syncaudio.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncaudio.app.core.MAX_RECEIVER_SLOTS
import com.syncaudio.app.core.SyncTelemetryPoint
import com.syncaudio.app.ui.theme.ElectricCyan
import com.syncaudio.app.ui.theme.MonoFontFamily
import com.syncaudio.app.ui.theme.SignalAmber
import com.syncaudio.app.ui.theme.SignalCoral
import com.syncaudio.app.ui.theme.SignalEmerald
import com.syncaudio.app.ui.theme.StudioBorder
import com.syncaudio.app.ui.theme.StudioSurface
import com.syncaudio.app.ui.theme.StudioSurfaceHigh
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = StudioSurface,
    borderColor: Color = StudioBorder,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        content()
    }
}

@Composable
fun StatusPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (pulsing) accentColor else accentColor.copy(alpha = 0.85f))
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ConnectedRingGauge(
    connectedCount: Int,
    maxCount: Int = MAX_RECEIVER_SLOTS,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = (connectedCount.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 200f),
        label = "connected_ring"
    )
    val accent = when {
        connectedCount > 0 && isActive -> SignalEmerald
        isActive -> ElectricCyan
        else -> MaterialTheme.colorScheme.outline
    }

    Box(modifier = modifier.size(138.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val startAngle = 140f
            val sweepTotal = 260f

            // Subtle segment ticks for each of the 10 receiver slots
            val cx = size.width / 2f
            val cy = size.height / 2f
            val tickOuter = size.width / 2f
            val tickInner = tickOuter - 4.dp.toPx()
            for (i in 0..maxCount) {
                val angleDeg = startAngle + (sweepTotal * (i.toFloat() / maxCount))
                val rad = Math.toRadians(angleDeg.toDouble())
                drawLine(
                    color = if (i <= connectedCount && connectedCount > 0) accent else Color(0xFF2B394D),
                    start = Offset(cx + cos(rad).toFloat() * tickInner, cy + sin(rad).toFloat() * tickInner),
                    end = Offset(cx + cos(rad).toFloat() * tickOuter, cy + sin(rad).toFloat() * tickOuter),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawArc(
                color = Color(0xFF1D2735),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(ElectricCyan, SignalEmerald, ElectricCyan)),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$connectedCount/$maxCount",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )
            )
            Text(
                text = "RECEIVERS",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.2.sp
                )
            )
        }
    }
}

@Composable
fun SignalLevelMeter(
    dbfs: Float,
    modifier: Modifier = Modifier
) {
    val normalized = ((dbfs + 60f) / 60f).coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = normalized,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "rms_meter"
    )

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SIGNAL LEVEL",
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            )
            Text(
                text = if (dbfs <= -90f) "-∞ dBFS" else "${dbfs.toInt()} dBFS",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (dbfs > -6f) SignalCoral else ElectricCyan
                )
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioSurfaceHigh)
        ) {
            val segments = 24
            val gap = 2.dp.toPx()
            val segWidth = (size.width - gap * (segments - 1)) / segments
            val litCount = (animated * segments).toInt()
            for (i in 0 until segments) {
                val color = when {
                    i >= litCount -> Color(0xFF1F2A3A)
                    i >= segments - 3 -> SignalCoral
                    i >= segments - 7 -> SignalAmber
                    else -> if (i % 2 == 0) SignalEmerald else ElectricCyan
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * (segWidth + gap), 0f),
                    size = Size(segWidth, size.height)
                )
            }
        }
    }
}

@Composable
fun TelemetryGraphCanvas(
    history: List<SyncTelemetryPoint>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0C1118),
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            if (history.size < 2) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Awaiting live telemetry samples",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "No simulated waveforms are shown",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    )
                }
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Horizontal grid lines
                    val rows = 4
                    for (r in 0..rows) {
                        val y = size.height * (r.toFloat() / rows)
                        drawLine(
                            color = Color(0xFF1B2533),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    val maxVal = (history.maxOfOrNull { maxOf(it.rttMs, it.jitterMs) } ?: 20f).coerceAtLeast(10f) * 1.15f
                    val stepX = size.width / (history.size - 1).coerceAtLeast(1)

                    val rttPath = Path()
                    val jitterPath = Path()
                    history.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val rttY = size.height - ((pt.rttMs / maxVal) * size.height).coerceIn(0f, size.height)
                        val jitY = size.height - ((pt.jitterMs / maxVal) * size.height).coerceIn(0f, size.height)
                        if (idx == 0) {
                            rttPath.moveTo(x, rttY)
                            jitterPath.moveTo(x, jitY)
                        } else {
                            rttPath.lineTo(x, rttY)
                            jitterPath.lineTo(x, jitY)
                        }
                    }

                    drawPath(rttPath, color = ElectricCyan, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(jitterPath, color = SignalEmerald, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LegendDot("RTT ms", ElectricCyan)
                    LegendDot("Jitter ms", SignalEmerald)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = color))
    }
}

@Composable
fun LimitationBanner(
    text: String,
    isWarning: Boolean = true,
    modifier: Modifier = Modifier
) {
    val accent = if (isWarning) SignalAmber else ElectricCyan
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isWarning) Icons.Rounded.WarningAmber else Icons.Rounded.Info,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp).padding(top = 1.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    lineHeight = 18.sp
                )
            )
        }
    }
}

@Composable
fun StudioSectionHeader(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.0.sp
            )
        )
        trailing?.invoke()
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    unit: String = "",
    accentColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    StudioCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFontFamily,
                        color = accentColor
                    ),
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SyncAudioLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(34.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r1 = size.minDimension * 0.16f
        val r2 = size.minDimension * 0.31f
        val r3 = size.minDimension * 0.45f
        drawCircle(color = ElectricCyan, radius = r1, center = c)
        drawArc(
            color = ElectricCyan.copy(alpha = 0.85f),
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(c.x - r2, c.y - r2),
            size = Size(r2 * 2, r2 * 2),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = ElectricCyan.copy(alpha = 0.85f),
            startAngle = 125f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(c.x - r2, c.y - r2),
            size = Size(r2 * 2, r2 * 2),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = SignalEmerald.copy(alpha = 0.7f),
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(c.x - r3, c.y - r3),
            size = Size(r3 * 2, r3 * 2),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = SignalEmerald.copy(alpha = 0.7f),
            startAngle = 125f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(c.x - r3, c.y - r3),
            size = Size(r3 * 2, r3 * 2),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
