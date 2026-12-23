package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiExecutionEngine
import com.example.ai.ProviderKeysStore
import com.example.data.AgentProfile
import com.example.data.AgentProvider
import com.example.data.ExecutionMode
import com.example.data.RunStatus
import com.example.data.SubtaskItem
import com.example.data.SubtaskStatus
import com.example.data.SwarmAnalyticsSummary
import com.example.data.SwarmRepository
import com.example.data.TaskRun
import com.example.data.UiState
import com.example.data.WorkflowConfig
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "SwarmViewModel"

class SwarmViewModel(
    private val userId: String,
    private val repository: SwarmRepository,
    val keysStore: ProviderKeysStore,
    private val aiEngine: AiExecutionEngine
) : ViewModel() {

    val agentsState: StateFlow<UiState<List<AgentProfile>>> = repository.observeAgents(userId)
        .map<List<AgentProfile>, UiState<List<AgentProfile>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load agents."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val workflowsState: StateFlow<UiState<List<WorkflowConfig>>> = repository.observeWorkflows(userId)
        .map<List<WorkflowConfig>, UiState<List<WorkflowConfig>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load workflows."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val runsState: StateFlow<UiState<List<TaskRun>>> = repository.observeRuns(userId)
        .map<List<TaskRun>, UiState<List<TaskRun>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load task runs."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val analyticsState: StateFlow<SwarmAnalyticsSummary> = combine(agentsState, runsState) { agentsUi, runsUi ->
        val agents = (agentsUi as? UiState.Success)?.data.orEmpty()
        val runs = (runsUi as? UiState.Success)?.data.orEmpty()
        val completed = runs.count { it.statusEnum == RunStatus.COMPLETED }
        val failed = runs.count { it.statusEnum == RunStatus.FAILED }
        val finished = completed + failed
        val totalTokens = runs.sumOf { it.totalTokens }
        val avgLatency = runs.filter { it.statusEnum == RunStatus.COMPLETED && it.totalLatencyMs > 0L }
            .map { it.totalLatencyMs }
            .takeIf { it.isNotEmpty() }
            ?.average()?.toLong() ?: 0L
        val trend = runs.filter { it.statusEnum == RunStatus.COMPLETED && it.totalLatencyMs > 0L }
            .take(12)
            .reversed()
            .map { it.totalLatencyMs }
        val byAgent = agents.map { it to it.totalTokens }
            .sortedByDescending { it.second }
        val byProvider = agents.groupBy { it.providerEnum }
            .map { (provider, list) -> provider to list.sumOf { it.totalRuns } }
            .sortedByDescending { it.second }
        SwarmAnalyticsSummary(
            totalRuns = runs.size,
            completedRuns = completed,
            failedRuns = failed,
            totalTokens = totalTokens,
            avgRunLatencyMs = avgLatency,
            successRatePercent = if (finished == 0) 100 else ((completed * 100) / finished).coerceIn(0, 100),
            latencyTrendMs = trend,
            tokensByAgent = byAgent,
            runsByProvider = byProvider
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SwarmAnalyticsSummary())

    val providerKeys: StateFlow<Map<AgentProvider, String>> = keysStore.keys

    private val _selectedRunId = MutableStateFlow<String?>(null)
    val selectedRunId: StateFlow<String?> = _selectedRunId.asStateFlow()

    private val _activeRunId = MutableStateFlow<String?>(null)
    val activeRunId: StateFlow<String?> = _activeRunId.asStateFlow()

    private val _activeSubtasks = MutableStateFlow<List<SubtaskItem>>(emptyList())
    val activeSubtasks: StateFlow<List<SubtaskItem>> = _activeSubtasks.asStateFlow()

    // Ephemeral live streaming deltas merged smoothly on top of persisted subtask records
    private val _streamingOutputs = MutableStateFlow<Map<String, String>>(emptyMap())
    val streamingOutputs: StateFlow<Map<String, String>> = _streamingOutputs.asStateFlow()

    private val _streamingSynthesis = MutableStateFlow("")
    val streamingSynthesis: StateFlow<String> = _streamingSynthesis.asStateFlow()

    private val _activePhaseLabel = MutableStateFlow<String?>(null)
    val activePhaseLabel: StateFlow<String?> = _activePhaseLabel.asStateFlow()

    private val _activeProgress = MutableStateFlow(0)
    val activeProgress: StateFlow<Int> = _activeProgress.asStateFlow()

    private val _selectedWorkflowId = MutableStateFlow<String?>(null)
    val selectedWorkflowId: StateFlow<String?> = _selectedWorkflowId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isOrchestrating = MutableStateFlow(false)
    val isOrchestrating: StateFlow<Boolean> = _isOrchestrating.asStateFlow()

    private var orchestrationJob: Job? = null
    private var subtaskObserverJob: Job? = null

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfEmpty(userId).onFailure { err ->
                _toastMessage.value = "Initial setup warning: ${err.localizedMessage ?: "Check connection"}"
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun selectWorkflow(workflowId: String) {
        _selectedWorkflowId.value = workflowId
    }

    fun openRunDetail(runId: String) {
        _selectedRunId.value = runId
        observeSubtasksForRun(runId)
    }

    fun closeRunDetail() {
        _selectedRunId.value = null
    }

    private fun observeSubtasksForRun(runId: String) {
        subtaskObserverJob?.cancel()
        subtaskObserverJob = viewModelScope.launch {
            repository.observeSubtasks(userId, runId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.e(TAG, "Failed observing subtasks for $runId", fsError ?: error)
                }
                .collect { items ->
                    _activeSubtasks.value = items
                }
        }
    }

    fun setProviderKey(provider: AgentProvider, apiKey: String) {
        keysStore.setKey(provider, apiKey)
        _toastMessage.value = if (apiKey.isBlank()) {
            "Cleared live API key for ${provider.displayName}"
        } else {
            "Live ${provider.displayName} API key active for this session"
        }
    }

    fun saveAgent(agent: AgentProfile) {
        viewModelScope.launch {
            repository.saveAgent(agent)
                .onSuccess {
                    _toastMessage.value = if (agent.id.isBlank()) "Added ${agent.name}" else "Updated ${agent.name}"
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Could not save agent."
                }
        }
    }

    fun toggleAgent(agent: AgentProfile, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleAgentEnabled(agent.id, enabled)
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Could not update agent status."
                }
        }
    }

    fun deleteAgent(agent: AgentProfile) {
        viewModelScope.launch {
            repository.deleteAgent(agent.id)
                .onSuccess { _toastMessage.value = "Removed ${agent.name}" }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not remove agent." }
        }
    }

    fun saveWorkflow(workflow: WorkflowConfig) {
        viewModelScope.launch {
            repository.saveWorkflow(workflow)
                .onSuccess { id ->
                    if (workflow.defaultSelected) {
                        val all = (workflowsState.value as? UiState.Success)?.data.orEmpty()
                        if (all.isNotEmpty()) repository.setDefaultWorkflow(id, all + workflow.copy(id = id))
                    }
                    _toastMessage.value = if (workflow.id.isBlank()) "Created ${workflow.name}" else "Updated ${workflow.name}"
                }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not save workflow." }
        }
    }

    fun setDefaultWorkflow(workflow: WorkflowConfig) {
        val all = (workflowsState.value as? UiState.Success)?.data.orEmpty()
        _selectedWorkflowId.value = workflow.id
        viewModelScope.launch {
            repository.setDefaultWorkflow(workflow.id, all)
                .onSuccess { _toastMessage.value = "Default workflow set to ${workflow.name}" }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not set default workflow." }
        }
    }

    fun deleteWorkflow(workflow: WorkflowConfig) {
        viewModelScope.launch {
            repository.deleteWorkflow(workflow.id)
                .onSuccess {
                    if (_selectedWorkflowId.value == workflow.id) _selectedWorkflowId.value = null
                    _toastMessage.value = "Deleted ${workflow.name}"
                }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not delete workflow." }
        }
    }

    fun deleteRun(runId: String) {
        viewModelScope.launch {
            if (_activeRunId.value == runId) {
                cancelActiveRun()
                _activeRunId.value = null
            }
            if (_selectedRunId.value == runId) {
                _selectedRunId.value = null
            }
            repository.deleteRun(runId)
                .onSuccess { _toastMessage.value = "Run deleted" }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not delete run." }
        }
    }

    fun cancelActiveRun() {
        val runId = _activeRunId.value
        orchestrationJob?.cancel()
        orchestrationJob = null
        _isOrchestrating.value = false
        _activePhaseLabel.value = "Cancelled"
        if (runId != null) {
            viewModelScope.launch {
                repository.updateRun(
                    runId = runId,
                    status = RunStatus.CANCELLED,
                    errorMessage = "Cancelled by user"
                )
            }
        }
    }

    fun launchTask(goalRaw: String, overrideWorkflow: WorkflowConfig? = null) {
        val goal = goalRaw.trim()
        if (goal.isEmpty()) {
            _toastMessage.value = "Enter a task or objective for your agents."
            return
        }
        if (_isOrchestrating.value) {
            _toastMessage.value = "A swarm run is already executing. Wait or cancel it first."
            return
        }
        val activeAgents = ((agentsState.value as? UiState.Success)?.data.orEmpty()).filter { it.enabled }
        if (activeAgents.isEmpty()) {
            _toastMessage.value = "Enable at least one AI agent in the Agents tab first."
            return
        }
        val workflows = (workflowsState.value as? UiState.Success)?.data.orEmpty()
        val workflow = overrideWorkflow
            ?: workflows.firstOrNull { it.id == _selectedWorkflowId.value }
            ?: workflows.firstOrNull { it.defaultSelected }
            ?: workflows.firstOrNull()
            ?: WorkflowConfig(
                id = "fallback_hybrid",
                name = "Hybrid Swarm",
                executionMode = ExecutionMode.HYBRID.name,
                enableCritiquePass = true,
                maxSubtasks = 4L
            )

        orchestrationJob = viewModelScope.launch {
            val runStartMs = System.currentTimeMillis()
            _isOrchestrating.value = true
            _streamingOutputs.value = emptyMap()
            _streamingSynthesis.value = ""
            _activeProgress.value = 5
            _activePhaseLabel.value = "Coordinator decomposing task..."

            val runId = repository.createRun(goal, workflow, activeAgents.size).getOrElse { e ->
                _isOrchestrating.value = false
                _activePhaseLabel.value = null
                _toastMessage.value = e.localizedMessage ?: "Failed to initialize run."
                return@launch
            }
            _activeRunId.value = runId
            observeSubtasksForRun(runId)

            try {
                // Phase 1: Autonomous Task Decomposition & Agent Assignment
                val plans = aiEngine.planDistribution(goal, activeAgents, workflow)
                val agentById = activeAgents.associateBy { it.id }

                data class PersistedSubtask(
                    val index: Int,
                    val subtaskId: String,
                    val agent: AgentProfile,
                    val title: String,
                    val instruction: String,
                    val dependsOnIndex: Int
                )

                val createdSubtasks = mutableListOf<PersistedSubtask>()
                plans.forEachIndexed { idx, plan ->
                    val agent = agentById[plan.assignedAgentId] ?: activeAgents[idx % activeAgents.size]
                    val subId = repository.createSubtask(
                        runId = runId,
                        orderIndex = idx,
                        title = plan.title,
                        instruction = plan.instruction,
                        agent = agent,
                        dependsOnIndex = plan.dependsOnIndex
                    ).getOrThrow()
                    createdSubtasks.add(
                        PersistedSubtask(
                            index = idx,
                            subtaskId = subId,
                            agent = agent,
                            title = plan.title,
                            instruction = plan.instruction,
                            dependsOnIndex = plan.dependsOnIndex
                        )
                    )
                }

                _activeProgress.value = 18
                _activePhaseLabel.value = "Dispatching ${createdSubtasks.size} subtasks..."
                repository.updateRun(
                    runId = runId,
                    status = RunStatus.RUNNING,
                    progressPercent = 18L,
                    subtaskCount = createdSubtasks.size.toLong(),
                    completedCount = 0L
                )

                // Phase 2: Execute Subtasks (Parallel, Sequential, or Hybrid DAG waves)
                val resultsByIndex = ConcurrentHashMap<Int, Pair<String, String>>() // idx -> (agentName, output)
                val progressMutex = Mutex()
                var completedCount = 0
                var totalTokens = 0L

                suspend fun runSingle(task: PersistedSubtask) {
                    val upstreamContext = when (workflow.modeEnum) {
                        ExecutionMode.PARALLEL -> ""
                        ExecutionMode.SEQUENTIAL -> {
                            val prev = resultsByIndex[task.index - 1]
                            if (prev != null) "Previous step (${prev.first}):\n${prev.second}" else ""
                        }
                        ExecutionMode.HYBRID -> {
                            if (task.dependsOnIndex >= 0) {
                                val dep = resultsByIndex[task.dependsOnIndex]
                                if (dep != null) "Prerequisite (${dep.first}):\n${dep.second}" else ""
                            } else ""
                        }
                    }

                    repository.updateSubtask(
                        runId = runId,
                        subtaskId = task.subtaskId,
                        status = SubtaskStatus.RUNNING
                    )

                    try {
                        val result = aiEngine.executeAgentSubtask(
                            goal = goal,
                            subtaskTitle = task.title,
                            instruction = task.instruction,
                            agent = task.agent,
                            upstreamContext = upstreamContext,
                            onPartialOutput = { partial ->
                                _streamingOutputs.update { it + (task.subtaskId to partial) }
                            }
                        )
                        resultsByIndex[task.index] = task.agent.name to result.outputText
                        repository.updateSubtask(
                            runId = runId,
                            subtaskId = task.subtaskId,
                            status = SubtaskStatus.COMPLETED,
                            outputText = result.outputText,
                            latencyMs = result.latencyMs,
                            tokenEstimate = result.tokenEstimate,
                            engineUsed = result.engineUsed
                        )
                        repository.recordAgentRunMetrics(
                            agent = task.agent,
                            tokensDelta = result.tokenEstimate,
                            latencyMs = result.latencyMs,
                            succeeded = true
                        )
                        progressMutex.withLock {
                            completedCount += 1
                            totalTokens += result.tokenEstimate
                            val pct = 18 + ((completedCount * 58) / createdSubtasks.size)
                            _activeProgress.value = pct
                            _activePhaseLabel.value = "${completedCount}/${createdSubtasks.size} agents completed"
                            repository.updateRun(
                                runId = runId,
                                progressPercent = pct.toLong(),
                                completedCount = completedCount.toLong(),
                                totalTokens = totalTokens,
                                totalLatencyMs = (System.currentTimeMillis() - runStartMs).coerceAtLeast(1L)
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Subtask ${task.title} failed", e)
                        val errMsg = e.localizedMessage ?: "Agent execution error"
                        repository.updateSubtask(
                            runId = runId,
                            subtaskId = task.subtaskId,
                            status = SubtaskStatus.FAILED,
                            errorMessage = errMsg
                        )
                        repository.recordAgentRunMetrics(
                            agent = task.agent,
                            tokensDelta = 0L,
                            latencyMs = 0L,
                            succeeded = false
                        )
                        progressMutex.withLock {
                            completedCount += 1
                            val pct = 18 + ((completedCount * 58) / createdSubtasks.size)
                            _activeProgress.value = pct
                            repository.updateRun(
                                runId = runId,
                                progressPercent = pct.toLong(),
                                completedCount = completedCount.toLong()
                            )
                        }
                    }
                }

                when (workflow.modeEnum) {
                    ExecutionMode.PARALLEL -> coroutineScope {
                        createdSubtasks.map { task -> async { runSingle(task) } }.awaitAll()
                    }
                    ExecutionMode.SEQUENTIAL -> {
                        for (task in createdSubtasks) {
                            runSingle(task)
                        }
                    }
                    ExecutionMode.HYBRID -> {
                        val remaining = createdSubtasks.toMutableList()
                        val executed = mutableSetOf<Int>()
                        while (remaining.isNotEmpty()) {
                            val readyWave = remaining.filter { it.dependsOnIndex < 0 || it.dependsOnIndex in executed }
                            val wave = readyWave.ifEmpty { listOf(remaining.first()) }
                            coroutineScope {
                                wave.map { task -> async { runSingle(task) } }.awaitAll()
                            }
                            wave.forEach { executed.add(it.index) }
                            remaining.removeAll(wave.toSet())
                        }
                    }
                }

                val collectedOutputs = createdSubtasks.mapNotNull { resultsByIndex[it.index] }
                if (collectedOutputs.isEmpty()) {
                    throw IllegalStateException("All agents failed to produce outputs for this task.")
                }

                // Phase 3: Optional Critique Gate
                var critiqueNotes = ""
                if (workflow.enableCritiquePass) {
                    _activeProgress.value = 82
                    _activePhaseLabel.value = "Critique gate reviewing outputs..."
                    repository.updateRun(runId = runId, status = RunStatus.REVIEWING, progressPercent = 82L)
                    val reviewer = activeAgents.firstOrNull { it.providerEnum == AgentProvider.ANTHROPIC_CLAUDE }
                        ?: activeAgents.last()
                    critiqueNotes = try {
                        aiEngine.runCritiquePass(goal, collectedOutputs, reviewer)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Critique pass skipped due to error", e)
                        ""
                    }
                }

                // Phase 4: Final Synthesis
                _activeProgress.value = 90
                _activePhaseLabel.value = "Synthesizing final deliverable..."
                repository.updateRun(runId = runId, status = RunStatus.SYNTHESIZING, progressPercent = 90L)
                val finalOutput = aiEngine.synthesizeFinal(
                    goal = goal,
                    agentOutputs = collectedOutputs,
                    critiqueNotes = critiqueNotes,
                    style = workflow.synthesisEnum,
                    onPartialOutput = { partial -> _streamingSynthesis.value = partial }
                )
                val finalTokens = totalTokens + (finalOutput.length / 4L).coerceAtLeast(1L)
                val elapsed = (System.currentTimeMillis() - runStartMs).coerceAtLeast(1L)

                _activeProgress.value = 100
                _activePhaseLabel.value = "Completed"
                repository.updateRun(
                    runId = runId,
                    status = RunStatus.COMPLETED,
                    progressPercent = 100L,
                    totalTokens = finalTokens,
                    totalLatencyMs = elapsed,
                    completedCount = createdSubtasks.size.toLong(),
                    finalOutput = finalOutput
                )
                _toastMessage.value = "Swarm completed in ${formatLatency(elapsed)}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Swarm orchestration failed", e)
                val elapsed = (System.currentTimeMillis() - runStartMs).coerceAtLeast(1L)
                _activePhaseLabel.value = "Failed"
                repository.updateRun(
                    runId = runId,
                    status = RunStatus.FAILED,
                    totalLatencyMs = elapsed,
                    errorMessage = e.localizedMessage ?: "Orchestration failed"
                )
                _toastMessage.value = e.localizedMessage ?: "Orchestration failed."
            } finally {
                _isOrchestrating.value = false
            }
        }
    }

    override fun onCleared() {
        orchestrationJob?.cancel()
        subtaskObserverJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun provideFactory(
            userId: String,
            repository: SwarmRepository,
            keysStore: ProviderKeysStore,
            aiEngine: AiExecutionEngine
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SwarmViewModel(
                    userId = userId,
                    repository = repository,
                    keysStore = keysStore,
                    aiEngine = aiEngine
                )
            }
        }
    }
}

fun formatLatency(ms: Long): String {
    if (ms <= 0L) return "0ms"
    return if (ms < 1000L) "${ms}ms" else String.format("%.1fs", ms / 1000.0)
}

fun formatCompactTokens(tokens: Long): String {
    if (tokens < 1000L) return tokens.toString()
    return String.format("%.1fk", tokens / 1000.0)
}
