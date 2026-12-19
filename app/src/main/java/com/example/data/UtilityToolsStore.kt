package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.utilityToolsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sr_wakepact_utility_tools",
)

data class CalcHistoryEntry(
    val id: Long,
    val expression: String,
    val result: String,
    val timestampMs: Long,
)

data class CachedExchangeRates(
    val ratesVsUsd: Map<String, Double> = emptyMap(),
    val lastFetchedEpochMs: Long = 0L,
    val providerUpdatedLabel: String = "",
) {
    val hasData: Boolean get() = ratesVsUsd.isNotEmpty()
}

class UtilityToolsStore(private val context: Context) {

    private object Keys {
        val CALC_HISTORY_JSON = stringPreferencesKey("calc_history_json")
        val FX_RATES_JSON = stringPreferencesKey("fx_rates_json")
        val FX_LAST_FETCHED_MS = longPreferencesKey("fx_last_fetched_ms")
        val FX_PROVIDER_UPDATED = stringPreferencesKey("fx_provider_updated")
    }

    val calcHistoryFlow: Flow<List<CalcHistoryEntry>> = context.utilityToolsDataStore.data.map { prefs ->
        decodeHistory(prefs[Keys.CALC_HISTORY_JSON])
    }

    suspend fun loadCachedRates(): CachedExchangeRates {
        val prefs = context.utilityToolsDataStore.data.first()
        val ratesJson = prefs[Keys.FX_RATES_JSON]
        val rates = decodeRates(ratesJson)
        return CachedExchangeRates(
            ratesVsUsd = rates,
            lastFetchedEpochMs = prefs[Keys.FX_LAST_FETCHED_MS] ?: 0L,
            providerUpdatedLabel = prefs[Keys.FX_PROVIDER_UPDATED].orEmpty(),
        )
    }

    suspend fun saveCachedRates(cached: CachedExchangeRates) {
        val json = JSONObject().apply {
            cached.ratesVsUsd.forEach { (code, rate) -> put(code, rate) }
        }.toString()
        context.utilityToolsDataStore.edit { prefs ->
            prefs[Keys.FX_RATES_JSON] = json
            prefs[Keys.FX_LAST_FETCHED_MS] = cached.lastFetchedEpochMs
            prefs[Keys.FX_PROVIDER_UPDATED] = cached.providerUpdatedLabel
        }
    }

    suspend fun appendCalcHistory(expression: String, result: String) {
        context.utilityToolsDataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.CALC_HISTORY_JSON]).toMutableList()
            val entry = CalcHistoryEntry(
                id = System.currentTimeMillis(),
                expression = expression,
                result = result,
                timestampMs = System.currentTimeMillis(),
            )
            // Keep most recent 25 entries, avoiding immediate duplicate spam
            if (current.firstOrNull()?.expression != expression || current.firstOrNull()?.result != result) {
                current.add(0, entry)
            }
            val trimmed = current.take(MAX_HISTORY_ITEMS)
            prefs[Keys.CALC_HISTORY_JSON] = encodeHistory(trimmed)
        }
    }

    suspend fun clearCalcHistory() {
        context.utilityToolsDataStore.edit { prefs ->
            prefs[Keys.CALC_HISTORY_JSON] = "[]"
        }
    }

    private fun encodeHistory(items: List<CalcHistoryEntry>): String {
        val array = JSONArray()
        items.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("expr", entry.expression)
                    put("res", entry.result)
                    put("ts", entry.timestampMs)
                }
            )
        }
        return array.toString()
    }

    private fun decodeHistory(raw: String?): List<CalcHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val expr = obj.optString("expr")
                    val res = obj.optString("res")
                    if (expr.isNotBlank() && res.isNotBlank()) {
                        add(
                            CalcHistoryEntry(
                                id = obj.optLong("id", i.toLong()),
                                expression = expr,
                                result = res,
                                timestampMs = obj.optLong("ts", 0L),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeRates(raw: String?): Map<String, Double> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optDouble(k, Double.NaN)
                    if (!v.isNaN() && v > 0.0) {
                        put(k, v)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        const val MAX_HISTORY_ITEMS = 25
    }
}
