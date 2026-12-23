package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AgentProfile
import com.example.data.AgentProvider
import com.example.data.RunStatus
import com.example.data.SubtaskItem
import com.example.data.SubtaskStatus
import com.example.data.SwarmAnalyticsSummary
import com.example.data.TaskRun
import com.example.data.UiState
import com.example.data.WorkflowConfig
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiCard
import com.example.ui.components.ProviderBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.providerAccentColor
import com.example.ui.components.runStatusColor
import com.example.ui.components.subtaskStatusColor
import com.example.viewmodel.formatCompactTokens
import com.example.viewmodel.formatLatency

private val quickPromptIdeas = listOf(
    "Design an offline-first habit tracker MVP architecture & launch plan",
    "Compare serverless vs container deployment for a 50k DAU SaaS app",
    "Create a 30-day technical interview study roadmap for mobile devs"
)

@Composable
fun DashboardScreen(
    agentsState: UiState<List<AgentProfile>>,
    workflowsState: UiState<List<WorkflowConfig>>,
    runsState: UiState<List<TaskRun>>,
    analytics: SwarmAnalyticsSummary,
    selectedWorkflowId: String?,
    isOrchestrating: Boolean,
    activePhaseLabel: String?,
    activeProgress: Int,
    activeSubtasks: List<SubtaskItem>,
    streamingOutputs: Map<String, String>,
    streamingSynthesis: String,
    activeRunId: String?,
    providerKeys: Map<AgentProvider, String>,
    onSelectWorkflow: (String) -> Unit,
    onLaunchTask: (String) -> Unit,
    onCancelRun: () -> Unit,
    onOpenRunDetail: (String) -> Unit,
    onNavigateToAgents: () -> Unit
) {
    var goalInput by rememberSaveable { mutableStateOf("") }
    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val activeAgents = agents.filter { it.enabled }
    val workflows = (workflowsState as? UiState.Success)?.data.orEmpty()
    val runs = (runsState as? UiState.Success)?.data.orEmpty()
    val activeRun = runs.firstOrNull { it.id == activeRunId } ?: runs.firstOrNull { !it.statusEnum.isTerminal }

    val effectiveWorkflow = workflows.firstOrNull { it.id == selectedWorkflowId }
        ?: workflows.firstOrNull { it.defaultSelected }
        ?: workflows.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Mission Control Banner
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_swarm_banner_1798013180284),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                label = if (isOrchestrating) "SWARM ACTIVE" else "${activeAgents.size} AGENTS READY",
                                color = if (isOrchestrating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                                pulsing = isOrchestrating
                            )
                        }
                        Text(
                            text = "One task. Multiple minds.",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Autonomous coordinator splits your goal across ChatGPT, Claude, Gemini & custom specialists in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // KPI Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    label = "Active",
                    value = "${activeAgents.size}/${agents.size}",
                    accent = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Rounded.Groups,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Runs",
                    value = analytics.totalRuns.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Bolt,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Tokens",
                    value = formatCompactTokens(analytics.totalTokens),
                    accent = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Rounded.Token,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Avg Time",
                    value = if (analytics.avgRunLatencyMs > 0L) formatLatency(analytics.avgRunLatencyMs) else "—",
                    accent = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Speed,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Task Launch Composer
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Assign Swarm Task",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (activeAgents.isEmpty()) {
                            Text(
                                text = "Add agents",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable(onClick = onNavigateToAgents)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { if (it.length <= 2000) goalInput = it },
                        placeholder = {
                            Text(
                                "Describe a complex goal for your AI squad to break down and solve together...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        trailingIcon = if (goalInput.isNotEmpty()) {
                            {
                                IconButton(onClick = { goalInput = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear prompt")
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_input")
                    )

                    // Quick starter idea pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPromptIdeas.forEach { idea ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(99.dp))
                                    .clickable { goalInput = idea }
                            ) {
                                Text(
                                    text = idea.take(36) + "…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Active agents preview strip
                    if (activeAgents.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            activeAgents.forEach { agent ->
                                ProviderBadge(
                                    provider = agent.providerEnum,
                                    color = agent.accentColor,
                                    hasLiveKey = !providerKeys[agent.providerEnum].isNullOrBlank()
                                )
                            }
                        }
                    }

                    // Workflow selector row
                    if (workflows.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            workflows.forEach { wf ->
                                val isSelected = effectiveWorkflow?.id == wf.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectWorkflow(wf.id) },
                                    label = {
                                        Text(
                                            text = wf.name,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("wf_chip_${wf.name.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                onLaunchTask(goalInput)
                            },
                            enabled = !isOrchestrating && goalInput.isNotBlank() && activeAgents.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("launch_swarm_button")
                        ) {
                            if (isOrchestrating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Running Swarm...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Launch Swarm",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Launch Swarm", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (isOrchestrating) {
                            OutlinedButton(
                                onClick = onCancelRun,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("cancel_swarm_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Cancel run",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Active Run Tracker
        item {
            AnimatedVisibility(visible = isOrchestrating || (activeRun != null && !activeRun.statusEnum.isTerminal)) {
                val runToShow = activeRun
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .clickable(enabled = runToShow != null) {
                            runToShow?.let { onOpenRunDetail(it.id) }
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE EXECUTION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = activePhaseLabel ?: runToShow?.statusEnum?.label ?: "Working...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "$activeProgress%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (activeProgress / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )

                        activeSubtasks.forEach { sub ->
                            val liveText = streamingOutputs[sub.id].takeUnless { it.isNullOrBlank() } ?: sub.outputText
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(providerAccentColor(sub.providerEnum))
                                            )
                                            Text(
                                                text = "${sub.agentName} · ${sub.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        StatusPill(
                                            label = sub.statusEnum.label,
                                            color = subtaskStatusColor(sub.statusEnum),
                                            pulsing = sub.statusEnum == SubtaskStatus.RUNNING
                                        )
                                    }
                                    if (liveText.isNotBlank()) {
                                        Text(
                                            text = liveText.take(180) + if (liveText.length > 180) "…" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (streamingSynthesis.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "SYNTHESIZING OUTPUT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = streamingSynthesis.take(260) + if (streamingSynthesis.length > 260) "…" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Runs Feed Header
        item {
            SectionHeader(
                title = "Recent Swarm Runs",
                subtitle = "Tap any run to inspect distributed subtasks and final output"
            )
        }

        when (runsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Unable to load runs",
                        subtitle = runsState.message
                    )
                }
            }
            is UiState.Success -> {
                if (runs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "No swarm runs yet",
                            subtitle = "Enter a goal above and tap Launch Swarm to watch your agents collaborate in real time."
                        )
                    }
                } else {
                    items(runs, key = { it.id }) { run ->
                        RunHistoryCard(
                            run = run,
                            onClick = { onOpenRunDetail(run.id) }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun RunHistoryCard(
    run: TaskRun,
    onClick: () -> Unit
) {
    val statusColor = runStatusColor(run.statusEnum)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("run_card_${run.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    label = run.statusEnum.label,
                    color = statusColor,
                    pulsing = !run.statusEnum.isTerminal
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = run.workflowName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open run details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = run.goal,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricMini("${run.completedCount}/${run.subtaskCount} subtasks")
                MetricMini("${formatCompactTokens(run.totalTokens)} tok")
                if (run.totalLatencyMs > 0L) {
                    MetricMini(formatLatency(run.totalLatencyMs))
                }
                if (run.statusEnum == RunStatus.COMPLETED) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Completed",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricMini(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
