package com.example.quicknote.fakes

import com.example.quicknote.data.preferences.AiPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeAiPreferences(initialUrl: String = "https://example-proxy.workers.dev") : AiPreferences {
    private val _proxyBaseUrl = MutableStateFlow(initialUrl)
    override val proxyBaseUrl: StateFlow<String> = _proxyBaseUrl.asStateFlow()

    override fun setProxyBaseUrl(url: String) {
        _proxyBaseUrl.value = url.trim().trimEnd('/')
    }
}
