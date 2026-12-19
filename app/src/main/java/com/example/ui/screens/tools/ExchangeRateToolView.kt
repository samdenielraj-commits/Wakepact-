package com.example.ui.screens.tools

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tools.CurrencyInfo
import com.example.tools.ExchangeRateRepository
import com.example.tools.ExchangeRateState
import com.example.tools.RateSource
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExchangeRateToolView(
    state: ExchangeRateState,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    val currencies = ExchangeRateRepository.SUPPORTED_CURRENCIES

    var amountText by remember { mutableStateOf("100") }
    var fromCode by remember { mutableStateOf("USD") }
    var toCode by remember { mutableStateOf("INR") }

    // Fetch live rates automatically when opened if we don't have fresh live data yet
    LaunchedEffect(Unit) {
        if (state.source != RateSource.LIVE && !state.isLoading) {
            onRefresh()
        }
    }

    val amount = amountText.replace(",", "").toDoubleOrNull() ?: 0.0
    val converted = remember(amount, fromCode, toCode, state.ratesVsUsd) {
        state.convert(amount, fromCode, toCode)
    }
    val unitRate = remember(fromCode, toCode, state.ratesVsUsd) {
        state.unitRate(fromCode, toCode)
    }
    val toCurrency = currencies.firstOrNull { it.code == toCode } ?: currencies.first()
    val formatter = remember { DecimalFormat("#,##0.####") }

    val statusText = when {
        state.isLoading -> "UPDATING"
        state.source == RateSource.LIVE -> "LIVE RATES"
        state.source == RateSource.CACHED_OFFLINE -> "CACHED OFFLINE"
        else -> "NO RATES"
    }
    val statusColor = when {
        state.source == RateSource.LIVE -> semantic.awake
        state.source == RateSource.CACHED_OFFLINE -> semantic.warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val updatedLabel = remember(state.lastFetchedEpochMs) {
        if (state.lastFetchedEpochMs <= 0L) "Not fetched yet"
        else "Saved " + SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(state.lastFetchedEpochMs))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("exchange_rate_tool_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Status & Refresh Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(
                        text = statusText,
                        color = statusColor,
                        containerColor = statusColor.copy(alpha = 0.14f),
                        icon = if (state.source == RateSource.LIVE) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    )
                    Text(
                        text = updatedLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !state.isLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("fx_refresh_button"),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh")
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = semantic.warningContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.warning,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // Converter Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CurrencyDropdown(
                        label = "From",
                        selectedCode = fromCode,
                        currencies = currencies,
                        onSelect = { fromCode = it },
                        testTag = "fx_from_dropdown",
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                amountText = filtered.take(14)
                            }
                        },
                        label = { Text("Amount") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fx_amount_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        IconButton(
                            onClick = {
                                val oldFrom = fromCode
                                fromCode = toCode
                                toCode = oldFrom
                            },
                            modifier = Modifier.testTag("fx_swap_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "Swap currencies",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    CurrencyDropdown(
                        label = "To",
                        selectedCode = toCode,
                        currencies = currencies,
                        onSelect = { toCode = it },
                        testTag = "fx_to_dropdown",
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Converted Amount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (converted != null) {
                                    "${toCurrency.symbol} ${formatter.format(converted)} $toCode"
                                } else {
                                    "—"
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("fx_result_text"),
                            )
                            if (unitRate != null) {
                                Text(
                                    text = "1 $fromCode = ${formatter.format(unitRate)} $toCode",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // All Rates Table relative to selected base currency
        if (state.ratesVsUsd.isNotEmpty()) {
            item {
                Text(
                    text = "Rates for 1 $fromCode",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            items(currencies.filterNot { it.code == fromCode }, key = { it.code }) { currency ->
                val rate = state.unitRate(fromCode, currency.code)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = currency.code,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = currency.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (rate != null) "${currency.symbol} ${formatter.format(rate)}" else "—",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyDropdown(
    label: String,
    selectedCode: String,
    currencies: List<CurrencyInfo>,
    onSelect: (String) -> Unit,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = currencies.firstOrNull { it.code == selectedCode } ?: currencies.first()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = "${selected.code} — ${selected.name} (${selected.symbol})",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .testTag(testTag),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            currencies.forEach { info ->
                DropdownMenuItem(
                    text = { Text("${info.code} — ${info.name} (${info.symbol})") },
                    onClick = {
                        expanded = false
                        onSelect(info.code)
                    },
                )
            }
        }
    }
}
