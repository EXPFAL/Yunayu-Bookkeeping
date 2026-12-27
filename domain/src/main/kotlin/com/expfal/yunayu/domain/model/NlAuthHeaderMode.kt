package com.expfal.yunayu.domain.model

/** 在线 API 认证头策略。 */
enum class NlAuthHeaderMode {
    /** 仅 `Authorization: Bearer`。 */
    BEARER,

    /** 仅 `api-key`。 */
    API_KEY,

    /** 同时发送两种头，兼容不同提供商。 */
    BOTH,
    ;

    companion object {
        fun fromStorage(raw: String?): NlAuthHeaderMode =
            entries.find { it.name == raw } ?: BOTH
    }
}
