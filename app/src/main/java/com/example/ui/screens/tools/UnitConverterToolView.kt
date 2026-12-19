package com.example.ui.screens.tools

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.tools.UnitCategory
import com.example.tools.UnitConverterEngine
import com.example.tools.UnitDef
import com.example.ui.theme.LocalSemanticColors

@Composable
fun UnitConverterToolView(
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current

    var selectedCategory by remember { mutableStateOf(UnitCategory.LENGTH) }
    val categoryUnits = remember(selectedCategory) {
        UnitConverterEngine.unitsByCategory.getValue(selectedCategory)
    }

    var fromUnit by remember { mutableStateOf(UnitConverterEngine.defaultPair(UnitCategory.LENGTH).first) }
    var toUnit by remember { mutableStateOf(UnitConverterEngine.defaultPair(UnitCategory.LENGTH).second) }
    var fromText by remember { mutableStateOf("1") }
    var toText by remember {
        val initial = UnitConverterEngine.convert(UnitCategory.LENGTH, 1.0, fromUnit, toUnit)
        mutableStateOf(UnitConverterEngine.formatValue(initial))
    }

    val switchCategory: (UnitCategory) -> Unit = { cat ->
        selectedCategory = cat
        val (defFrom, defTo) = UnitConverterEngine.defaultPair(cat)
        fromUnit = defFrom
        toUnit = defTo
        val baseVal = fromText.toDoubleOrNull() ?: 1.0
        fromText = UnitConverterEngine.formatValue(baseVal)
        toText = UnitConverterEngine.formatValue(UnitConverterEngine.convert(cat, baseVal, defFrom, defTo))
    }

    val recalcFromLeft: (String, UnitDef, UnitDef) -> Unit = { raw, f, t ->
        fromText = raw
        val parsed = raw.toDoubleOrNull()
        toText = if (parsed != null) {
            UnitConverterEngine.formatValue(UnitConverterEngine.convert(selectedCategory, parsed, f, t))
        } else {
            ""
        }
    }

    val recalcFromRight: (String, UnitDef, UnitDef) -> Unit = { raw, f, t ->
        toText = raw
        val parsed = raw.toDoubleOrNull()
        fromText = if (parsed != null) {
            UnitConverterEngine.formatValue(UnitConverterEngine.convert(selectedCategory, parsed, t, f))
        } else {
            ""
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("unit_converter_tool_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Category Chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UnitCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { switchCategory(category) },
                        label = { Text(category.label) },
                        modifier = Modifier.testTag("unit_cat_${category.id}"),
                    )
                }
            }
        }

        // Two-way Converter Card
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
                    UnitDropdown(
                        label = "From unit",
                        selected = fromUnit,
                        units = categoryUnits,
                        onSelect = { chosen ->
                            fromUnit = chosen
                            recalcFromLeft(fromText, chosen, toUnit)
                        },
                        testTag = "unit_from_dropdown",
                    )
                    OutlinedTextField(
                        value = fromText,
                        onValueChange = { raw ->
                            val clean = filterSignedDecimal(raw, allowNegative = selectedCategory == UnitCategory.TEMPERATURE)
                            recalcFromLeft(clean, fromUnit, toUnit)
                        },
                        label = { Text("Value (${fromUnit.symbol})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (selectedCategory == UnitCategory.TEMPERATURE) {
                                KeyboardType.Number
                            } else {
                                KeyboardType.Decimal
                            },
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unit_from_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        IconButton(
                            onClick = {
                                val oldFrom = fromUnit
                                val oldTo = toUnit
                                val oldToText = toText
                                fromUnit = oldTo
                                toUnit = oldFrom
                                recalcFromLeft(oldToText.ifBlank { "1" }, oldTo, oldFrom)
                            },
                            modifier = Modifier.testTag("unit_swap_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "Swap units",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    UnitDropdown(
                        label = "To unit",
                        selected = toUnit,
                        units = categoryUnits,
                        onSelect = { chosen ->
                            toUnit = chosen
                            recalcFromLeft(fromText, fromUnit, chosen)
                        },
                        testTag = "unit_to_dropdown",
                    )
                    OutlinedTextField(
                        value = toText,
                        onValueChange = { raw ->
                            val clean = filterSignedDecimal(raw, allowNegative = selectedCategory == UnitCategory.TEMPERATURE)
                            recalcFromRight(clean, fromUnit, toUnit)
                        },
                        label = { Text("Value (${toUnit.symbol})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (selectedCategory == UnitCategory.TEMPERATURE) {
                                KeyboardType.Number
                            } else {
                                KeyboardType.Decimal
                            },
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unit_to_input"),
                    )

                    // Ratio / Reference Summary
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val oneConverted = UnitConverterEngine.convert(selectedCategory, 1.0, fromUnit, toUnit)
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "1 ${fromUnit.symbol} = ${UnitConverterEngine.formatValue(oneConverted)} ${toUnit.symbol}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = selectedCategory.note ?: "Edit either box for instant two-way conversion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Quick Preset Values
        item {
            val presets = remember(selectedCategory) {
                if (selectedCategory == UnitCategory.TEMPERATURE) {
                    listOf("-10", "0", "20", "37", "100")
                } else {
                    listOf("1", "5", "10", "25", "100", "1000")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick values",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = fromText == preset,
                            onClick = { recalcFromLeft(preset, fromUnit, toUnit) },
                            label = { Text("$preset ${fromUnit.symbol}") },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitDropdown(
    label: String,
    selected: UnitDef,
    units: List<UnitDef>,
    onSelect: (UnitDef) -> Unit,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = "${selected.name} (${selected.symbol})",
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
            units.forEach { unit ->
                DropdownMenuItem(
                    text = { Text("${unit.name} (${unit.symbol})") },
                    onClick = {
                        expanded = false
                        onSelect(unit)
                    },
                )
            }
        }
    }
}

private fun filterSignedDecimal(raw: String, allowNegative: Boolean): String {
    val sb = StringBuilder()
    var dotSeen = false
    raw.forEachIndexed { idx, ch ->
        when {
            ch.isDigit() -> sb.append(ch)
            ch == '.' && !dotSeen -> {
                dotSeen = true
                sb.append(ch)
            }
            ch == '-' && allowNegative && idx == 0 -> sb.append(ch)
        }
    }
    return sb.toString().take(16)
}
