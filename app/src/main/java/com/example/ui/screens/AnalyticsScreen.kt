package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentProfile
import com.example.data.AgentProvider
import com.example.data.SwarmAnalyticsSummary
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiCard
import com.example.ui.components.ProviderBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.providerAccentColor
import com.example.viewmodel.formatCompactTokens
import com.example.viewmodel.formatLatency

@Composable
fun AnalyticsScreen(
    analytics: SwarmAnalyticsSummary
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Live Analytics",
                subtitle = "Real-time token distribution, latency trends & agent reliability"
            )
        }

        // Top KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        label = "Success Rate",
                        value = "${analytics.successRatePercent}%",
                        accent = MaterialTheme.colorScheme.tertiary,
                        icon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        label = "Total Tokens",
                        value = formatCompactTokens(analytics.totalTokens),
                        accent = MaterialTheme.colorScheme.secondary,
                        icon = Icons.Rounded.Token,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        label = "Avg Latency",
                        value = if (analytics.avgRunLatencyMs > 0L) formatLatency(analytics.avgRunLatencyMs) else "—",
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.Speed,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        label = "Total Runs",
                        value = "${analytics.completedRuns}/${analytics.totalRuns}",
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (analytics.totalRuns == 0) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.BarChart,
                    title = "No telemetry yet",
                    subtitle = "Launch your first swarm task on the Dashboard to unlock live latency curves, provider share charts, and agent efficiency stats."
                )
            }
        } else {
            // Latency Trend Sparkline Chart
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Run Latency Trend", style = MaterialTheme.typography.titleMedium)
                            val latest = analytics.latencyTrendMs.lastOrNull() ?: 0L
                            Text(
                                text = "Latest ${formatLatency(latest)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (analytics.latencyTrendMs.size >= 2) {
                            LatencySparklineChart(
                                points = analytics.latencyTrendMs,
                                lineColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            )
                        } else {
                            Text(
                                text = "Complete at least 2 runs to plot the latency trend line.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        }
                    }
                }
            }

            // Provider Workload Donut Chart
            item {
                val activeProviders = analytics.runsByProvider.filter { it.second > 0L }
                if (activeProviders.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("Task Distribution by Provider", style = MaterialTheme.typography.titleMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                ProviderDonutChart(
                                    data = activeProviders,
                                    modifier = Modifier.size(124.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val total = activeProviders.sumOf { it.second }.coerceAtLeast(1L)
                                    activeProviders.forEach { (provider, count) ->
                                        val pct = ((count * 100L) / total).toInt()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(providerAccentColor(provider))
                                                )
                                                Text(
                                                    text = provider.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = "$pct% ($count)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Per-agent Token & Reliability Leaderboard
            item {
                SectionHeader(
                    title = "Agent Performance",
                    subtitle = "Cumulative output tokens, speed & success rate"
                )
            }

            val maxTokens = (analytics.tokensByAgent.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
            items(analytics.tokensByAgent, key = { it.first.id }) { (agent, tokens) ->
                AgentPerformanceRow(
                    agent = agent,
                    tokens = tokens,
                    ratio = tokens.toFloat() / maxTokens.toFloat()
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun LatencySparklineChart(
    points: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val maxVal = (points.maxOrNull() ?: 1L).toFloat().coerceAtLeast(1f)
        val minVal = (points.minOrNull() ?: 0L).toFloat()
        val span = (maxVal - minVal).coerceAtLeast(1f)
        val padX = 12f
        val padY = 16f
        val chartW = size.width - padX * 2f
        val chartH = size.height - padY * 2f

        for (i in 0..2) {
            val y = padY + chartH * (i / 2f)
            drawLine(gridColor, Offset(padX, y), Offset(size.width - padX, y), strokeWidth = 1.5f)
        }

        val coords = points.mapIndexed { idx, value ->
            val x = padX + chartW * (idx.toFloat() / (points.size - 1).coerceAtLeast(1))
            val norm = if (maxVal == minVal) 0.5f else (value - minVal) / span
            val y = padY + chartH * (1f - norm)
            Offset(x, y)
        }

        val linePath = Path().apply {
            coords.forEachIndexed { idx, pt ->
                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
        }

        val areaPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height - padY)
            lineTo(coords.first().x, size.height - padY)
            close()
        }

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                startY = padY,
                endY = size.height - padY
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        coords.forEach { pt ->
            drawCircle(color = lineColor, radius = 6f, center = pt)
        }
    }
}

@Composable
private fun ProviderDonutChart(
    data: List<Pair<AgentProvider, Long>>,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier = modifier) {
        val strokeW = 24f
        val diameter = size.minDimension - strokeW
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val total = data.sumOf { it.second }.toFloat().coerceAtLeast(1f)

        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW)
        )

        var startAngle = -90f
        data.forEach { (provider, count) ->
            val sweep = (count.toFloat() / total) * 360f
            drawArc(
                color = providerAccentColor(provider),
                startAngle = startAngle,
                sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )
            startAngle += sweep
        }
    }
}

@Composable
private fun AgentPerformanceRow(
    agent: AgentProfile,
    tokens: Long,
    ratio: Float
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = agent.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ProviderBadge(agent.providerEnum, agent.accentColor)
                }
                Text(
                    text = "${formatCompactTokens(tokens)} tok",
                    style = MaterialTheme.typography.labelMedium,
                    color = agent.accentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                color = agent.accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${agent.totalRuns} tasks · ${agent.successRatePercent}% reliability",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (agent.avgLatencyMs > 0L) "Avg ${formatLatency(agent.avgLatencyMs)}" else "—",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
