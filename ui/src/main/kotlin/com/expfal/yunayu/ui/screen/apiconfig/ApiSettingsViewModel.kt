package com.expfal.yunayu.ui.screen.apiconfig

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.NlApiConfig
import com.expfal.yunayu.domain.model.NlAuthHeaderMode
import com.expfal.yunayu.domain.nl.NLTransactionParser
import com.expfal.yunayu.domain.repository.NlApiConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** API 管理屏 UI 状态快照。 */
data class ApiSettingsUiState(
    val baseUrlText: String = "",
    val modelText: String = "",
    val apiKeyText: String = "",
    val authHeaderMode: NlAuthHeaderMode = NlAuthHeaderMode.BOTH,
    val maxCompletionTokensText: String = NlApiConfig.DEFAULT_MAX_COMPLETION_TOKENS.toString(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val testState: TestConnectionState = TestConnectionState.Idle,
)

/** 连接测试状态机：空闲 / 测试中 / 成功 / 失败（携带可读文案）。 */
sealed interface TestConnectionState {

    /** 尚未发起或输入已变更导致结果失效。 */
    data object Idle : TestConnectionState

    /** 测试进行中。 */
    data object Testing : TestConnectionState

    /** 测试成功（引擎返回非空输出）。 */
    data object Success : TestConnectionState

    /** 测试失败，[message] 为面向用户的可读文案。 */
    data class Failed(val message: String) : TestConnectionState
}

/**
 * 「API 管理」ViewModel：加载/保存在线 NL 解析 API 配置，并驱动连接测试。
 *
 * 连接测试用当前输入直调 parser，不落盘；成功后仍需用户点保存。
 */
@HiltViewModel
class ApiSettingsViewModel @Inject constructor(
    private val nlApiConfigRepository: NlApiConfigRepository,
    private val nlTransactionParser: NLTransactionParser,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ApiSettingsUiState())
    val uiState: StateFlow<ApiSettingsUiState> = _uiState.asStateFlow()

    /** 在飞的连接测试协程，字段编辑时取消以避免陈旧结果覆盖。 */
    private var testJob: Job? = null

    init {
        loadConfig()
    }

    fun onBaseUrlChange(value: String) {
        onFieldChanged { copy(baseUrlText = value) }
    }

    fun onModelChange(value: String) {
        onFieldChanged { copy(modelText = value) }
    }

    fun onApiKeyChange(value: String) {
        onFieldChanged { copy(apiKeyText = value) }
    }

    fun onAuthHeaderModeChange(mode: NlAuthHeaderMode) {
        onFieldChanged { copy(authHeaderMode = mode) }
    }

    fun onMaxCompletionTokensChange(value: String) {
        onFieldChanged { copy(maxCompletionTokensText = value.filter { it.isDigit() }.take(4)) }
    }

    /** 持久化当前输入；成功后若字段未再变更则置保存成功提示，失败静默复位。 */
    fun save() {
        if (_uiState.value.saving) return
        val config = currentConfig()
        _uiState.update { it.copy(saving = true, saved = false) }
        viewModelScope.launch {
            runCatching { nlApiConfigRepository.save(config) }
                .onSuccess { _uiState.update { state -> state.copy(saving = false, saved = configOf(state) == config) } }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to save API config", throwable)
                    _uiState.update { it.copy(saving = false, saved = false) }
                }
        }
    }

    /** 用当前输入直调 parser，不改已保存配置。 */
    fun testConnection() {
        if (_uiState.value.testState == TestConnectionState.Testing) return
        val config = currentConfig()
        _uiState.update { it.copy(testState = TestConnectionState.Testing, saved = false) }
        testJob = viewModelScope.launch {
            val output = try {
                nlTransactionParser.generate(TEST_SYSTEM_INSTRUCTION, TEST_USER_TEXT, config)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Connection test failed", e)
                writeTestResultIfStillTesting(TestConnectionState.Failed(TEST_FAILED_MESSAGE))
                return@launch
            }

            if (output != null) {
                writeTestResultIfStillTesting(TestConnectionState.Success)
            } else {
                writeTestResultIfStillTesting(TestConnectionState.Failed(TEST_FAILED_MESSAGE))
            }
        }
    }

    private fun loadConfig() {
        viewModelScope.launch {
            runCatching { nlApiConfigRepository.load() }
                .onSuccess { config ->
                    _uiState.update {
                        it.copy(
                            baseUrlText = config.baseUrl,
                            modelText = config.model,
                            apiKeyText = config.apiKey,
                            authHeaderMode = config.authHeaderMode,
                            maxCompletionTokensText = config.maxCompletionTokens.toString(),
                            loading = false,
                        )
                    }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to load API config", throwable)
                    _uiState.update { it.copy(loading = false) }
                }
        }
    }

    private fun onFieldChanged(transform: ApiSettingsUiState.() -> ApiSettingsUiState) {
        testJob?.cancel()
        testJob = null
        _uiState.update {
            it.transform().copy(saved = false, testState = TestConnectionState.Idle)
        }
    }

    private fun writeTestResultIfStillTesting(testState: TestConnectionState) {
        _uiState.update {
            if (it.testState == TestConnectionState.Testing) {
                it.copy(testState = testState)
            } else {
                it
            }
        }
    }

    private fun configOf(state: ApiSettingsUiState): NlApiConfig = NlApiConfig(
        baseUrl = state.baseUrlText,
        model = state.modelText,
        apiKey = state.apiKeyText,
        authHeaderMode = state.authHeaderMode,
        maxCompletionTokens = NlApiConfig.sanitizeMaxCompletionTokens(
            state.maxCompletionTokensText.toIntOrNull() ?: NlApiConfig.DEFAULT_MAX_COMPLETION_TOKENS,
        ),
    )

    private fun currentConfig(): NlApiConfig = configOf(_uiState.value)

    private companion object {
        const val TAG = "ApiSettingsViewModel"
        const val TEST_SYSTEM_INSTRUCTION = "Reply with a single word: ok"
        const val TEST_USER_TEXT = "ping"
        const val TEST_FAILED_MESSAGE = "密钥/端点未配置或网络异常"
    }
}
