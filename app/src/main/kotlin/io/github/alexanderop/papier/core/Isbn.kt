package io.github.alexanderop.papier.core

/**
 * A scanned or typed book number as ISBN-13, digits only; null when it is not one. Takes hyphens and spaces, turns an
 * ISBN-10 into its ISBN-13, and checks the check digit, so a misread digit asks for a new scan and not for another book.
 * A grocery barcode has valid EAN digits too, but books start with 978 or 979 (979-0 is sheet music).
 */
fun isbn13(raw: String): String? {
    val clean = raw.filterNot { it == '-' || it.isWhitespace() || it == '‐' || it == '–' }.uppercase()
    return when (clean.length) {
        13 -> clean.takeIf { code ->
            code.all { it in '0'..'9' } && (code.startsWith("978") || code.startsWith("979") && code[3] != '0') &&
                checkDigit13(code) == code.last()
        }
        10 -> {
            val digits = clean.mapIndexed { index, char ->
                when {
                    char in '0'..'9' -> char - '0'
                    char == 'X' && index == 9 -> 10
                    else -> return null
                }
            }
            if (digits.mapIndexed { index, digit -> digit * (10 - index) }.sum() % 11 != 0) return null
            val body = "978" + clean.take(9)
            body + checkDigit13(body)
        }
        else -> null
    }
}

/** The 13th digit for the first 12 of [code]: weights 1 and 3 in turn. */
private fun checkDigit13(code: String): Char {
    val sum = code.take(12).mapIndexed { index, char -> (char - '0') * if (index % 2 == 0) 1 else 3 }.sum()
    return '0' + (10 - sum % 10) % 10
}
