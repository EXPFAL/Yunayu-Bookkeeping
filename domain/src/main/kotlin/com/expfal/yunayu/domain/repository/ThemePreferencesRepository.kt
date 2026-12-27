package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/** 应用内主题偏好。 */
interface ThemePreferencesRepository {

    fun observeThemeMode(): Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)
}
