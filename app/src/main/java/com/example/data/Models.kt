package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BlueAccent
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.VioletAccent
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgentProvider(val displayName: String, val shortTag: String, val defaultModel: String) {
    OPENAI_CHATGPT("ChatGPT", "GPT", "GPT-4o"),
    ANTHROPIC_CLAUDE("Claude", "CLD", "Claude 3.7 Sonnet"),
    GOOGLE_GEMINI("Gemini", "GEM", "Gemini 4 Hydrogen"),
    DEEPSEEK("DeepSeek", "DSK", "DeepSeek R1"),
    PERPLEXITY("Perplexity", "PPLX", "Sonar Reasoning"),
    CUSTOM("Custom", "CST", "Custom Specialist");

    companion object {
        fun safeParse(raw: String): AgentProvider =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class AccentColorKey(val color: Color, val label: String) {
    CYAN(CyanPrimary, "Cyan"),
    VIOLET(VioletAccent, "Violet"),
    EMERALD(EmeraldAccent, "Emerald"),
    AMBER(AmberAccent, "Amber"),
    CORAL(CoralError, "Coral"),
    BLUE(BlueAccent, "Blue");

    companion object {
        fun safeParse(raw: String): AccentColorKey =
            entries.firstOrNull { it.name == raw } ?: CYAN
    }
}

enum class ExecutionMode(val displayName: String, val description: String) {
    HYBRID("Hybrid DAG", "Parallel where independent, sequential for dependencies"),
    PARALLEL("Parallel Swarm", "All agents run simultaneously for maximum speed"),
    SEQUENTIAL("Sequential Chain", "Each agent builds on the previous agent's output");

    companion object {
        fun safeParse(raw: String): ExecutionMode =
            entries.firstOrNull { it.name == raw } ?: HYBRID
    }
}

enum class SynthesisStyle(val displayName: String, val promptHint: String) {
    EXECUTIVE("Executive Summary", "Deliver a crisp executive brief with key takeaways, risks, and recommendations."),
    TECHNICAL("Technical Spec", "Deliver a structured engineering specification with architecture, interfaces, and tradeoffs."),
    ACTION_PLAN("Action Plan", "Deliver a phased checklist with owners, milestones, success metrics, and immediate next steps."),
    DEEP_RESEARCH("Deep Research", "Deliver a comprehensive synthesis preserving nuances, evidence, comparisons, and open questions.");

    companion object {
        fun safeParse(raw: String): SynthesisStyle =
            entries.firstOrNull { it.name == raw } ?: EXECUTIVE
    }
}

enum class RunStatus(val label: String) {
    PLANNING("Planning"),
    RUNNING("Executing"),
    REVIEWING("Reviewing"),
    SYNTHESIZING("Synthesizing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    companion object {
        fun safeParse(raw: String): RunStatus =
            entries.firstOrNull { it.name == raw } ?: PLANNING
    }
}

enum class SubtaskStatus(val label: String) {
    PENDING("Queued"),
    RUNNING("Running"),
    COMPLETED("Done"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    companion object {
        fun safeParse(raw: String): SubtaskStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class AgentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val provider: String = AgentProvider.GOOGLE_GEMINI.name,
    val modelLabel: String = "",
    val role: String = "",
    val systemPrompt: String = "",
    val accentColorKey: String = AccentColorKey.CYAN.name,
    val enabled: Boolean = true,
    val totalRuns: Long = 0L,
    val totalTokens: Long = 0L,
    val avgLatencyMs: Long = 0L,
    val successCount: Long = 0L,
    val failureCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val providerEnum: AgentProvider get() = AgentProvider.safeParse(provider)
    val accentColor: Color get() = AccentColorKey.safeParse(accentColorKey).color
    val successRatePercent: Int
        get() {
            val total = successCount + failureCount
            return if (total <= 0L) 100 else ((successCount * 100L) / total).toInt().coerceIn(0, 100)
        }
}

@Keep
@IgnoreExtraProperties
data class WorkflowConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val executionMode: String = ExecutionMode.HYBRID.name,
    val enableCritiquePass: Boolean = true,
    val maxSubtasks: Long = 4L,
    val synthesisStyle: String = SynthesisStyle.EXECUTIVE.name,
    val stageNames: List<String> = emptyList(),
    val defaultSelected: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val modeEnum: ExecutionMode get() = ExecutionMode.safeParse(executionMode)
    val synthesisEnum: SynthesisStyle get() = SynthesisStyle.safeParse(synthesisStyle)
}

@Keep
@IgnoreExtraProperties
data class TaskRun(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goal: String = "",
    val workflowId: String = "",
    val workflowName: String = "",
    val executionMode: String = ExecutionMode.HYBRID.name,
    val status: String = RunStatus.PLANNING.name,
    val progressPercent: Long = 0L,
    val totalTokens: Long = 0L,
    val totalLatencyMs: Long = 0L,
    val subtaskCount: Long = 0L,
    val completedCount: Long = 0L,
    val activeAgentCount: Long = 0L,
    val finalOutput: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val modeEnum: ExecutionMode get() = ExecutionMode.safeParse(executionMode)
    val statusEnum: RunStatus get() = RunStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class SubtaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val runId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "",
    val instruction: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val agentProvider: String = AgentProvider.GOOGLE_GEMINI.name,
    val status: String = SubtaskStatus.PENDING.name,
    val outputText: String = "",
    val latencyMs: Long = 0L,
    val tokenEstimate: Long = 0L,
    val dependsOnIndex: Long = -1L,
    val engineUsed: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val providerEnum: AgentProvider get() = AgentProvider.safeParse(agentProvider)
    val statusEnum: SubtaskStatus get() = SubtaskStatus.safeParse(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class LiveSubtaskPlan(
    val title: String,
    val instruction: String,
    val assignedAgentId: String,
    val dependsOnIndex: Int
)

data class SwarmAnalyticsSummary(
    val totalRuns: Int = 0,
    val completedRuns: Int = 0,
    val failedRuns: Int = 0,
    val totalTokens: Long = 0L,
    val avgRunLatencyMs: Long = 0L,
    val successRatePercent: Int = 100,
    val latencyTrendMs: List<Long> = emptyList(),
    val tokensByAgent: List<Pair<AgentProfile, Long>> = emptyList(),
    val runsByProvider: List<Pair<AgentProvider, Long>> = emptyList()
)

object StarterCatalog {
    val defaultAgents = listOf(
        AgentProfile(
            name = "ChatGPT Strategist",
            provider = AgentProvider.OPENAI_CHATGPT.name,
            modelLabel = "GPT-4o",
            role = "Architecture & Strategy",
            systemPrompt = "You are a pragmatic systems strategist and product architect. Break down problems into clear frameworks, concrete trade-offs, and actionable execution steps. Stay concise, structured, and crisp.",
            accentColorKey = AccentColorKey.EMERALD.name,
            enabled = true
        ),
        AgentProfile(
            name = "Claude Analyst",
            provider = AgentProvider.ANTHROPIC_CLAUDE.name,
            modelLabel = "Claude 3.7 Sonnet",
            role = "Deep Reasoning & Critique",
            systemPrompt = "You are a meticulous analytical thinker and editor. Examine edge cases, hidden assumptions, technical accuracy, and risks. Provide balanced, deeply reasoned prose with crystal-clear formatting.",
            accentColorKey = AccentColorKey.AMBER.name,
            enabled = true
        ),
        AgentProfile(
            name = "Gemini Builder",
            provider = AgentProvider.GOOGLE_GEMINI.name,
            modelLabel = "Gemini 4 Hydrogen",
            role = "Rapid Execution & Synthesis",
            systemPrompt = "You are a high-velocity multimodal engineer and synthesizer. Turn abstract requirements into practical specifications, prototypes, structured comparisons, and concrete deliverables.",
            accentColorKey = AccentColorKey.CYAN.name,
            enabled = true
        ),
        AgentProfile(
            name = "DeepSeek Quant",
            provider = AgentProvider.DEEPSEEK.name,
            modelLabel = "DeepSeek R1",
            role = "Logic, Math & Code Verification",
            systemPrompt = "You are a rigorous quantitative and algorithmic specialist. Verify calculations, logical steps, complexity bounds, and implementation details with zero fluff.",
            accentColorKey = AccentColorKey.VIOLET.name,
            enabled = false
        ),
        AgentProfile(
            name = "Perplexity Scout",
            provider = AgentProvider.PERPLEXITY.name,
            modelLabel = "Sonar Reasoning",
            role = "Research & Fact Structuring",
            systemPrompt = "You are an investigative research scout. Surface key domain concepts, market benchmarks, competing approaches, and clearly distinguish established facts from assumptions.",
            accentColorKey = AccentColorKey.BLUE.name,
            enabled = false
        )
    )

    val defaultWorkflows = listOf(
        WorkflowConfig(
            name = "Hybrid Swarm",
            description = "Planner runs independent subtasks in parallel, then chains dependent tasks into a critique and final synthesis.",
            executionMode = ExecutionMode.HYBRID.name,
            enableCritiquePass = true,
            maxSubtasks = 4L,
            synthesisStyle = SynthesisStyle.EXECUTIVE.name,
            stageNames = listOf("Decompose", "Parallel Fan-Out", "Critique Gate", "Synthesize"),
            defaultSelected = true
        ),
        WorkflowConfig(
            name = "Rapid Parallel",
            description = "Dispatches all active agents simultaneously for the fastest multi-perspective answer.",
            executionMode = ExecutionMode.PARALLEL.name,
            enableCritiquePass = false,
            maxSubtasks = 3L,
            synthesisStyle = SynthesisStyle.ACTION_PLAN.name,
            stageNames = listOf("Distribute", "Simultaneous Run", "Merge Output"),
            defaultSelected = false
        ),
        WorkflowConfig(
            name = "Deep Relay",
            description = "Agents pass work sequentially so each specialist refines and builds directly on the prior output.",
            executionMode = ExecutionMode.SEQUENTIAL.name,
            enableCritiquePass = true,
            maxSubtasks = 4L,
            synthesisStyle = SynthesisStyle.TECHNICAL.name,
            stageNames = listOf("Research", "Design", "Critique", "Final Spec"),
            defaultSelected = false
        )
    )
}
