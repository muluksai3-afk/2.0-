package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentProvider
import com.example.data.ExecutionMode
import com.example.data.RunStatus
import com.example.data.SubtaskStatus
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BlueAccent
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.VioletAccent

fun providerAccentColor(provider: AgentProvider): Color = when (provider) {
    AgentProvider.OPENAI_CHATGPT -> EmeraldAccent
    AgentProvider.ANTHROPIC_CLAUDE -> AmberAccent
    AgentProvider.GOOGLE_GEMINI -> CyanPrimary
    AgentProvider.DEEPSEEK -> VioletAccent
    AgentProvider.PERPLEXITY -> BlueAccent
    AgentProvider.CUSTOM -> CoralError
}

fun runStatusColor(status: RunStatus): Color = when (status) {
    RunStatus.PLANNING -> VioletAccent
    RunStatus.RUNNING -> AmberAccent
    RunStatus.REVIEWING -> BlueAccent
    RunStatus.SYNTHESIZING -> CyanPrimary
    RunStatus.COMPLETED -> EmeraldAccent
    RunStatus.FAILED -> CoralError
    RunStatus.CANCELLED -> Color(0xFF64748B)
}

fun subtaskStatusColor(status: SubtaskStatus): Color = when (status) {
    SubtaskStatus.PENDING -> Color(0xFF64748B)
    SubtaskStatus.RUNNING -> AmberAccent
    SubtaskStatus.COMPLETED -> EmeraldAccent
    SubtaskStatus.FAILED -> CoralError
    SubtaskStatus.CANCELLED -> Color(0xFF64748B)
}

@Composable
fun ProviderBadge(
    provider: AgentProvider,
    color: Color = providerAccentColor(provider),
    hasLiveKey: Boolean = false
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = if (hasLiveKey) "${provider.shortTag} · LIVE" else provider.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    pulsing: Boolean = false
) {
    val alpha by if (pulsing) {
        val transition = rememberInfiniteTransition(label = "pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
            label = "dotAlpha"
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(99.dp),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(99.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun KpiCard(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun WorkflowFlowCanvas(
    mode: ExecutionMode,
    includeCritique: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val amber = AmberAccent
    val lineColor = MaterialTheme.colorScheme.outline

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(84.dp)
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val nodeW = 36f
        val nodeH = 22f

        fun drawNode(cx: Float, y: Float, color: Color) {
            drawRoundRect(
                color = color.copy(alpha = 0.22f),
                topLeft = Offset(cx - nodeW / 2f, y - nodeH / 2f),
                size = Size(nodeW, nodeH),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - nodeW / 2f, y - nodeH / 2f),
                size = Size(nodeW, nodeH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 2.5f)
            )
        }

        fun drawEdge(from: Offset, to: Offset, color: Color) {
            val midX = (from.x + to.x) / 2f
            val path = Path().apply {
                moveTo(from.x, from.y)
                cubicTo(midX, from.y, midX, to.y, to.x, to.y)
            }
            drawPath(path, color = color.copy(alpha = 0.65f), style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        }

        val startX = w * 0.08f
        val endX = w * 0.92f
        val critiqueX = w * 0.72f

        when (mode) {
            ExecutionMode.PARALLEL -> {
                val midX = if (includeCritique) w * 0.42f else w * 0.50f
                val ys = listOf(h * 0.20f, cy, h * 0.80f)
                ys.forEach { y ->
                    drawEdge(Offset(startX + nodeW / 2f, cy), Offset(midX - nodeW / 2f, y), lineColor)
                    val targetX = if (includeCritique) critiqueX else endX
                    drawEdge(Offset(midX + nodeW / 2f, y), Offset(targetX - nodeW / 2f, cy), lineColor)
                }
                if (includeCritique) {
                    drawEdge(Offset(critiqueX + nodeW / 2f, cy), Offset(endX - nodeW / 2f, cy), amber)
                    drawNode(critiqueX, cy, amber)
                }
                drawNode(startX, cy, primary)
                drawNode(midX, ys[0], tertiary)
                drawNode(midX, ys[1], primary)
                drawNode(midX, ys[2], secondary)
                drawNode(endX, cy, tertiary)
            }

            ExecutionMode.SEQUENTIAL -> {
                val steps = if (includeCritique) 5 else 4
                val xs = List(steps) { i -> startX + (endX - startX) * (i.toFloat() / (steps - 1)) }
                for (i in 0 until xs.size - 1) {
                    drawEdge(Offset(xs[i] + nodeW / 2f, cy), Offset(xs[i + 1] - nodeW / 2f, cy), primary)
                }
                xs.forEachIndexed { idx, x ->
                    val color = when {
                        idx == 0 -> primary
                        idx == xs.lastIndex -> tertiary
                        includeCritique && idx == xs.lastIndex - 1 -> amber
                        idx % 2 == 1 -> secondary
                        else -> primary
                    }
                    drawNode(x, cy, color)
                }
            }

            ExecutionMode.HYBRID -> {
                val col1X = w * 0.30f
                val col2X = w * 0.52f
                val topY = h * 0.26f
                val botY = h * 0.74f

                drawEdge(Offset(startX + nodeW / 2f, cy), Offset(col1X - nodeW / 2f, topY), lineColor)
                drawEdge(Offset(startX + nodeW / 2f, cy), Offset(col1X - nodeW / 2f, botY), lineColor)
                drawEdge(Offset(col1X + nodeW / 2f, topY), Offset(col2X - nodeW / 2f, cy), primary)
                drawEdge(Offset(col1X + nodeW / 2f, botY), Offset(col2X - nodeW / 2f, cy), secondary)

                if (includeCritique) {
                    drawEdge(Offset(col2X + nodeW / 2f, cy), Offset(critiqueX - nodeW / 2f, cy), amber)
                    drawEdge(Offset(critiqueX + nodeW / 2f, cy), Offset(endX - nodeW / 2f, cy), tertiary)
                    drawNode(critiqueX, cy, amber)
                } else {
                    drawEdge(Offset(col2X + nodeW / 2f, cy), Offset(endX - nodeW / 2f, cy), tertiary)
                }
                drawNode(startX, cy, primary)
                drawNode(col1X, topY, tertiary)
                drawNode(col1X, botY, secondary)
                drawNode(col2X, cy, primary)
                drawNode(endX, cy, tertiary)
            }
        }
    }
}

@Composable
fun SpacerTiny() = Spacer(modifier = Modifier.height(4.dp))
