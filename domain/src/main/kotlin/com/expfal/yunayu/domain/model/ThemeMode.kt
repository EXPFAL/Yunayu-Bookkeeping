package com.expfal.yunayu.domain.model

/** 应用内主题：跟随系统 / 浅色 / 深色。 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    companion object {
        fun fromStorage(raw: String?): ThemeMode =
            entries.find { it.name == raw } ?: SYSTEM
    }
}
