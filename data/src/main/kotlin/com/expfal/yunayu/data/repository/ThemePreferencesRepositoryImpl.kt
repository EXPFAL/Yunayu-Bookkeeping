package com.expfal.yunayu.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expfal.yunayu.domain.model.ThemeMode
import com.expfal.yunayu.domain.repository.ThemePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.themePrefsDataStore by preferencesDataStore(name = "theme_prefs")

@Singleton
class ThemePreferencesRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ThemePreferencesRepository {

    override fun observeThemeMode(): Flow<ThemeMode> =
        context.themePrefsDataStore.data.map { ThemeMode.fromStorage(it[KEY_THEME_MODE]) }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.themePrefsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
