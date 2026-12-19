package com.example.utils

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Tiny dependency-free arithmetic evaluator for the in-app calculator.
 * Supports + - * /, parentheses, decimals, unary minus and postfix % (divide by 100).
 * Returns null on any malformed input or division by zero.
 */
object CalculatorEngine {

    fun evaluate(raw: String): Double? {
        val cleaned = normalize(raw)
        if (cleaned.isBlank()) return null
        return try {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            parser.skipSpaces()
            if (!parser.atEnd() || value.isNaN() || value.isInfinite()) null else value
        } catch (_: Exception) {
            null
        }
    }

    /** Formats a result without trailing zeroes (up to 10 decimals). */
    fun formatResult(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        return BigDecimal.valueOf(value)
            .setScale(10, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private fun normalize(raw: String): String {
        val arabic = mapOf(
            '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
            '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
            '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
            '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
            '×' to '*', '÷' to '/', '٫' to '.', '،' to ','
        )
        return buildString {
            for (ch in raw) {
                val mapped = arabic[ch] ?: ch
                if (mapped == ',' && '.' !in raw) append('.') else append(mapped)
            }
        }.trim()
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        fun skipSpaces() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                skipSpaces()
                if (i < s.length && (s[i] == '+' || s[i] == '-')) {
                    val op = s[i++]
                    val rhs = parseTerm()
                    value = if (op == '+') value + rhs else value - rhs
                } else break
            }
            return value
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                skipSpaces()
                if (i < s.length && (s[i] == '*' || s[i] == '/')) {
                    val op = s[i++]
                    val rhs = parseFactor()
                    if (op == '*') {
                        value *= rhs
                    } else {
                        if (rhs == 0.0) throw ArithmeticException("divide by zero")
                        value /= rhs
                    }
                } else break
            }
            return value
        }

        private fun parseFactor(): Double {
            skipSpaces()
            if (i < s.length && (s[i] == '-' || s[i] == '+')) {
                val op = s[i++]
                val value = parseFactor()
                return if (op == '-') -value else value
            }
            var value = parsePrimary()
            while (true) {
                skipSpaces()
                if (i < s.length && s[i] == '%') {
                    i++
                    value /= 100.0
                } else break
            }
            return value
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (i >= s.length) throw IllegalArgumentException("unexpected end")
            if (s[i] == '(') {
                i++
                val value = parseExpression()
                skipSpaces()
                if (i >= s.length || s[i] != ')') throw IllegalArgumentException("missing )")
                i++
                return value
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (start == i) throw IllegalArgumentException("expected number")
            val number = s.substring(start, i)
            if (number.count { it == '.' } > 1) throw IllegalArgumentException("bad number")
            return number.toDouble()
        }
    }
}
