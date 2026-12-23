package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.auth.signOut
import com.example.data.UiState
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.RunDetailScreen
import com.example.ui.screens.WorkflowsScreen
import com.example.viewmodel.SwarmViewModel

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD("Swarm", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    AGENTS("Agents", Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_agents"),
    WORKFLOWS("Workflows", Icons.Rounded.AccountTree, Icons.Outlined.AccountTree, "nav_workflows"),
    ANALYTICS("Analytics", Icons.Rounded.Analytics, Icons.Outlined.Analytics, "nav_analytics")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    viewModel: SwarmViewModel,
    userEmail: String?,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val agentsState by viewModel.agentsState.collectAsStateWithLifecycle()
    val workflowsState by viewModel.workflowsState.collectAsStateWithLifecycle()
    val runsState by viewModel.runsState.collectAsStateWithLifecycle()
    val analytics by viewModel.analyticsState.collectAsStateWithLifecycle()
    val selectedRunId by viewModel.selectedRunId.collectAsStateWithLifecycle()
    val activeRunId by viewModel.activeRunId.collectAsStateWithLifecycle()
    val activeSubtasks by viewModel.activeSubtasks.collectAsStateWithLifecycle()
    val streamingOutputs by viewModel.streamingOutputs.collectAsStateWithLifecycle()
    val streamingSynthesis by viewModel.streamingSynthesis.collectAsStateWithLifecycle()
    val activePhaseLabel by viewModel.activePhaseLabel.collectAsStateWithLifecycle()
    val activeProgress by viewModel.activeProgress.collectAsStateWithLifecycle()
    val selectedWorkflowId by viewModel.selectedWorkflowId.collectAsStateWithLifecycle()
    val isOrchestrating by viewModel.isOrchestrating.collectAsStateWithLifecycle()
    val providerKeys by viewModel.providerKeys.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val runs = (runsState as? UiState.Success)?.data.orEmpty()
    val selectedRun = selectedRunId?.let { id -> runs.firstOrNull { it.id == id } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && selectedRun == null) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = "AgentSwarm",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    AppTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (selectedRun == null) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Hub,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "AgentSwarm",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = onToggleTheme,
                                    modifier = Modifier.testTag("theme_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = "Toggle color theme"
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showAccountMenu = true },
                                        modifier = Modifier.testTag("account_menu_button")
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = CircleShape,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = (userEmail?.firstOrNull()?.uppercase() ?: "U"),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showAccountMenu,
                                        onDismissRequest = { showAccountMenu = false }
                                    ) {
                                        if (!userEmail.isNullOrBlank()) {
                                            DropdownMenuItem(
                                                text = { Text(userEmail, style = MaterialTheme.typography.bodySmall) },
                                                onClick = { showAccountMenu = false },
                                                enabled = false
                                            )
                                            HorizontalDivider()
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Sign out") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Logout, contentDescription = null)
                                            },
                                            onClick = {
                                                showAccountMenu = false
                                                viewModel.keysStore.clearAll()
                                                signOut(credentialManager, scope)
                                            },
                                            modifier = Modifier.testTag("sign_out_menu_item")
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!useRail && selectedRun == null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (selectedRun != null) {
                        RunDetailScreen(
                            run = selectedRun,
                            subtasks = activeSubtasks.filter { it.runId == selectedRun.id },
                            streamingOutputs = streamingOutputs,
                            streamingSynthesis = streamingSynthesis,
                            isActiveRun = selectedRun.id == activeRunId,
                            onBack = { viewModel.closeRunDetail() },
                            onCancelRun = { viewModel.cancelActiveRun() },
                            onDeleteRun = { viewModel.deleteRun(selectedRun.id) },
                            onNotify = { msg ->
                                scope.launchNotify(snackbarHostState, msg)
                            }
                        )
                    } else {
                        when (currentTab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                agentsState = agentsState,
                                workflowsState = workflowsState,
                                runsState = runsState,
                                analytics = analytics,
                                selectedWorkflowId = selectedWorkflowId,
                                isOrchestrating = isOrchestrating,
                                activePhaseLabel = activePhaseLabel,
                                activeProgress = activeProgress,
                                activeSubtasks = activeSubtasks.filter { it.runId == activeRunId },
                                streamingOutputs = streamingOutputs,
                                streamingSynthesis = streamingSynthesis,
                                activeRunId = activeRunId,
                                providerKeys = providerKeys,
                                onSelectWorkflow = { viewModel.selectWorkflow(it) },
                                onLaunchTask = { viewModel.launchTask(it) },
                                onCancelRun = { viewModel.cancelActiveRun() },
                                onOpenRunDetail = { viewModel.openRunDetail(it) },
                                onNavigateToAgents = { currentTab = AppTab.AGENTS }
                            )

                            AppTab.AGENTS -> AgentsScreen(
                                agentsState = agentsState,
                                providerKeys = providerKeys,
                                onSaveAgent = { viewModel.saveAgent(it) },
                                onToggleAgent = { agent, enabled -> viewModel.toggleAgent(agent, enabled) },
                                onDeleteAgent = { viewModel.deleteAgent(it) },
                                onSetProviderKey = { provider, key -> viewModel.setProviderKey(provider, key) }
                            )

                            AppTab.WORKFLOWS -> WorkflowsScreen(
                                workflowsState = workflowsState,
                                onSaveWorkflow = { viewModel.saveWorkflow(it) },
                                onSetDefaultWorkflow = { viewModel.setDefaultWorkflow(it) },
                                onDeleteWorkflow = { viewModel.deleteWorkflow(it) }
                            )

                            AppTab.ANALYTICS -> AnalyticsScreen(analytics = analytics)
                        }
                    }
                }
            }
        }
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchNotify(
    snackbarHostState: SnackbarHostState,
    message: String
) {
    launch {
        snackbarHostState.showSnackbar(message)
    }
}
