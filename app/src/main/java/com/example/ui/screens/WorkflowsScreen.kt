package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ExecutionMode
import com.example.data.SynthesisStyle
import com.example.data.UiState
import com.example.data.WorkflowConfig
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WorkflowFlowCanvas
import kotlin.math.roundToInt

@Composable
fun WorkflowsScreen(
    workflowsState: UiState<List<WorkflowConfig>>,
    onSaveWorkflow: (WorkflowConfig) -> Unit,
    onSetDefaultWorkflow: (WorkflowConfig) -> Unit,
    onDeleteWorkflow: (WorkflowConfig) -> Unit
) {
    var editing by remember { mutableStateOf<WorkflowConfig?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<WorkflowConfig?>(null) }

    val workflows = (workflowsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Workflow Studio",
                subtitle = "Design custom orchestration pipelines & critique gates",
                trailing = {
                    Button(
                        onClick = {
                            editing = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_workflow_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create workflow", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }

        when (workflowsState) {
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
                        icon = Icons.Rounded.AccountTree,
                        title = "Unable to load workflows",
                        subtitle = workflowsState.message
                    )
                }
            }
            is UiState.Success -> {
                if (workflows.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.AccountTree,
                            title = "No custom workflows yet",
                            subtitle = "Create a Parallel, Sequential, or Hybrid DAG workflow to control how agents collaborate."
                        )
                    }
                } else {
                    items(workflows, key = { it.id }) { wf ->
                        WorkflowCard(
                            workflow = wf,
                            onSetDefault = { onSetDefaultWorkflow(wf) },
                            onEdit = {
                                editing = wf
                                showEditor = true
                            },
                            onDelete = { pendingDelete = wf }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showEditor) {
        WorkflowEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = {
                onSaveWorkflow(it)
                showEditor = false
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("Past runs using this workflow will stay intact, but it will no longer appear in the launcher.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteWorkflow(target)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WorkflowCard(
    workflow: WorkflowConfig,
    onSetDefault: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (workflow.defaultSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(20.dp)
            )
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = workflow.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (workflow.defaultSelected) {
                            StatusPill(
                                label = "DEFAULT",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = "${workflow.modeEnum.displayName} · up to ${workflow.maxSubtasks} subtasks · ${workflow.synthesisEnum.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (workflow.description.isNotBlank()) {
                Text(
                    text = workflow.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Custom Canvas pipeline diagram
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WorkflowFlowCanvas(
                    mode = workflow.modeEnum,
                    includeCritique = workflow.enableCritiquePass,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            // Stage badges
            if (workflow.stageNames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    workflow.stageNames.forEachIndexed { idx, stage ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. $stage",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!workflow.defaultSelected) {
                    OutlinedButton(
                        onClick = onSetDefault,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("set_default_wf_${workflow.id}")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Set default", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Set Default")
                    }
                } else {
                    Text(
                        text = if (workflow.enableCritiquePass) "Critique gate enabled" else "Fast direct merge",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_wf_${workflow.id}")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit workflow", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_wf_${workflow.id}")) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete workflow",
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
private fun WorkflowEditorSheet(
    initial: WorkflowConfig?,
    onDismiss: () -> Unit,
    onSave: (WorkflowConfig) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var mode by remember { mutableStateOf(initial?.modeEnum ?: ExecutionMode.HYBRID) }
    var synthesis by remember { mutableStateOf(initial?.synthesisEnum ?: SynthesisStyle.EXECUTIVE) }
    var critiqueEnabled by remember { mutableStateOf(initial?.enableCritiquePass ?: true) }
    var maxSubtasks by remember { mutableFloatStateOf((initial?.maxSubtasks ?: 4L).toFloat()) }
    val stages = remember {
        mutableStateListOf<String>().apply {
            addAll(initial?.stageNames?.ifEmpty { listOf("Decompose", "Solve", "Synthesize") } ?: listOf("Decompose", "Parallel Run", "Critique", "Synthesize"))
        }
    }
    var newStageDraft by remember { mutableStateOf("") }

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
                text = if (initial == null) "Create Custom Workflow" else "Edit Workflow",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                label = { Text("Workflow Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("workflow_name_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 300) description = it },
                label = { Text("Description") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Execution Topology", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExecutionMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        label = { Text(option.displayName) }
                    )
                }
            }

            WorkflowFlowCanvas(mode = mode, includeCritique = critiqueEnabled)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Peer Critique Gate", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Add a review step before final synthesis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = critiqueEnabled, onCheckedChange = { critiqueEnabled = it })
            }

            Column {
                Text(
                    text = "Max Distributed Subtasks: ${maxSubtasks.roundToInt()}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = maxSubtasks,
                    onValueChange = { maxSubtasks = it },
                    valueRange = 2f..6f,
                    steps = 3
                )
            }

            Text("Final Deliverable Style", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SynthesisStyle.entries.forEach { style ->
                    FilterChip(
                        selected = synthesis == style,
                        onClick = { synthesis = style },
                        label = { Text(style.displayName) }
                    )
                }
            }

            Text("Custom Stages (${stages.size}/8)", style = MaterialTheme.typography.labelLarge)
            stages.forEachIndexed { idx, stage ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${idx + 1}. $stage",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val tmp = stages[idx - 1]
                                        stages[idx - 1] = stages[idx]
                                        stages[idx] = tmp
                                    }
                                },
                                enabled = idx > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move stage up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx < stages.lastIndex) {
                                        val tmp = stages[idx + 1]
                                        stages[idx + 1] = stages[idx]
                                        stages[idx] = tmp
                                    }
                                },
                                enabled = idx < stages.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move stage down", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { if (stages.size > 1) stages.removeAt(idx) },
                                enabled = stages.size > 1
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove stage", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (stages.size < 8) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newStageDraft,
                        onValueChange = { if (it.length <= 40) newStageDraft = it },
                        placeholder = { Text("Add stage name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (newStageDraft.isNotBlank()) {
                                stages.add(newStageDraft.trim())
                                newStageDraft = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Add")
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        (initial ?: WorkflowConfig()).copy(
                            name = name.trim(),
                            description = description.trim(),
                            executionMode = mode.name,
                            enableCritiquePass = critiqueEnabled,
                            maxSubtasks = maxSubtasks.roundToInt().toLong(),
                            synthesisStyle = synthesis.name,
                            stageNames = stages.toList()
                        )
                    )
                },
                enabled = name.isNotBlank() && stages.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_workflow_button")
            ) {
                Text(if (initial == null) "Save Workflow" else "Update Workflow")
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
