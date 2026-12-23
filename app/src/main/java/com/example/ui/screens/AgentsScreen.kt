package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccentColorKey
import com.example.data.AgentProfile
import com.example.data.AgentProvider
import com.example.data.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProviderBadge
import com.example.ui.components.SectionHeader
import com.example.viewmodel.formatCompactTokens
import com.example.viewmodel.formatLatency

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentsScreen(
    agentsState: UiState<List<AgentProfile>>,
    providerKeys: Map<AgentProvider, String>,
    onSaveAgent: (AgentProfile) -> Unit,
    onToggleAgent: (AgentProfile, Boolean) -> Unit,
    onDeleteAgent: (AgentProfile) -> Unit,
    onSetProviderKey: (AgentProvider, String) -> Unit
) {
    var selectedProviderFilter by remember { mutableStateOf<AgentProvider?>(null) }
    var editingAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var showKeysSheet by remember { mutableStateOf(false) }
    var agentToDelete by remember { mutableStateOf<AgentProfile?>(null) }

    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val filtered = if (selectedProviderFilter == null) agents else agents.filter { it.providerEnum == selectedProviderFilter }
    val activeCount = agents.count { it.enabled }
    val liveKeyCount = providerKeys.count { it.value.isNotBlank() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Agent Squad",
                subtitle = "$activeCount active · Add, pause, or customize ChatGPT, Claude & Gemini specialists",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showKeysSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("open_api_keys_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = "API Keys", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (liveKeyCount > 0) "Keys ($liveKeyCount)" else "Keys")
                        }
                        Button(
                            onClick = {
                                editingAgent = null
                                showEditorSheet = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_agent_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add agent", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            )
        }

        // Transparent routing banner
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            ) {
                Text(
                    text = if (liveKeyCount > 0) {
                        "$liveKeyCount provider(s) connected to live external REST APIs for this session. Others run via Gemini persona engine."
                    } else {
                        "All agents run live through Firebase AI Logic (Gemini Engine) using tailored personas. Tap Keys to optionally connect your own ChatGPT, Claude, DeepSeek, or Perplexity API keys."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Provider filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedProviderFilter == null,
                    onClick = { selectedProviderFilter = null },
                    label = { Text("All (${agents.size})") }
                )
                AgentProvider.entries.forEach { provider ->
                    val count = agents.count { it.providerEnum == provider }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedProviderFilter == provider,
                            onClick = {
                                selectedProviderFilter = if (selectedProviderFilter == provider) null else provider
                            },
                            label = { Text("${provider.displayName} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }
        }

        when (agentsState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = "Couldn't load agents",
                        subtitle = agentsState.message
                    )
                }
            }
            is UiState.Success -> {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Groups,
                            title = "No agents in this filter",
                            subtitle = "Tap Add to recruit a new AI specialist to your swarm."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { agent ->
                        AgentRosterCard(
                            agent = agent,
                            hasLiveKey = !providerKeys[agent.providerEnum].isNullOrBlank(),
                            onToggle = { enabled -> onToggleAgent(agent, enabled) },
                            onEdit = {
                                editingAgent = agent
                                showEditorSheet = true
                            },
                            onDelete = { agentToDelete = agent }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showEditorSheet) {
        AgentEditorSheet(
            initial = editingAgent,
            onDismiss = { showEditorSheet = false },
            onSave = { updated ->
                onSaveAgent(updated)
                showEditorSheet = false
            }
        )
    }

    if (showKeysSheet) {
        ProviderKeysSheet(
            currentKeys = providerKeys,
            onDismiss = { showKeysSheet = false },
            onSaveKey = onSetProviderKey
        )
    }

    agentToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { agentToDelete = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("This agent will be removed from your squad and excluded from future task runs.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAgent(target)
                        agentToDelete = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { agentToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AgentRosterCard(
    agent: AgentProfile,
    hasLiveKey: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (agent.enabled) agent.accentColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(agent.accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = agent.providerEnum.shortTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = agent.accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = agent.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${agent.modelLabel} · ${agent.role}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = agent.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("toggle_agent_${agent.id}")
                )
            }

            Text(
                text = agent.systemPrompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderBadge(agent.providerEnum, agent.accentColor, hasLiveKey)
                    Text(
                        text = "${agent.totalRuns} runs · ${formatCompactTokens(agent.totalTokens)} tok",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (agent.avgLatencyMs > 0L) {
                        Text(
                            text = formatLatency(agent.avgLatencyMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_agent_${agent.id}")) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit agent",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_agent_${agent.id}")) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove agent",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentEditorSheet(
    initial: AgentProfile?,
    onDismiss: () -> Unit,
    onSave: (AgentProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var provider by remember { mutableStateOf(initial?.providerEnum ?: AgentProvider.OPENAI_CHATGPT) }
    var modelLabel by remember { mutableStateOf(initial?.modelLabel ?: AgentProvider.OPENAI_CHATGPT.defaultModel) }
    var role by remember { mutableStateOf(initial?.role ?: "") }
    var systemPrompt by remember { mutableStateOf(initial?.systemPrompt ?: "") }
    var colorKey by remember { mutableStateOf(AccentColorKey.safeParse(initial?.accentColorKey ?: AccentColorKey.EMERALD.name)) }

    val canSave = name.isNotBlank() && modelLabel.isNotBlank() && role.isNotBlank() && systemPrompt.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "Recruit New Agent" else "Edit Agent",
                style = MaterialTheme.typography.headlineSmall
            )

            Text("Provider Preset", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentProvider.entries.forEach { preset ->
                    FilterChip(
                        selected = provider == preset,
                        onClick = {
                            provider = preset
                            if (initial == null) modelLabel = preset.defaultModel
                        },
                        label = { Text(preset.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                label = { Text("Agent Name") },
                placeholder = { Text("e.g., ChatGPT Product Lead") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agent_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = modelLabel,
                    onValueChange = { if (it.length <= 80) modelLabel = it },
                    label = { Text("Model Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { if (it.length <= 80) role = it },
                    label = { Text("Specialist Role") },
                    placeholder = { Text("Architecture") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { if (it.length <= 2000) systemPrompt = it },
                label = { Text("System Persona / Instructions") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("agent_prompt_input")
            )

            Text("Accent Badge Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentColorKey.entries.forEach { option ->
                    val selected = colorKey == option
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { colorKey = option },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 34.dp else 26.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else option.color,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    onSave(
                        (initial ?: AgentProfile()).copy(
                            name = name.trim(),
                            provider = provider.name,
                            modelLabel = modelLabel.trim(),
                            role = role.trim(),
                            systemPrompt = systemPrompt.trim(),
                            accentColorKey = colorKey.name,
                            enabled = initial?.enabled ?: true
                        )
                    )
                },
                enabled = canSave,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_agent_button")
            ) {
                Text(if (initial == null) "Add to Squad" else "Save Changes")
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderKeysSheet(
    currentKeys: Map<AgentProvider, String>,
    onDismiss: () -> Unit,
    onSaveKey: (AgentProvider, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val externalProviders = listOf(
        AgentProvider.OPENAI_CHATGPT,
        AgentProvider.ANTHROPIC_CLAUDE,
        AgentProvider.DEEPSEEK,
        AgentProvider.PERPLEXITY
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Live External API Connectors", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Keys are held in memory for this session only and never written to disk or cloud. Gemini runs automatically with no API key required.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            externalProviders.forEach { provider ->
                var draft by remember(provider) { mutableStateOf(currentKeys[provider].orEmpty()) }
                val active = !currentKeys[provider].isNullOrBlank()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${provider.displayName} API Key",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (active) {
                            Text(
                                text = "Connected",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("Optional bearer key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSaveKey(provider, draft) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("Set")
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Done")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
