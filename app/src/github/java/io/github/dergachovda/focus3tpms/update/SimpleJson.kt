package io.github.dergachovda.focus3tpms.update

internal sealed interface JsonValue {
    data class Obj(val entries: Map<String, JsonValue>) : JsonValue {
        fun string(key: String): String? = (entries[key] as? Str)?.value
        fun bool(key: String): Boolean? = (entries[key] as? Bool)?.value
        fun array(key: String): List<JsonValue>? = (entries[key] as? Arr)?.items
    }

    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

internal class SimpleJsonParser(private val input: String) {
    private var pos = 0

    fun parse(): JsonValue {
        skipWhitespace()
        val value = parseValue()
        skipWhitespace()
        if (pos < input.length) {
            throw IllegalArgumentException("Unexpected trailing character at position $pos")
        }
        return value
    }

    private fun parseValue(): JsonValue {
        skipWhitespace()
        if (pos >= input.length) {
            throw IllegalArgumentException("Unexpected end of JSON")
        }
        return when (val ch = input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> JsonValue.Str(parseString())
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos")
        }
    }

    private fun parseObject(): JsonValue.Obj {
        expect('{')
        skipWhitespace()
        val map = linkedMapOf<String, JsonValue>()
        if (peek() == '}') {
            pos++
            return JsonValue.Obj(map)
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return JsonValue.Obj(map)
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at position $pos")
            }
        }
    }

    private fun parseArray(): JsonValue.Arr {
        expect('[')
        skipWhitespace()
        val list = mutableListOf<JsonValue>()
        if (peek() == ']') {
            pos++
            return JsonValue.Arr(list)
        }
        while (true) {
            list += parseValue()
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return JsonValue.Arr(list)
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at position $pos")
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) {
                        throw IllegalArgumentException("Unterminated escape sequence")
                    }
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) {
                                throw IllegalArgumentException("Invalid unicode escape")
                            }
                            val hex = input.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseBoolean(): JsonValue.Bool {
        return if (input.startsWith("true", pos)) {
            pos += 4
            JsonValue.Bool(true)
        } else if (input.startsWith("false", pos)) {
            pos += 5
            JsonValue.Bool(false)
        } else {
            throw IllegalArgumentException("Invalid boolean at position $pos")
        }
    }

    private fun parseNull(): JsonValue.Null {
        if (input.startsWith("null", pos)) {
            pos += 4
            return JsonValue.Null
        }
        throw IllegalArgumentException("Invalid null at position $pos")
    }

    private fun parseNumber(): JsonValue.Num {
        val start = pos
        if (peek() == '-') pos++
        while (pos < input.length && input[pos].isDigit()) pos++
        if (pos < input.length && input[pos] == '.') {
            pos++
            while (pos < input.length && input[pos].isDigit()) pos++
        }
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            while (pos < input.length && input[pos].isDigit()) pos++
        }
        val num = input.substring(start, pos).toDoubleOrNull()
            ?: throw IllegalArgumentException("Invalid number at position $start")
        return JsonValue.Num(num)
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) {
            pos++
        }
    }

    private fun peek(): Char? = if (pos < input.length) input[pos] else null

    private fun expect(expected: Char) {
        if (pos >= input.length || input[pos] != expected) {
            throw IllegalArgumentException("Expected '$expected' at position $pos")
        }
        pos++
    }
}
