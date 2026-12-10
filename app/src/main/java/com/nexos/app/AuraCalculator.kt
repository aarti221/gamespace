package com.nexos.app

internal object AuraCalculator {
    fun evaluate(expression: String): String {
        val clean = expression.replace("×", "*").replace("÷", "/").replace(" ", "")
        if (clean.isBlank()) return "0"
        return runCatching {
            val parser = Parser(clean)
            val value = parser.parseExpression()
            if (!parser.atEnd()) error("Unexpected input")
            if (!value.isFinite()) error("Invalid result")
            if (kotlin.math.abs(value - value.toLong().toDouble()) < 1e-10) value.toLong().toString()
            else "%.10f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
        }.getOrElse { "Error" }
    }

    private class Parser(private val s: String) {
        private var i = 0
        fun atEnd() = i == s.length

        fun parseExpression(): Double {
            var v = parseTerm()
            while (i < s.length) {
                v = when (s[i]) {
                    '+' -> { i++; v + parseTerm() }
                    '-' -> { i++; v - parseTerm() }
                    else -> return v
                }
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (i < s.length) {
                v = when (s[i]) {
                    '*' -> { i++; v * parseFactor() }
                    '/' -> { i++; v / parseFactor() }
                    else -> return v
                }
            }
            return v
        }

        private fun parseFactor(): Double {
            if (i >= s.length) error("Missing value")
            if (s[i] == '+') { i++; return parseFactor() }
            if (s[i] == '-') { i++; return -parseFactor() }
            if (s[i] == '(') {
                i++
                val v = parseExpression()
                if (i >= s.length || s[i] != ')') error("Missing )")
                i++
                return v
            }
            val start = i
            var dots = 0
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                if (s[i] == '.') dots++
                if (dots > 1) error("Invalid number")
                i++
            }
            if (start == i) error("Missing value")
            return s.substring(start, i).toDouble()
        }
    }
}
