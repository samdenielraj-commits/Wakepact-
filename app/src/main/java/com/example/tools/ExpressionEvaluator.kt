package com.example.tools

import java.math.BigDecimal
import java.math.RoundingMode

sealed interface EvalResult {
    data class Success(val formatted: String, val value: Double) : EvalResult
    data class Error(val message: String) : EvalResult
}

/**
 * Recursive-descent arithmetic expression evaluator supporting +, -, *, /, %,
 * parentheses, decimals, and unary plus/minus without unsafe eval APIs.
 */
object ExpressionEvaluator {

    fun evaluate(rawExpression: String): EvalResult {
        val cleaned = rawExpression
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(",", "")
            .filterNot { it.isWhitespace() }

        if (cleaned.isEmpty()) return EvalResult.Error("Enter an expression")

        return try {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            if (!parser.isAtEnd()) {
                return EvalResult.Error("Invalid expression")
            }
            if (value.isNaN() || value.isInfinite()) {
                return EvalResult.Error("Cannot divide by zero")
            }
            EvalResult.Success(formatted = formatNumber(value), value = value)
        } catch (e: ArithmeticException) {
            EvalResult.Error("Cannot divide by zero")
        } catch (e: IllegalArgumentException) {
            EvalResult.Error(e.message ?: "Invalid expression")
        }
    }

    fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val normalized = if (value == -0.0) 0.0 else value
        val absVal = kotlin.math.abs(normalized)
        if (absVal != 0.0 && (absVal >= 1e12 || absVal < 1e-8)) {
            return String.format(java.util.Locale.US, "%.6G", normalized)
        }
        return BigDecimal.valueOf(normalized)
            .setScale(10, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char = input[pos]

        private fun match(ch: Char): Boolean {
            if (pos < input.length && input[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        // expression = term (('+' | '-') term)*
        fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < input.length) {
                when {
                    match('+') -> left += parseTerm()
                    match('-') -> left -= parseTerm()
                    else -> break
                }
            }
            return left
        }

        // term = factor (('*' | '/') factor)*
        private fun parseTerm(): Double {
            var left = parseFactor()
            while (pos < input.length) {
                when {
                    match('*') -> left *= parseFactor()
                    match('/') -> {
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        left /= divisor
                    }
                    else -> break
                }
            }
            return left
        }

        // factor = ('+' | '-') factor | postfix
        private fun parseFactor(): Double {
            if (match('+')) return parseFactor()
            if (match('-')) return -parseFactor()
            return parsePostfix()
        }

        // postfix = primary ('%')*
        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (match('%')) {
                value /= 100.0
            }
            return value
        }

        // primary = NUMBER | '(' expression ')'
        private fun parsePrimary(): Double {
            if (pos >= input.length) throw IllegalArgumentException("Incomplete expression")

            if (match('(')) {
                val inner = parseExpression()
                if (!match(')')) throw IllegalArgumentException("Missing closing parenthesis")
                // Support implicit multiplication like (2)(3) or (2)3
                if (pos < input.length && (peek() == '(' || peek().isDigit() || peek() == '.')) {
                    return inner * parseFactor()
                }
                return inner
            }

            val start = pos
            var seenDot = false
            while (pos < input.length) {
                val ch = peek()
                if (ch.isDigit()) {
                    pos++
                } else if (ch == '.' && !seenDot) {
                    seenDot = true
                    pos++
                } else {
                    break
                }
            }

            if (pos == start) {
                throw IllegalArgumentException("Unexpected '${peek()}'")
            }
            val token = input.substring(start, pos)
            if (token == ".") throw IllegalArgumentException("Invalid number")
            val number = token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number")

            // Support implicit multiplication like 2(3+4)
            if (pos < input.length && peek() == '(') {
                return number * parseFactor()
            }
            return number
        }
    }
}
