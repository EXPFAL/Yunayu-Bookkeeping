package com.expfal.yunayu.ui.util

import com.expfal.yunayu.domain.util.MoneyAmount
import java.util.Locale

/** 记账金额整数部分最大位数（QuickAdd / 编辑交易）。 */
const val MAX_AMOUNT_INTEGER_DIGITS = 7

/**
 * 将金额文本解析为「分」（正数）；委托 [MoneyAmount]，供 VM / Compose 共用。
 */
fun parseAmountToCents(text: String): Long? = MoneyAmount.parseToCents(text, allowZero = false)

/** 解析金额或 `12+8` / `20-3.5` 这类两段运算，得到可落库的「分」。 */
fun resolvedAmountCents(text: String): Long? {
    val evaluated = evaluateAmountExpression(text) ?: return null
    return parseAmountToCents(evaluated)
}

/** 把两段加减表达式收成普通金额文本；无法求值时返回 null。 */
fun evaluateAmountExpression(text: String): String? {
    val opIndex = text.indexOfFirst { it == '+' || it == '-' }
    if (opIndex < 0) return text
    if (opIndex == 0) return null
    val left = MoneyAmount.parseToCents(text.substring(0, opIndex), allowZero = true) ?: return null
    val rightText = text.substring(opIndex + 1)
    if (rightText.isEmpty()) return centsToAmountTextAllowZero(left)
    val right = MoneyAmount.parseToCents(rightText, allowZero = true) ?: return null
    val result = if (text[opIndex] == '+') left + right else left - right
    if (result <= 0L) return null
    val evaluated = centsToAmountText(result)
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
    val opIndex = current.indexOfLast { it == '+' || it == '-' }
    if (opIndex >= 0) {
        val prefix = current.substring(0, opIndex + 1)
        return prefix + appendPlainAmountDigit(current.substring(opIndex + 1), digit)
    }
    return appendPlainAmountDigit(current, digit)
}

/** 追加 `+` / `-`：若已有未完成运算则先求值，再挂上新运算符。 */
fun appendAmountOperator(current: String, operator: Char): String {
    if (operator != '+' && operator != '-') return current
    if (current.isEmpty()) return current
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
