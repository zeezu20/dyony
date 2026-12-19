package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.utils.CalculatorEngine

private val calculatorRows = listOf(
    listOf("C", "⌫", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ".", "=")
)

/** Simple dependency-free calculator dialog with 4 basic operations + percentage. */
@Composable
fun CalculatorDialog(
    onDismiss: () -> Unit,
    onUseResult: ((String) -> Unit)? = null
) {
    var expression by remember { mutableStateOf("") }
    val evaluated = remember(expression) { CalculatorEngine.evaluate(expression) }
    val resultText = evaluated?.let { CalculatorEngine.formatResult(it) } ?: ""

    fun press(key: String) {
        when (key) {
            "C" -> expression = ""
            "⌫" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
            "=" -> if (evaluated != null) expression = CalculatorEngine.formatResult(evaluated)
            "×" -> expression += "*"
            "÷" -> expression += "/"
            "−" -> expression += "-"
            else -> expression += key
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("calculator_dialog"),
        title = { Text("الحاسبة", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DiwaniSpacing.md),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = expression.ifEmpty { "0" },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.testTag("calc_display")
                        )
                        Text(
                            text = if (evaluated != null) "= $resultText" else " ",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("calc_result")
                        )
                    }
                }

                calculatorRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.sm)
                    ) {
                        row.forEach { key ->
                            val isOperator = key in listOf("÷", "×", "−", "+", "=")
                            val isClear = key == "C" || key == "⌫"
                            val isWide = row.size == 3 && key == "0"
                            val weight = if (row.size == 3) 1.4f else 1f
                            if (isOperator || isClear) {
                                FilledTonalButton(
                                    onClick = { press(key) },
                                    modifier = Modifier
                                        .weight(if (isWide) weight else 1f)
                                        .heightIn(min = DiwaniSizes.touchTarget)
                                        .testTag("calc_btn_$key"),
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    Text(key, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { press(key) },
                                    modifier = Modifier
                                        .weight(weight)
                                        .heightIn(min = DiwaniSizes.touchTarget)
                                        .testTag("calc_btn_$key"),
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    Text(key, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (onUseResult != null) {
                Button(
                    onClick = {
                        val value = evaluated?.let { CalculatorEngine.formatResult(it) }
                        if (!value.isNullOrBlank()) {
                            onUseResult(value)
                            onDismiss()
                        }
                    },
                    enabled = evaluated != null,
                    modifier = Modifier
                        .heightIn(min = DiwaniSizes.touchTarget)
                        .testTag("calc_use_btn")
                ) {
                    Text("استخدام النتيجة")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)
            ) {
                Text("إغلاق")
            }
        }
    )
}
