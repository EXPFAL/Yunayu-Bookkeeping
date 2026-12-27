package com.expfal.yunayu.domain.model

/**
 * 在线 NL 解析 API 的运行期配置快照。
 *
 * @property baseUrl OpenAI 兼容服务端点根地址（如 `https://api.deepseek.com`），
 *   请求实际发送至 `{baseUrl}/chat/completions`。
 * @property model 对话补全所用的模型名（如 `deepseek-chat`）。
 * @property apiKey 服务端鉴权密钥，按 [authHeaderMode] 写入请求头。
 * @property authHeaderMode 认证头策略，默认同时发送 Bearer 与 api-key。
 * @property maxCompletionTokens 补全 token 上限，默认 256。
 */
data class NlApiConfig(
    val baseUrl: String,
    val model: String,
    val apiKey: String,
    val authHeaderMode: NlAuthHeaderMode = NlAuthHeaderMode.BOTH,
    val maxCompletionTokens: Int = DEFAULT_MAX_COMPLETION_TOKENS,
) {
    companion object {
        const val DEFAULT_MAX_COMPLETION_TOKENS = 256
        const val MIN_MAX_COMPLETION_TOKENS = 16
        const val MAX_MAX_COMPLETION_TOKENS = 8192

        fun sanitizeMaxCompletionTokens(value: Int): Int =
            value.coerceIn(MIN_MAX_COMPLETION_TOKENS, MAX_MAX_COMPLETION_TOKENS)
    }
}
