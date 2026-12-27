package com.expfal.yunayu.ui.util

import com.expfal.yunayu.domain.util.MoneyAmount
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** 记账金额整数部分最大位数（QuickAdd / 编辑交易）。 */
const val MAX_AMOUNT_INTEGER_DIGITS = 7

/** 记账键盘支持的两段轻量运算符。 */
val AMOUNT_OPERATORS: Set<Char> = setOf('+', '-', '×', '÷')

private val HUNDRED = BigDecimal(100)
private const val DIVISION_SCALE = 6

/**
 * 将金额文本解析为「分」（正数）；委托 [MoneyAmount]，供 VM / Compose 共用。
 */
fun parseAmountToCents(text: String): Long? = MoneyAmount.parseToCents(text, allowZero = false)

/** 解析金额或 `12+8` / `20-3.5` / `12.5×0.8` / `100÷3` 这类两段运算，得到可落库的「分」。 */
fun resolvedAmountCents(text: String): Long? {
    val evaluated = evaluateAmountExpression(text) ?: return null
    return parseAmountToCents(evaluated)
}

/** 把两段四则表达式收成普通金额文本；无法求值或超出上限时返回 null。 */
fun evaluateAmountExpression(text: String): String? {
    val opIndex = text.indexOfFirst { it in AMOUNT_OPERATORS }
    if (opIndex < 0) return text
    if (opIndex == 0) return null
    val leftCents = MoneyAmount.parseToCents(text.substring(0, opIndex), allowZero = true) ?: return null
    val rightText = text.substring(opIndex + 1)
    if (rightText.isEmpty()) return centsToAmountTextAllowZero(leftCents)
    val rightCents = MoneyAmount.parseToCents(rightText, allowZero = true) ?: return null

    val left = BigDecimal.valueOf(leftCents).divide(HUNDRED)
    val right = BigDecimal.valueOf(rightCents).divide(HUNDRED)
    val result = when (text[opIndex]) {
        '+' -> left.add(right)
        '-' -> left.subtract(right)
        '×' -> left.multiply(right)
        '÷' -> {
            if (right.compareTo(BigDecimal.ZERO) == 0) return null
            left.divide(right, DIVISION_SCALE, RoundingMode.HALF_UP)
        }
        else -> return null
    }
    val cents = runCatching {
        result.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull() ?: return null
    if (cents <= 0L) return null
    val evaluated = centsToAmountText(cents)
    if (evaluated.substringBefore('.').length > MAX_AMOUNT_INTEGER_DIGITS) return null
    return evaluated
}

private fun centsToAmountTextAllowZero(cents: Long): String =
    if (cents == 0L) "0" else centsToAmountText(cents)

/** 将「分」转回可编辑金额文本：整数不带小数、十分位省略尾零。 */
fun centsToAmountText(cents: Long): String {
    val yuan = cents / 100
    val fraction = cents % 100
    return when {
        fraction == 0L -> yuan.toString()
        fraction % 10 == 0L -> "$yuan.${fraction / 10}"
        else -> String.format(Locale.US, "%d.%02d", yuan, fraction)
    }
}

/** 追加一位数字或小数点；超出位数上限或重复小数点时忽略。 */
fun appendAmountDigit(current: String, digit: Char): String {
    val opIndex = current.indexOfLast { it in AMOUNT_OPERATORS }
    if (opIndex >= 0) {
        val prefix = current.substring(0, opIndex + 1)
        return prefix + appendPlainAmountDigit(current.substring(opIndex + 1), digit)
    }
    return appendPlainAmountDigit(current, digit)
}

/** 追加 `+` / `-` / `×` / `÷`：若末尾已是运算符则直接替换；若已有两段运算则先求值再挂新运算符。 */
fun appendAmountOperator(current: String, operator: Char): String {
    if (operator !in AMOUNT_OPERATORS) return current
    if (current.isEmpty()) return current
    if (current.last() in AMOUNT_OPERATORS) {
        return current.dropLast(1) + operator
    }
    val evaluated = evaluateAmountExpression(current) ?: return current
    if (parseAmountToCents(evaluated) == null && evaluated != "0") return current
    return evaluated + operator
}

private fun appendPlainAmountDigit(current: String, digit: Char): String {
    if (digit == '.') {
        if (current.contains('.')) return current
        return if (current.isEmpty()) "0." else current + "."
    }
    if (current.contains('.')) {
        val fraction = current.substringAfter('.')
        if (fraction.length >= MoneyAmount.MAX_FRACTION_DIGITS) return current
        return current + digit
    }
    if (current == "0") return digit.toString()
    if (current.length >= MAX_AMOUNT_INTEGER_DIGITS) return current
    return current + digit
}
