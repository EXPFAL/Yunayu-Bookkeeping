package com.expfal.yunayu.data.repository

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.QuickAddTemplateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.quickAddTemplateDataStore by preferencesDataStore(name = "quick_add_templates")

private val KEY_TEMPLATES = stringPreferencesKey("templates_json")
private val KEY_NEXT_ID = longPreferencesKey("next_id")

internal fun Preferences.readQuickAddTemplates(): List<QuickAddTemplate> =
    decodeQuickAddTemplates(this[KEY_TEMPLATES].orEmpty())

internal fun MutablePreferences.upsertQuickAddTemplate(template: QuickAddTemplate): Long {
    val current = decodeQuickAddTemplates(this[KEY_TEMPLATES].orEmpty()).toMutableList()
    val id = if (template.id == 0L) {
        val next = this[KEY_NEXT_ID] ?: 1L
        this[KEY_NEXT_ID] = next + 1
        next
    } else {
        template.id
    }
    val saved = template.copy(id = id)
    val index = current.indexOfFirst { it.id == id }
    if (index >= 0) current[index] = saved else current += saved
    this[KEY_TEMPLATES] = encodeQuickAddTemplates(current)
    return id
}

internal fun MutablePreferences.deleteQuickAddTemplate(id: Long) {
    val remaining = decodeQuickAddTemplates(this[KEY_TEMPLATES].orEmpty()).filterNot { it.id == id }
    this[KEY_TEMPLATES] = encodeQuickAddTemplates(remaining)
}

internal fun MutablePreferences.replaceAllQuickAddTemplates(templates: List<QuickAddTemplate>) {
    this[KEY_TEMPLATES] = encodeQuickAddTemplates(templates)
    val nextId = (templates.maxOfOrNull { it.id } ?: 0L) + 1L
    this[KEY_NEXT_ID] = nextId
}

internal fun encodeQuickAddTemplates(templates: List<QuickAddTemplate>): String {
    val array = JSONArray()
    templates.forEach { template ->
        array.put(
            JSONObject()
                .put("id", template.id)
                .put("name", template.name)
                .put("amountCents", template.amountCents)
                .put("type", template.type.name)
                .put("tagId", template.tagId ?: JSONObject.NULL)
                .put("accountId", template.accountId ?: JSONObject.NULL)
                .put("note", template.note),
        )
    }
    return array.toString()
}

internal fun decodeQuickAddTemplates(raw: String): List<QuickAddTemplate> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val type = runCatching { TransactionType.valueOf(obj.getString("type")) }.getOrNull()
                    ?: continue
                add(
                    QuickAddTemplate(
                        id = obj.getLong("id"),
                        name = obj.getString("name"),
                        amountCents = obj.getLong("amountCents"),
                        type = type,
                        tagId = obj.optLongOrNull("tagId"),
                        accountId = obj.optLongOrNull("accountId"),
                        note = obj.optString("note"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else getLong(key)

@Singleton
class QuickAddTemplateRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : QuickAddTemplateRepository {

    override fun observeAll(): Flow<List<QuickAddTemplate>> =
        context.quickAddTemplateDataStore.data.map { prefs -> prefs.readQuickAddTemplates() }

    override suspend fun upsert(template: QuickAddTemplate): Long {
        var assignedId = template.id
        context.quickAddTemplateDataStore.edit { prefs ->
            assignedId = prefs.upsertQuickAddTemplate(template)
        }
        return assignedId
    }

    override suspend fun delete(id: Long) {
        context.quickAddTemplateDataStore.edit { prefs ->
            prefs.deleteQuickAddTemplate(id)
        }
    }

    override suspend fun replaceAll(templates: List<QuickAddTemplate>) {
        context.quickAddTemplateDataStore.edit { prefs ->
            prefs.replaceAllQuickAddTemplates(templates)
        }
    }
}
