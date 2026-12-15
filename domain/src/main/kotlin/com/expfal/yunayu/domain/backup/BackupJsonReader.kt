package com.expfal.yunayu.domain.backup

import java.io.Reader

/** 备份 v1 只有根对象、表数组、扁平行和标量。逐行转换，不构建整份 JSON 树。 */
internal class BackupJsonReader(source: Reader) {
    private val input = source.buffered()
    private var next = input.read()

    class Row(private val fields: Map<String, Any?>) {
        fun string(key: String): String = stringOrNull(key) ?: invalid(key)
        fun long(key: String): Long = longOrNull(key) ?: invalid(key)
        fun stringOrNull(key: String): String? = scalar(key)
        fun longOrNull(key: String): Long? = scalar(key)
        fun string(key: String, default: String): String = if (key in fields) string(key) else default
        fun long(key: String, default: Long): Long = if (key in fields) long(key) else default
        fun bool(key: String, default: Boolean): Boolean =
            if (key in fields) scalar<Boolean>(key) ?: invalid(key) else default

        fun int(key: String, default: Int? = null): Int {
            if (key !in fields && default != null) return default
            val value = long(key)
            require(value in Int.MIN_VALUE..Int.MAX_VALUE) { "整数超出范围：$key" }
            return value.toInt()
        }

        private inline fun <reified T> scalar(key: String): T? {
            val value = fields[key] ?: return null
            return value as? T ?: invalid(key)
        }

        private fun invalid(key: String): Nothing = throw IllegalArgumentException("备份字段缺失或类型有误：$key")
    }

    /** 表由调用方按名称读取；其余字段作为标量返回。 */
    fun readRoot(readTable: (String) -> Boolean): Row {
        val root = readObject(readTable)
        skipWhitespace()
        require(next == -1) { "备份末尾存在多余内容" }
        return root
    }

    fun <T> rows(convert: (Row) -> T): List<T> = array { convert(readObject()) }

    fun strings(): Set<String> = array { readString() }.toSet()

    private fun <T> array(item: () -> T): List<T> {
        expect('[')
        val items = mutableListOf<T>()
        if (!take(']')) {
            do {
                skipWhitespace()
                items += item()
            } while (take(','))
            expect(']')
        }
        return items
    }

    private fun readObject(readTable: ((String) -> Boolean)? = null): Row {
        expect('{')
        val fields = mutableMapOf<String, Any?>()
        if (!take('}')) {
            do {
                skipWhitespace()
                val key = readString()
                require(key !in fields) { "备份字段重复：$key" }
                expect(':')
                skipWhitespace()
                fields[key] = if (readTable?.invoke(key) == true) null else readScalar()
            } while (take(','))
            expect('}')
        }
        return Row(fields)
    }

    private fun readScalar(): Any? = when (next) {
        '"'.code -> readString()
        't'.code -> literal("true", true)
        'f'.code -> literal("false", false)
        'n'.code -> literal("null", null)
        else -> readLong()
    }

    private fun readLong(): Long {
        val text = StringBuilder(20)
        if (next == '-'.code) text.append(advance())
        require(next in '0'.code..'9'.code) { "备份需要整数" }
        if (next == '0'.code) {
            advance()
            return 0L
        }
        while (next in '0'.code..'9'.code) {
            require(text.length < 20) { "整数超出范围" }
            text.append(advance())
        }
        return text.toString().toLong()
    }

    private fun readString(): String = buildString {
        expect('"')
        while (true) {
            val ch = advance()
            when (ch) {
                '"' -> return@buildString
                '\\' -> append(readEscape())
                else -> {
                    require(ch >= ' ') { "字符串含未转义的控制字符" }
                    append(ch)
                }
            }
        }
    }

    private fun readEscape(): Char = when (val ch = advance()) {
        '"', '\\', '/' -> ch
        'b' -> '\b'
        'f' -> '\u000c'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            var code = 0
            repeat(4) { code = code * 16 + advance().digitToInt(16) }
            code.toChar()
        }
        else -> throw IllegalArgumentException("无效转义字符")
    }

    private fun literal(text: String, value: Boolean?): Boolean? {
        for (ch in text) require(advance() == ch) { "备份字面量有误" }
        return value
    }

    private fun advance(): Char {
        require(next != -1) { "备份不完整" }
        val ch = next.toChar()
        next = input.read()
        return ch
    }

    private fun skipWhitespace() {
        while (next == 32 || next == 9 || next == 10 || next == 13) advance()
    }

    private fun take(ch: Char): Boolean {
        skipWhitespace()
        if (next != ch.code) return false
        advance()
        return true
    }

    private fun expect(ch: Char) {
        require(take(ch)) { "备份格式有误，缺少 $ch" }
    }
}
