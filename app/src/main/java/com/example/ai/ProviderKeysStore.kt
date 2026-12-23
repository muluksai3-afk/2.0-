package com.example.ai

import com.example.data.AgentProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Session-only in-memory store for optional user-provided external LLM API keys.
 * Keys are never hardcoded, written to disk, or logged.
 * When no key is supplied for a provider, AgentSwarm transparently routes that
 * agent's persona through Firebase AI Logic (Gemini).
 */
class ProviderKeysStore {
    private val _keys = MutableStateFlow<Map<AgentProvider, String>>(emptyMap())
    val keys: StateFlow<Map<AgentProvider, String>> = _keys.asStateFlow()

    fun setKey(provider: AgentProvider, key: String) {
        val trimmed = key.trim()
        _keys.update { current ->
            if (trimmed.isEmpty()) current - provider else current + (provider to trimmed)
        }
    }

    fun getKey(provider: AgentProvider): String? = _keys.value[provider]?.takeIf { it.isNotBlank() }

    fun hasLiveKey(provider: AgentProvider): Boolean = !getKey(provider).isNullOrBlank()

    fun clearAll() {
        _keys.value = emptyMap()
    }
}
