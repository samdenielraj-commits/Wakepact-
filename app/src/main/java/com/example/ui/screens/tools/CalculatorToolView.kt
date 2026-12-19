package com.example.ui.screens.tools

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CalcHistoryEntry
import com.example.tools.EvalResult
import com.example.tools.ExpressionEvaluator
import com.example.ui.theme.LocalSemanticColors

@Composable
fun CalculatorToolView(
    history: List<CalcHistoryEntry>,
    onSaveCalculation: (expression: String, result: String) -> Unit,
    onClearHistory: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    var expression by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var justEvaluated by remember { mutableStateOf(false) }

    val livePreview = remember(expression) {
        if (expression.isBlank()) ""
        else when (val res = ExpressionEvaluator.evaluate(expression)) {
            is EvalResult.Success -> res.formatted
            is EvalResult.Error -> ""
        }
    }

    val appendToken: (String) -> Unit = { token ->
        errorMessage = null
        val isOperator = token in setOf("+", "-", "×", "÷", "%")
        if (justEvaluated) {
            expression = if (isOperator) {
                expression + token
            } else {
                token
            }
            justEvaluated = false
        } else {
            expression += token
        }
    }

    val onEquals: () -> Unit = {
        if (expression.isNotBlank()) {
            when (val res = ExpressionEvaluator.evaluate(expression)) {
                is EvalResult.Success -> {
                    onSaveCalculation(expression, res.formatted)
                    expression = res.formatted
                    errorMessage = null
                    justEvaluated = true
                }
                is EvalResult.Error -> {
                    errorMessage = res.message
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("calculator_tool_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Display Panel
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = expression.ifEmpty { "0" },
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                        color = if (expression.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_expression_display"),
                    )
                    Text(
                        text = when {
                            errorMessage != null -> errorMessage.orEmpty()
                            livePreview.isNotEmpty() && livePreview != expression -> "= $livePreview"
                            else -> " "
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        modifier = Modifier.testTag("calc_preview_display"),
                    )
                }
            }
        }

        // Keypad Rows
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("C", isDanger = true, tag = "calc_key_clear", modifier = Modifier.weight(1f)) {
                        expression = ""
                        errorMessage = null
                        justEvaluated = false
                    }
                    CalcKey("(", isSecondary = true, tag = "calc_key_lparen", modifier = Modifier.weight(1f)) { appendToken("(") }
                    CalcKey(")", isSecondary = true, tag = "calc_key_rparen", modifier = Modifier.weight(1f)) { appendToken(")") }
                    CalcIconKey(
                        tag = "calc_key_backspace",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            errorMessage = null
                            if (expression.isNotEmpty()) {
                                expression = expression.dropLast(1)
                            }
                            justEvaluated = false
                        },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("7", tag = "calc_key_7", modifier = Modifier.weight(1f)) { appendToken("7") }
                    CalcKey("8", tag = "calc_key_8", modifier = Modifier.weight(1f)) { appendToken("8") }
                    CalcKey("9", tag = "calc_key_9", modifier = Modifier.weight(1f)) { appendToken("9") }
                    CalcKey("÷", isAccent = true, tag = "calc_key_div", modifier = Modifier.weight(1f)) { appendToken("÷") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("4", tag = "calc_key_4", modifier = Modifier.weight(1f)) { appendToken("4") }
                    CalcKey("5", tag = "calc_key_5", modifier = Modifier.weight(1f)) { appendToken("5") }
                    CalcKey("6", tag = "calc_key_6", modifier = Modifier.weight(1f)) { appendToken("6") }
                    CalcKey("×", isAccent = true, tag = "calc_key_mul", modifier = Modifier.weight(1f)) { appendToken("×") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("1", tag = "calc_key_1", modifier = Modifier.weight(1f)) { appendToken("1") }
                    CalcKey("2", tag = "calc_key_2", modifier = Modifier.weight(1f)) { appendToken("2") }
                    CalcKey("3", tag = "calc_key_3", modifier = Modifier.weight(1f)) { appendToken("3") }
                    CalcKey("-", isAccent = true, tag = "calc_key_sub", modifier = Modifier.weight(1f)) { appendToken("-") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("%", isSecondary = true, tag = "calc_key_percent", modifier = Modifier.weight(1f)) { appendToken("%") }
                    CalcKey("0", tag = "calc_key_0", modifier = Modifier.weight(1f)) { appendToken("0") }
                    CalcKey(".", tag = "calc_key_dot", modifier = Modifier.weight(1f)) { appendToken(".") }
                    CalcKey("+", isAccent = true, tag = "calc_key_add", modifier = Modifier.weight(1f)) { appendToken("+") }
                }
                CalcKey(
                    label = "=",
                    isPrimaryFill = true,
                    tag = "calc_key_equals",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onEquals,
                )
            }
        }

        // Local Calculation History
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                if (history.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("calc_clear_history_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Text(
                    text = "Tap = to evaluate and save calculations locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(history, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            expression = entry.result
                            errorMessage = null
                            justEvaluated = false
                        }
                        .testTag("calc_history_${entry.id}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry.expression,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "= ${entry.result}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    isAccent: Boolean = false,
    isSecondary: Boolean = false,
    isDanger: Boolean = false,
    isPrimaryFill: Boolean = false,
    onClick: () -> Unit,
) {
    val bg: Color
    val fg: Color
    when {
        isPrimaryFill -> {
            bg = MaterialTheme.colorScheme.primary
            fg = MaterialTheme.colorScheme.onPrimary
        }
        isDanger -> {
            bg = MaterialTheme.colorScheme.errorContainer
            fg = MaterialTheme.colorScheme.onErrorContainer
        }
        isAccent -> {
            bg = MaterialTheme.colorScheme.primaryContainer
            fg = MaterialTheme.colorScheme.onPrimaryContainer
        }
        isSecondary -> {
            bg = MaterialTheme.colorScheme.surfaceContainerHigh
            fg = MaterialTheme.colorScheme.onSurface
        }
        else -> {
            bg = MaterialTheme.colorScheme.surfaceContainer
            fg = MaterialTheme.colorScheme.onSurface
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

@Composable
private fun CalcIconKey(
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = "Backspace",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
