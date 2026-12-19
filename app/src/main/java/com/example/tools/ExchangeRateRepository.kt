package com.example.tools

import com.example.data.CachedExchangeRates
import com.example.data.UtilityToolsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
)

enum class RateSource {
    NONE,
    LIVE,
    CACHED_OFFLINE,
}

data class ExchangeRateState(
    val ratesVsUsd: Map<String, Double> = emptyMap(),
    val lastFetchedEpochMs: Long = 0L,
    val providerUpdatedLabel: String = "",
    val source: RateSource = RateSource.NONE,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    fun convert(amount: Double, fromCode: String, toCode: String): Double? {
        if (fromCode == toCode) return amount
        val fromRate = ratesVsUsd[fromCode] ?: return null
        val toRate = ratesVsUsd[toCode] ?: return null
        if (fromRate <= 0.0) return null
        return (amount / fromRate) * toRate
    }

    fun unitRate(fromCode: String, toCode: String): Double? = convert(1.0, fromCode, toCode)
}

/**
 * Fetches live exchange rates from the free, no-API-key ExchangeRate-API open endpoint
 * (`https://open.er-api.com/v6/latest/USD`) and caches them locally in DataStore for
 * offline fallback.
 */
class ExchangeRateRepository(
    private val store: UtilityToolsStore,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun loadCached(): ExchangeRateState = withContext(Dispatchers.IO) {
        val cached = store.loadCachedRates()
        if (cached.hasData) {
            ExchangeRateState(
                ratesVsUsd = cached.ratesVsUsd,
                lastFetchedEpochMs = cached.lastFetchedEpochMs,
                providerUpdatedLabel = cached.providerUpdatedLabel,
                source = RateSource.CACHED_OFFLINE,
                isLoading = false,
                errorMessage = null,
            )
        } else {
            ExchangeRateState(source = RateSource.NONE)
        }
    }

    suspend fun refreshRates(): ExchangeRateState = withContext(Dispatchers.IO) {
        val cached = store.loadCachedRates()
        try {
            val request = Request.Builder()
                .url(ENDPOINT_URL)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) throw IllegalStateException("Empty response")

                val root = JSONObject(body)
                if (root.optString("result") != "success") {
                    throw IllegalStateException("Rate service returned an error")
                }
                val ratesObj = root.optJSONObject("rates")
                    ?: throw IllegalStateException("Missing rates payload")

                val parsed = buildMap {
                    put("USD", 1.0)
                    SUPPORTED_CURRENCIES.forEach { currency ->
                        val v = ratesObj.optDouble(currency.code, Double.NaN)
                        if (!v.isNaN() && v > 0.0) {
                            put(currency.code, v)
                        }
                    }
                }
                if (parsed.size < 2) throw IllegalStateException("Incomplete rate data")

                val providerUpdated = root.optString("time_last_update_utc")
                    .substringBeforeLast(" +")
                    .trim()
                val fetchedNow = System.currentTimeMillis()
                val toSave = CachedExchangeRates(
                    ratesVsUsd = parsed,
                    lastFetchedEpochMs = fetchedNow,
                    providerUpdatedLabel = providerUpdated,
                )
                store.saveCachedRates(toSave)

                ExchangeRateState(
                    ratesVsUsd = parsed,
                    lastFetchedEpochMs = fetchedNow,
                    providerUpdatedLabel = providerUpdated,
                    source = RateSource.LIVE,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        } catch (e: Exception) {
            if (cached.hasData) {
                ExchangeRateState(
                    ratesVsUsd = cached.ratesVsUsd,
                    lastFetchedEpochMs = cached.lastFetchedEpochMs,
                    providerUpdatedLabel = cached.providerUpdatedLabel,
                    source = RateSource.CACHED_OFFLINE,
                    isLoading = false,
                    errorMessage = "Offline — showing last cached rates",
                )
            } else {
                ExchangeRateState(
                    source = RateSource.NONE,
                    isLoading = false,
                    errorMessage = "Could not fetch live rates. Check your connection and retry.",
                )
            }
        }
    }

    companion object {
        const val ENDPOINT_URL = "https://open.er-api.com/v6/latest/USD"

        val SUPPORTED_CURRENCIES: List<CurrencyInfo> = listOf(
            CurrencyInfo("INR", "Indian Rupee", "₹"),
            CurrencyInfo("USD", "US Dollar", "$"),
            CurrencyInfo("EUR", "Euro", "€"),
            CurrencyInfo("GBP", "British Pound", "£"),
            CurrencyInfo("AED", "UAE Dirham", "د.إ"),
            CurrencyInfo("SGD", "Singapore Dollar", "S$"),
            CurrencyInfo("JPY", "Japanese Yen", "¥"),
        )
    }
}
