package io.github.artcraftandroid.provizadian.engine

/**
 * Dependency-free JSON parser and serializer so engine models & unit tests execute
 * cleanly on plain JVM as well as Android ART without mockable-jar stubs.
 */
class JsonMap(private val map: LinkedHashMap<String, Any?> = linkedMapOf()) {
    fun put(key: String, value: Any?) {
        map[key] = when (value) {
            is JsonMap -> value.raw()
            is JsonList -> value.raw()
            else -> value
        }
    }

    fun raw(): Map<String, Any?> = map

    fun optString(key: String, fallback: String = ""): String =
        (map[key] as? String) ?: fallback

    fun getString(key: String): String =
        (map[key] as? String) ?: error("Missing string '$key'")

    fun optBoolean(key: String, fallback: Boolean = false): Boolean =
        (map[key] as? Boolean) ?: fallback

    fun optInt(key: String, fallback: Int = 0): Int =
        (map[key] as? Number)?.toInt() ?: fallback

    fun optDouble(key: String, fallback: Double = 0.0): Double =
        (map[key] as? Number)?.toDouble() ?: fallback

    fun optJsonMap(key: String): JsonMap? =
        @Suppress("UNCHECKED_CAST")
        (map[key] as? Map<String, Any?>)?.let { JsonMap(LinkedHashMap(it)) }

    fun optJsonList(key: String): JsonList? =
        @Suppress("UNCHECKED_CAST")
        (map[key] as? List<Any?>)?.let { JsonList(ArrayList(it)) }

    override fun toString(): String = MiniJson.stringify(map)
}

class JsonList(private val list: ArrayList<Any?> = arrayListOf()) {
    fun add(value: Any?) {
        list += when (value) {
            is JsonMap -> value.raw()
            is JsonList -> value.raw()
            else -> value
        }
    }

    fun raw(): List<Any?> = list
    val size: Int get() = list.size

    fun getMap(index: Int): JsonMap {
        @Suppress("UNCHECKED_CAST")
        return JsonMap(LinkedHashMap(list[index] as Map<String, Any?>))
    }

    fun getInt(index: Int): Int = (list[index] as Number).toInt()

    fun optString(index: Int, fallback: String = ""): String =
        (list.getOrNull(index) as? String) ?: fallback

    override fun toString(): String = MiniJson.stringify(list)
}

object MiniJson {

    fun parseMap(text: String): JsonMap {
        val parsed = Parser(text).parseValue()
        @Suppress("UNCHECKED_CAST")
        return JsonMap(LinkedHashMap(parsed as Map<String, Any?>))
    }

    fun parseList(text: String): JsonList {
        val parsed = Parser(text).parseValue()
        @Suppress("UNCHECKED_CAST")
        return JsonList(ArrayList(parsed as List<Any?>))
    }

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        writeValue(value, sb)
        return sb.toString()
    }

    private fun writeValue(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(v)
            is Number -> sb.append(v.toString())
            is String -> writeEscaped(v, sb)
            is JsonMap -> writeValue(v.raw(), sb)
            is JsonList -> writeValue(v.raw(), sb)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, mv) in v) {
                    if (!first) sb.append(',')
                    first = false
                    writeEscaped(k.toString(), sb)
                    sb.append(':')
                    writeValue(mv, sb)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                v.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(',')
                    writeValue(item, sb)
                }
                sb.append(']')
            }
            else -> writeEscaped(v.toString(), sb)
        }
    }

    private fun writeEscaped(s: String, sb: StringBuilder) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '$c' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // {
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(peek() == ':') { "Expected ':' at $pos" }
                pos++
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // [
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            require(peek() == '"') { "Expected '\"' at $pos" }
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                            pos += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-+0123456789.eE") pos++
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDouble()
            } else {
                val l = token.toLong()
                if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
            }
        }

        private fun expect(lit: String) {
            require(src.startsWith(lit, pos)) { "Expected '$lit' at $pos" }
            pos += lit.length
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'
    }
}
