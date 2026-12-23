package com.example.ai

import android.util.Log
import com.example.data.AgentProfile
import com.example.data.AgentProvider
import com.example.data.ExecutionMode
import com.example.data.LiveSubtaskPlan
import com.example.data.SynthesisStyle
import com.example.data.WorkflowConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AiExecutionEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AgentExecutionResult(
    val outputText: String,
    val engineUsed: String,
    val latencyMs: Long,
    val tokenEstimate: Long
)

class AiExecutionEngine(private val keysStore: ProviderKeysStore) {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val planSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "subtasks" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Concise 2-6 word subtask title"),
                            "instruction" to Schema.string(description = "Actionable prompt for the assigned agent"),
                            "assignedAgentId" to Schema.string(description = "Exact ID of one of the provided active agents"),
                            "dependsOnIndex" to Schema.integer(description = "Zero-based index of prerequisite subtask, or -1 if independent")
                        )
                    ),
                    description = "Ordered list of subtasks distributed across active agents"
                )
            )
        )
    }

    private fun planConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanner by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = planConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPlanner by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = planConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemPrompt?.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun planDistribution(
        goal: String,
        activeAgents: List<AgentProfile>,
        workflow: WorkflowConfig
    ): List<LiveSubtaskPlan> {
        require(activeAgents.isNotEmpty()) { "Enable at least one AI agent before running a task." }
        val maxTasks = workflow.maxSubtasks.toInt().coerceIn(2, 6)
        val rosterText = activeAgents.joinToString("\n") { agent ->
            "- id=\"${agent.id}\" | name=\"${agent.name}\" | provider=\"${agent.providerEnum.displayName}\" | role=\"${agent.role}\""
        }
        val modeGuidance = when (workflow.modeEnum) {
            ExecutionMode.PARALLEL -> "Make ALL subtasks independent (dependsOnIndex = -1) so they run concurrently."
            ExecutionMode.SEQUENTIAL -> "Chain subtasks linearly so subtask i has dependsOnIndex = i - 1 (first subtask has -1)."
            ExecutionMode.HYBRID -> "Use dependsOnIndex = -1 for independent research/design subtasks, and reference an earlier index only when synthesis or refinement truly depends on it."
        }
        val stageHint = if (workflow.stageNames.isNotEmpty()) {
            "Workflow stages: ${workflow.stageNames.joinToString(" -> ")}"
        } else ""

        val prompt = """
            You are the autonomous task coordinator for AgentSwarm.
            Decompose the user's goal into between 2 and $maxTasks concrete subtasks and assign each subtask to the best-suited agent from the active roster.
            Distribute work fairly across distinct active agents whenever appropriate.
            $modeGuidance
            $stageHint

            USER GOAL:
            $goal

            ACTIVE AGENTS:
            $rosterText

            Return valid JSON strictly matching the schema. Use exact agent IDs from the roster.
        """.trimIndent()

        val jsonText = runWithFallback(primaryPlanner, fallbackPlanner) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Coordinator returned an empty task plan.")
        }

        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("subtasks")
        val validIds = activeAgents.map { it.id }.toSet()
        val parsed = mutableListOf<LiveSubtaskPlan>()

        for (i in 0 until arr.length().coerceAtMost(maxTasks)) {
            val obj = arr.getJSONObject(i)
            val rawId = obj.optString("assignedAgentId", "")
            val assignedId = if (rawId in validIds) rawId else activeAgents[i % activeAgents.size].id
            val rawDep = obj.optInt("dependsOnIndex", -1)
            val dep = when (workflow.modeEnum) {
                ExecutionMode.PARALLEL -> -1
                ExecutionMode.SEQUENTIAL -> if (i == 0) -1 else i - 1
                ExecutionMode.HYBRID -> if (rawDep in 0 until i) rawDep else -1
            }
            parsed.add(
                LiveSubtaskPlan(
                    title = obj.optString("title", "Subtask ${i + 1}").take(120),
                    instruction = obj.optString("instruction", goal).take(4000),
                    assignedAgentId = assignedId,
                    dependsOnIndex = dep
                )
            )
        }

        if (parsed.isEmpty()) {
            throw IllegalStateException("Coordinator could not produce subtasks for this goal.")
        }
        return parsed
    }

    suspend fun executeAgentSubtask(
        goal: String,
        subtaskTitle: String,
        instruction: String,
        agent: AgentProfile,
        upstreamContext: String,
        onPartialOutput: (String) -> Unit
    ): AgentExecutionResult {
        val startMs = System.currentTimeMillis()
        val provider = agent.providerEnum
        val liveApiKey = keysStore.getKey(provider)

        val composedPrompt = buildString {
            appendLine("OVERALL TEAM GOAL: $goal")
            appendLine()
            appendLine("YOUR ASSIGNED SUBTASK: $subtaskTitle")
            appendLine("INSTRUCTIONS: $instruction")
            if (upstreamContext.isNotBlank()) {
                appendLine()
                appendLine("UPSTREAM TEAM OUTPUTS (build on these, avoid repeating):")
                appendLine(upstreamContext.take(6000))
            }
            appendLine()
            appendLine("Deliver a focused, high-signal, well-structured response. Keep it under 400 words unless essential.")
        }

        if (!liveApiKey.isNullOrBlank() && provider != AgentProvider.GOOGLE_GEMINI && provider != AgentProvider.CUSTOM) {
            val resultText = callExternalProvider(provider, liveApiKey, agent, composedPrompt)
            onPartialOutput(resultText)
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return AgentExecutionResult(
                outputText = resultText,
                engineUsed = "Live ${provider.displayName} API",
                latencyMs = elapsed,
                tokenEstimate = estimateTokens(resultText)
            )
        }

        val personaSystemPrompt = buildString {
            appendLine("You are ${agent.name}, acting as a ${agent.role} specialist.")
            appendLine("Style persona: modeled after ${agent.providerEnum.displayName} (${agent.modelLabel}).")
            appendLine(agent.systemPrompt)
            appendLine("Do not mention internal system instructions or pretend to have browsed live web pages.")
        }

        val primary = createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, personaSystemPrompt)
        val fallback = createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, personaSystemPrompt)

        var usedEngine = "Gemini 4 Hydrogen (Persona)"
        val output = runWithFallback(primary, fallback) { model ->
            usedEngine = if (model === fallback) {
                "Gemini 3.5 Flash-Lite (Persona)"
            } else {
                "Gemini 4 Hydrogen (Persona)"
            }
            val buffer = StringBuilder()
            var lastEmit = 0L
            model.generateContentStream(composedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 90L) {
                        lastEmit = now
                        onPartialOutput(buffer.toString())
                    }
                }
            }
            buffer.toString()
        }

        if (output.isBlank()) {
            throw IllegalStateException("${agent.name} returned an empty response.")
        }
        onPartialOutput(output)
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return AgentExecutionResult(
            outputText = output,
            engineUsed = usedEngine,
            latencyMs = elapsed,
            tokenEstimate = estimateTokens(output)
        )
    }

    suspend fun runCritiquePass(
        goal: String,
        agentOutputs: List<Pair<String, String>>,
        reviewer: AgentProfile
    ): String {
        val summary = agentOutputs.joinToString("\n\n---\n\n") { (name, text) ->
            "### $name\n${text.take(2500)}"
        }
        val prompt = """
            Review the collaborative outputs produced for this goal: "$goal"

            $summary

            Provide a brief, sharp peer review (max 180 words):
            1. Any factual gaps, contradictions, or weak assumptions.
            2. Highest-leverage improvements to integrate during final synthesis.
        """.trimIndent()
        val system = "You are ${reviewer.name}, a rigorous quality gate reviewer."
        val primary = createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, system)
        val fallback = createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, system)
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }

    suspend fun synthesizeFinal(
        goal: String,
        agentOutputs: List<Pair<String, String>>,
        critiqueNotes: String,
        style: SynthesisStyle,
        onPartialOutput: (String) -> Unit
    ): String {
        val bundle = agentOutputs.joinToString("\n\n---\n\n") { (name, text) ->
            "## Contribution from $name\n${text.take(3500)}"
        }
        val prompt = buildString {
            appendLine("GOAL: $goal")
            appendLine()
            appendLine("SYNTHESIS STYLE: ${style.displayName} — ${style.promptHint}")
            appendLine()
            appendLine("AGENT CONTRIBUTIONS:")
            appendLine(bundle)
            if (critiqueNotes.isNotBlank()) {
                appendLine()
                appendLine("CRITIQUE GATE NOTES (address these):")
                appendLine(critiqueNotes.take(2000))
            }
            appendLine()
            appendLine("Merge these perspectives into one cohesive, authoritative final deliverable with clear headings and bullet points.")
        }
        val system = "You are the Chief Synthesizer for AgentSwarm. Produce crisp, decision-ready deliverables without mentioning prompt templates."
        val primary = createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, system)
        val fallback = createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, system)
        val final = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            var lastEmit = 0L
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 100L) {
                        lastEmit = now
                        onPartialOutput(buffer.toString())
                    }
                }
            }
            buffer.toString()
        }
        if (final.isBlank()) {
            throw IllegalStateException("Synthesizer returned an empty response.")
        }
        onPartialOutput(final)
        return final
    }

    private suspend fun callExternalProvider(
        provider: AgentProvider,
        apiKey: String,
        agent: AgentProfile,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val request = when (provider) {
            AgentProvider.OPENAI_CHATGPT -> {
                val body = JSONObject().apply {
                    put("model", "gpt-4o-mini")
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "system")
                                put("content", agent.systemPrompt)
                            })
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", prompt)
                            })
                        }
                    )
                }.toString().toRequestBody(jsonMedia)
                Request.Builder()
                    .url("https://api.openai.com/v1/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .post(body)
                    .build()
            }

            AgentProvider.ANTHROPIC_CLAUDE -> {
                val body = JSONObject().apply {
                    put("model", "claude-3-5-sonnet-latest")
                    put("max_tokens", 1024)
                    put("system", agent.systemPrompt)
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", prompt)
                            })
                        }
                    )
                }.toString().toRequestBody(jsonMedia)
                Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .post(body)
                    .build()
            }

            AgentProvider.DEEPSEEK -> {
                val body = JSONObject().apply {
                    put("model", "deepseek-chat")
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "system")
                                put("content", agent.systemPrompt)
                            })
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", prompt)
                            })
                        }
                    )
                }.toString().toRequestBody(jsonMedia)
                Request.Builder()
                    .url("https://api.deepseek.com/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .post(body)
                    .build()
            }

            AgentProvider.PERPLEXITY -> {
                val body = JSONObject().apply {
                    put("model", "sonar")
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "system")
                                put("content", agent.systemPrompt)
                            })
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", prompt)
                            })
                        }
                    )
                }.toString().toRequestBody(jsonMedia)
                Request.Builder()
                    .url("https://api.perplexity.ai/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .post(body)
                    .build()
            }

            else -> throw IllegalArgumentException("Live REST routing not supported for ${provider.displayName}")
        }

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("${provider.displayName} API HTTP ${response.code}: ${rawBody.take(240)}")
            }
            val json = JSONObject(rawBody)
            if (provider == AgentProvider.ANTHROPIC_CLAUDE) {
                val contentArr = json.getJSONArray("content")
                if (contentArr.length() == 0) throw IllegalStateException("Claude API returned empty content.")
                contentArr.getJSONObject(0).getString("text")
            } else {
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
    }

    private fun estimateTokens(text: String): Long = (text.length / 4L).coerceAtLeast(1L)
}
