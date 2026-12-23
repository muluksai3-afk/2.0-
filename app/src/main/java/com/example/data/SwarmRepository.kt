package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SwarmRepository(private val db: FirebaseFirestore) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeAgents(uid: String): Flow<List<AgentProfile>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/agents"
        emitAll(
            userDoc(uid).collection("agents")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AgentProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<AgentProfile> { it.enabled }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWorkflows(uid: String): Flow<List<WorkflowConfig>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/workflows"
        emitAll(
            userDoc(uid).collection("workflows")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WorkflowConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<WorkflowConfig> { it.defaultSelected }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRuns(uid: String): Flow<List<TaskRun>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/runs"
        emitAll(
            userDoc(uid).collection("runs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TaskRun::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSubtasks(uid: String, runId: String): Flow<List<SubtaskItem>> = flow {
        require(uid.isNotBlank() && runId.isNotBlank()) { "UID and runId must not be blank" }
        val path = "users/$uid/runs/$runId/subtasks"
        emitAll(
            userDoc(uid).collection("runs").document(runId).collection("subtasks")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SubtaskItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun seedDefaultsIfEmpty(uid: String): Result<Unit> {
        val agentsCol = userDoc(uid).collection("agents")
        val workflowsCol = userDoc(uid).collection("workflows")
        return try {
            val agentSnap = agentsCol.limit(1).get().await()
            if (agentSnap.isEmpty) {
                StarterCatalog.defaultAgents.forEachIndexed { index, agent ->
                    val docId = "starter_agent_${index + 1}"
                    val payload = agentCreateMap(uid, agent)
                    agentsCol.document(docId).set(payload).await()
                }
            }
            val wfSnap = workflowsCol.limit(1).get().await()
            if (wfSnap.isEmpty) {
                StarterCatalog.defaultWorkflows.forEachIndexed { index, wf ->
                    val docId = "starter_wf_${index + 1}"
                    val payload = workflowCreateMap(uid, wf)
                    workflowsCol.document(docId).set(payload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveAgent(agent: AgentProfile): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("agents")
            val isNew = agent.id.isBlank()
            val docRef = if (isNew) col.document() else col.document(agent.id)
            docPath = docRef.path

            val cleanName = agent.name.trim().take(60)
            val cleanModel = agent.modelLabel.trim().take(80)
            val cleanRole = agent.role.trim().take(80)
            val cleanPrompt = agent.systemPrompt.trim().take(2000)
            require(cleanName.isNotEmpty() && cleanModel.isNotEmpty() && cleanRole.isNotEmpty() && cleanPrompt.isNotEmpty()) {
                "Agent fields must not be blank"
            }

            if (isNew) {
                docRef.set(
                    agentCreateMap(
                        uid,
                        agent.copy(
                            name = cleanName,
                            modelLabel = cleanModel,
                            role = cleanRole,
                            systemPrompt = cleanPrompt
                        )
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "provider" to agent.providerEnum.name,
                        "modelLabel" to cleanModel,
                        "role" to cleanRole,
                        "systemPrompt" to cleanPrompt,
                        "accentColorKey" to AccentColorKey.safeParse(agent.accentColorKey).name,
                        "enabled" to agent.enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAgentEnabled(agentId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/$agentId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("agents").document(agentId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAgentRunMetrics(
        agent: AgentProfile,
        tokensDelta: Long,
        latencyMs: Long,
        succeeded: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/${agent.id}"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("agents").document(agent.id)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val data = snap.data.orEmpty()
            val prevRuns = (data["totalRuns"] as? Number)?.toLong() ?: 0L
            val prevTokens = (data["totalTokens"] as? Number)?.toLong() ?: 0L
            val prevAvgLatency = (data["avgLatencyMs"] as? Number)?.toLong() ?: 0L
            val prevSuccess = (data["successCount"] as? Number)?.toLong() ?: 0L
            val prevFailure = (data["failureCount"] as? Number)?.toLong() ?: 0L
            val newRuns = prevRuns + 1L
            val newAvgLatency = ((prevAvgLatency * prevRuns) + latencyMs.coerceAtLeast(0L)) / newRuns

            docRef.update(
                mapOf(
                    "totalRuns" to newRuns,
                    "totalTokens" to (prevTokens + tokensDelta.coerceAtLeast(0L)),
                    "avgLatencyMs" to newAvgLatency,
                    "successCount" to (prevSuccess + if (succeeded) 1L else 0L),
                    "failureCount" to (prevFailure + if (succeeded) 0L else 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAgent(agentId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/$agentId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("agents").document(agentId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWorkflow(workflow: WorkflowConfig): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workflows"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("workflows")
            val isNew = workflow.id.isBlank()
            val docRef = if (isNew) col.document() else col.document(workflow.id)
            docPath = docRef.path

            val cleanName = workflow.name.trim().take(60)
            val cleanDesc = workflow.description.trim().take(300)
            val cleanStages = workflow.stageNames
                .map { it.trim().take(40) }
                .filter { it.isNotEmpty() }
                .take(8)
                .ifEmpty { listOf("Decompose", "Execute", "Synthesize") }
            val clampedMax = workflow.maxSubtasks.coerceIn(2L, 6L)

            if (isNew) {
                docRef.set(
                    workflowCreateMap(
                        uid,
                        workflow.copy(
                            name = cleanName,
                            description = cleanDesc,
                            stageNames = cleanStages,
                            maxSubtasks = clampedMax
                        )
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "executionMode" to workflow.modeEnum.name,
                        "enableCritiquePass" to workflow.enableCritiquePass,
                        "maxSubtasks" to clampedMax,
                        "synthesisStyle" to workflow.synthesisEnum.name,
                        "stageNames" to cleanStages,
                        "defaultSelected" to workflow.defaultSelected,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDefaultWorkflow(workflowId: String, allWorkflows: List<WorkflowConfig>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workflows/$workflowId"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("workflows")
            val batch = db.batch()
            allWorkflows.forEach { wf ->
                val ref = col.document(wf.id)
                val shouldBeDefault = wf.id == workflowId
                if (wf.defaultSelected != shouldBeDefault) {
                    batch.update(
                        ref,
                        mapOf(
                            "defaultSelected" to shouldBeDefault,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            docPath = col.document(workflowId).path
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkflow(workflowId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workflows/$workflowId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("workflows").document(workflowId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createRun(
        goal: String,
        workflow: WorkflowConfig,
        activeAgentCount: Int
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/runs"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("runs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "goal" to goal.trim().take(2000),
                "workflowId" to workflow.id.ifBlank { "default" }.take(128),
                "workflowName" to workflow.name.trim().ifBlank { "Swarm" }.take(80),
                "executionMode" to workflow.modeEnum.name,
                "status" to RunStatus.PLANNING.name,
                "progressPercent" to 5L,
                "totalTokens" to 0L,
                "totalLatencyMs" to 0L,
                "subtaskCount" to 0L,
                "completedCount" to 0L,
                "activeAgentCount" to activeAgentCount.toLong().coerceIn(0L, 50L),
                "finalOutput" to "",
                "errorMessage" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRun(
        runId: String,
        status: RunStatus? = null,
        progressPercent: Long? = null,
        totalTokens: Long? = null,
        totalLatencyMs: Long? = null,
        subtaskCount: Long? = null,
        completedCount: Long? = null,
        finalOutput: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/runs/$runId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("runs").document(runId)
            docPath = docRef.path
            val map = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            status?.let { map["status"] = it.name }
            progressPercent?.let { map["progressPercent"] = it.coerceIn(0L, 100L) }
            totalTokens?.let { map["totalTokens"] = it.coerceAtLeast(0L) }
            totalLatencyMs?.let { map["totalLatencyMs"] = it.coerceAtLeast(0L) }
            subtaskCount?.let { map["subtaskCount"] = it.coerceIn(0L, 12L) }
            completedCount?.let { map["completedCount"] = it.coerceIn(0L, 12L) }
            finalOutput?.let { map["finalOutput"] = it.take(50000) }
            errorMessage?.let { map["errorMessage"] = it.take(1000) }
            docRef.update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createSubtask(
        runId: String,
        orderIndex: Int,
        title: String,
        instruction: String,
        agent: AgentProfile,
        dependsOnIndex: Int
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/runs/$runId/subtasks"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("runs").document(runId).collection("subtasks").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "runId" to runId,
                "orderIndex" to orderIndex.toLong().coerceIn(0L, 11L),
                "title" to title.trim().ifBlank { "Subtask ${orderIndex + 1}" }.take(120),
                "instruction" to instruction.trim().ifBlank { title }.take(4000),
                "agentId" to agent.id.ifBlank { "agent_$orderIndex" }.take(128),
                "agentName" to agent.name.trim().ifBlank { "Agent" }.take(80),
                "agentProvider" to agent.providerEnum.name,
                "status" to SubtaskStatus.PENDING.name,
                "outputText" to "",
                "latencyMs" to 0L,
                "tokenEstimate" to 0L,
                "dependsOnIndex" to dependsOnIndex.toLong().coerceIn(-1L, 11L),
                "engineUsed" to "",
                "errorMessage" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSubtask(
        runId: String,
        subtaskId: String,
        status: SubtaskStatus? = null,
        outputText: String? = null,
        latencyMs: Long? = null,
        tokenEstimate: Long? = null,
        engineUsed: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/runs/$runId/subtasks/$subtaskId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("runs").document(runId)
                .collection("subtasks").document(subtaskId)
            docPath = docRef.path
            val map = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            status?.let { map["status"] = it.name }
            outputText?.let { map["outputText"] = it.take(30000) }
            latencyMs?.let { map["latencyMs"] = it.coerceAtLeast(0L) }
            tokenEstimate?.let { map["tokenEstimate"] = it.coerceAtLeast(0L) }
            engineUsed?.let { map["engineUsed"] = it.take(80) }
            errorMessage?.let { map["errorMessage"] = it.take(1000) }
            docRef.update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRun(runId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/runs/$runId"
        return try {
            val uid = requireUserId()
            val runRef = userDoc(uid).collection("runs").document(runId)
            docPath = runRef.path
            val subSnap = runRef.collection("subtasks").get().await()
            val batch = db.batch()
            subSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(runRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun agentCreateMap(uid: String, agent: AgentProfile): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to agent.name.trim().take(60),
        "provider" to agent.providerEnum.name,
        "modelLabel" to agent.modelLabel.trim().take(80),
        "role" to agent.role.trim().take(80),
        "systemPrompt" to agent.systemPrompt.trim().take(2000),
        "accentColorKey" to AccentColorKey.safeParse(agent.accentColorKey).name,
        "enabled" to agent.enabled,
        "totalRuns" to 0L,
        "totalTokens" to 0L,
        "avgLatencyMs" to 0L,
        "successCount" to 0L,
        "failureCount" to 0L,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun workflowCreateMap(uid: String, wf: WorkflowConfig): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to wf.name.trim().take(60),
        "description" to wf.description.trim().take(300),
        "executionMode" to wf.modeEnum.name,
        "enableCritiquePass" to wf.enableCritiquePass,
        "maxSubtasks" to wf.maxSubtasks.coerceIn(2L, 6L),
        "synthesisStyle" to wf.synthesisEnum.name,
        "stageNames" to wf.stageNames.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(8)
            .ifEmpty { listOf("Decompose", "Execute", "Synthesize") },
        "defaultSelected" to wf.defaultSelected,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
