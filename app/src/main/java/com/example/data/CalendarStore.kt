package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tools.CalendarRulesEngine
import com.example.tools.SpecialDaysRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.calendarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sr_wakepact_calendar",
)

data class CalendarUiData(
    val rules: SpecialDaysRules = SpecialDaysRules(),
    val notesByDate: Map<String, List<String>> = emptyMap(),
)

class CalendarStore(private val context: Context) {

    private object Keys {
        val USER_NOTES_JSON = stringPreferencesKey("calendar_user_notes_json")
        val IMPORTED_RULES_JSON = stringPreferencesKey("calendar_imported_rules_json")
    }

    private val baseRules: SpecialDaysRules by lazy {
        runCatching {
            val raw = context.assets.open("specialDaysRules.json")
                .bufferedReader()
                .use { it.readText() }
            CalendarRulesEngine.parseRulesJson(raw).getOrDefault(SpecialDaysRules())
        }.getOrDefault(SpecialDaysRules())
    }

    val calendarDataFlow: Flow<CalendarUiData> = context.calendarDataStore.data.map { prefs ->
        val importedRaw = prefs[Keys.IMPORTED_RULES_JSON]
        val mergedRules = if (!importedRaw.isNullOrBlank()) {
            CalendarRulesEngine.parseRulesJson(importedRaw)
                .map { imported -> CalendarRulesEngine.mergeRules(baseRules, imported) }
                .getOrDefault(baseRules)
        } else {
            baseRules
        }
        val notes = decodeNotes(prefs[Keys.USER_NOTES_JSON])
        CalendarUiData(rules = mergedRules, notesByDate = notes)
    }

    suspend fun getSnapshot(): CalendarUiData = calendarDataFlow.first()

    suspend fun addNote(dateKey: String, noteText: String) {
        val trimmed = noteText.trim()
        if (trimmed.isEmpty() || !CalendarRulesEngine.isValidDateKey(dateKey)) return
        context.calendarDataStore.edit { prefs ->
            val current = decodeNotes(prefs[Keys.USER_NOTES_JSON]).toMutableMap()
            val list = current[dateKey].orEmpty().toMutableList()
            list.add(trimmed)
            current[dateKey] = list
            prefs[Keys.USER_NOTES_JSON] = encodeNotes(current)
        }
    }

    suspend fun deleteNote(dateKey: String, index: Int) {
        context.calendarDataStore.edit { prefs ->
            val current = decodeNotes(prefs[Keys.USER_NOTES_JSON]).toMutableMap()
            val list = current[dateKey].orEmpty().toMutableList()
            if (index in list.indices) {
                list.removeAt(index)
                if (list.isEmpty()) current.remove(dateKey) else current[dateKey] = list
                prefs[Keys.USER_NOTES_JSON] = encodeNotes(current)
            }
        }
    }

    suspend fun importJson(rawJson: String): Result<String> {
        val parsedRulesResult = CalendarRulesEngine.parseRulesJson(rawJson)
        val importedNotes = CalendarRulesEngine.parseImportedNotes(rawJson)
        if (parsedRulesResult.isFailure && importedNotes.isEmpty()) {
            return Result.failure(
                parsedRulesResult.exceptionOrNull()
                    ?: IllegalArgumentException("Invalid JSON format")
            )
        }

        val importedYears = mutableSetOf<Int>()
        context.calendarDataStore.edit { prefs ->
            if (parsedRulesResult.isSuccess) {
                val newRules = parsedRulesResult.getOrThrow()
                importedYears.addAll(newRules.byYear.keys)
                val existingImported = prefs[Keys.IMPORTED_RULES_JSON]
                    ?.takeIf { it.isNotBlank() }
                    ?.let { CalendarRulesEngine.parseRulesJson(it).getOrNull() }
                val combined = if (existingImported != null) {
                    CalendarRulesEngine.mergeRules(existingImported, newRules)
                } else {
                    newRules
                }
                prefs[Keys.IMPORTED_RULES_JSON] = CalendarRulesEngine.toExportJson(combined, emptyMap())
            }
            if (importedNotes.isNotEmpty()) {
                val currentNotes = decodeNotes(prefs[Keys.USER_NOTES_JSON]).toMutableMap()
                importedNotes.forEach { (dateKey, list) ->
                    val existing = currentNotes[dateKey].orEmpty()
                    currentNotes[dateKey] = (existing + list).distinct()
                }
                prefs[Keys.USER_NOTES_JSON] = encodeNotes(currentNotes)
            }
        }

        val summaryParts = buildList {
            if (importedYears.isNotEmpty()) add("years ${importedYears.sorted().joinToString(", ")}")
            if (importedNotes.isNotEmpty()) add("${importedNotes.values.sumOf { it.size }} note(s)")
        }
        val msg = if (summaryParts.isNotEmpty()) {
            "Imported ${summaryParts.joinToString(" & ")}"
        } else {
            "Imported special day rules"
        }
        return Result.success(msg)
    }

    private fun encodeNotes(notesByDate: Map<String, List<String>>): String {
        val obj = JSONObject()
        notesByDate.forEach { (dateKey, list) ->
            if (list.isNotEmpty()) {
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                obj.put(dateKey, arr)
            }
        }
        return obj.toString()
    }

    private fun decodeNotes(raw: String?): Map<String, List<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = obj.optJSONArray(key) ?: continue
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                    if (list.isNotEmpty()) put(key, list)
                }
            }
        }.getOrDefault(emptyMap())
    }
}
