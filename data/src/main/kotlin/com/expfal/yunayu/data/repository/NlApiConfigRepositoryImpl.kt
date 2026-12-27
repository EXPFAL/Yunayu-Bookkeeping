package com.expfal.yunayu.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expfal.yunayu.data.crypto.ApiKeyCipher
import com.expfal.yunayu.domain.model.NlApiConfig
import com.expfal.yunayu.domain.model.NlAuthHeaderMode
import com.expfal.yunayu.domain.repository.NlApiConfigRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** 在线 NL 解析 API 配置 DataStore 实例（单例，按名称去重）。 */
private val Context.nlApiConfigDataStore by preferencesDataStore(name = "nl_api_config_prefs")

/** baseUrl 持久化键。 */
internal val NL_API_BASE_URL_KEY = stringPreferencesKey("nl_api_base_url")

/** model 持久化键。 */
internal val NL_API_MODEL_KEY = stringPreferencesKey("nl_api_model")

/** apiKey 持久化键。 */
internal val NL_API_KEY_KEY = stringPreferencesKey("nl_api_key")

/** 认证头策略持久化键。 */
internal val NL_API_AUTH_HEADER_KEY = stringPreferencesKey("nl_api_auth_header")

/** max_completion_tokens 持久化键。 */
internal val NL_API_MAX_TOKENS_KEY = intPreferencesKey("nl_api_max_completion_tokens")

/** 从 [Preferences] 还原 [NlApiConfig]，缺省字段为空串 / 默认策略。apiKey 保持落盘原文。 */
internal fun Preferences.toNlApiConfig(): NlApiConfig = NlApiConfig(
    baseUrl = this[NL_API_BASE_URL_KEY].orEmpty(),
    model = this[NL_API_MODEL_KEY].orEmpty(),
    apiKey = this[NL_API_KEY_KEY].orEmpty(),
    authHeaderMode = NlAuthHeaderMode.fromStorage(this[NL_API_AUTH_HEADER_KEY]),
    maxCompletionTokens = NlApiConfig.sanitizeMaxCompletionTokens(
        this[NL_API_MAX_TOKENS_KEY] ?: NlApiConfig.DEFAULT_MAX_COMPLETION_TOKENS,
    ),
)

/** 把 [NlApiConfig] 整体写入 [MutablePreferences]。apiKey 由调用方决定是否已加密。 */
internal fun MutablePreferences.writeNlApiConfig(config: NlApiConfig) {
    this[NL_API_BASE_URL_KEY] = config.baseUrl
    this[NL_API_MODEL_KEY] = config.model
    this[NL_API_KEY_KEY] = config.apiKey
    this[NL_API_AUTH_HEADER_KEY] = config.authHeaderMode.name
    this[NL_API_MAX_TOKENS_KEY] = NlApiConfig.sanitizeMaxCompletionTokens(config.maxCompletionTokens)
}

/**
 * [NlApiConfigRepository] 的 DataStore Preferences 实现。
 *
 * API Key 经 [ApiKeyCipher] 加密后落盘；启动读取时若发现明文则立刻迁到密文。
 */
@Singleton
class NlApiConfigRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiKeyCipher: ApiKeyCipher,
) : NlApiConfigRepository {

    override suspend fun load(): NlApiConfig {
        var loaded = NlApiConfig("", "", "")
        context.nlApiConfigDataStore.edit { prefs ->
            val stored = prefs.toNlApiConfig()
            val plainKey = decryptOrEmpty(stored.apiKey)
            if (stored.apiKey.isNotEmpty() && !apiKeyCipher.isEncrypted(stored.apiKey)) {
                runCatching { prefs[NL_API_KEY_KEY] = apiKeyCipher.encrypt(plainKey) }
                    .onFailure { Log.e(TAG, "Failed to migrate plaintext API key", it) }
            }
            loaded = stored.copy(apiKey = plainKey)
        }
        return loaded
    }

    override suspend fun save(config: NlApiConfig) {
        val encrypted = config.copy(
            apiKey = apiKeyCipher.encrypt(config.apiKey),
            maxCompletionTokens = NlApiConfig.sanitizeMaxCompletionTokens(config.maxCompletionTokens),
        )
        context.nlApiConfigDataStore.edit { it.writeNlApiConfig(encrypted) }
    }

    private fun decryptOrEmpty(stored: String): String =
        runCatching { apiKeyCipher.decrypt(stored) }
            .onFailure { Log.e(TAG, "Failed to decrypt API key", it) }
            .getOrDefault("")

    private companion object {
        const val TAG = "NlApiConfigRepo"
    }
}
