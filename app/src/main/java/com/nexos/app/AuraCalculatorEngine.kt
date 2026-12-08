package com.nexos.app

internal object AuraCalculatorEngine {
    fun evaluate(expression: String): String {
        val cleaned = expression.replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "")
        if (cleaned.isBlank()) return "0"
        if (!cleaned.matches(Regex("""[0-9+\-*/().]+"""))) return "Error"
        return runCatching {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            if (!parser.atEnd()) error("Unexpected token")
            if (!value.isFinite()) error("Non-finite")
            format(value)
        }.getOrDefault("Error")
    }

    private fun format(v: Double): String {
        if (kotlin.math.abs(v) < 1e-12) return "0"
        return if (v == v.toLong().toDouble()) v.toLong().toString() else "%.10f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val s: String) {
        private var i = 0
        fun atEnd() = i >= s.length
        fun parseExpression(): Double {
            var value = parseTerm()
            while (!atEnd()) {
                value = when (s[i]) {
                    '+' -> { i++; value + parseTerm() }
                    '-' -> { i++; value - parseTerm() }
                    else -> return value
                }
            }
            return value
        }
        private fun parseTerm(): Double {
            var value = parseFactor()
            while (!atEnd()) {
                value = when (s[i]) {
                    '*' -> { i++; value * parseFactor() }
                    '/' -> { i++; val d = parseFactor(); if (d == 0.0) error("Division by zero"); value / d }
                    else -> return value
                }
            }
            return value
        }
        private fun parseFactor(): Double {
            if (!atEnd() && s[i] == '+') { i++; return parseFactor() }
            if (!atEnd() && s[i] == '-') { i++; return -parseFactor() }
            if (!atEnd() && s[i] == '(') {
                i++
                val v = parseExpression()
                if (atEnd() || s[i] != ')') error("Missing )")
                i++
                return v
            }
            val start = i
            var dots = 0
            while (!atEnd() && (s[i].isDigit() || s[i] == '.')) {
                if (s[i] == '.') dots++
                if (dots > 1) error("Invalid number")
                i++
            }
            if (start == i) error("Number expected")
            return s.substring(start, i).toDouble()
        }
    }
}
