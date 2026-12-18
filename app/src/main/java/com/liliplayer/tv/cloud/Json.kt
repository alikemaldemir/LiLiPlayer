package com.liliplayer.tv.cloud

class JsonException(message: String) : Exception(message)

/**
 * Küçük ve katı JSON ayrıştırıcı/yazıcı. Android ve JVM'de aynı davranır, bağımlılık gerektirmez.
 * Nesne -> Map<String, Any?>, dizi -> List<Any?>, sayı -> Long (tam sayıysa) veya Double.
 * Hata iletileri girdinin içeriğini içermez (gizli veri loga/ekrana sızmasın).
 */
object Json {
    private const val MAX_DEPTH = 16

    fun parse(text: String): Any? {
        val reader = Reader(text)
        reader.skip()
        val value = reader.value(0)
        reader.skip()
        if (!reader.done()) throw JsonException("Fazladan veri var.")
        return value
    }

    fun encode(value: Any?): String = StringBuilder().also { write(it, value) }.toString()

    private fun write(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean -> out.append(value.toString())
            is Int, is Long -> out.append(value.toString())
            is Double -> {
                if (value.isNaN() || value.isInfinite()) throw JsonException("Geçersiz sayı.")
                out.append(value.toString())
            }
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value) {
                    if (k !is String) throw JsonException("Anahtar metin olmalı.")
                    if (!first) out.append(',')
                    first = false
                    writeString(out, k)
                    out.append(':')
                    write(out, v)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { i, v ->
                    if (i > 0) out.append(',')
                    write(out, v)
                }
                out.append(']')
            }
            else -> throw JsonException("Desteklenmeyen tür.")
        }
    }

    private fun writeString(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c == '\b' -> out.append("\\b")
                c == '\u000C' -> out.append("\\f")
                c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    private class Reader(private val s: String) {
        private var i = 0

        fun done() = i >= s.length

        fun skip() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun fail(message: String): Nothing = throw JsonException(message)

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("Çok derin yapı.")
            if (done()) fail("Beklenmedik son.")
            val c = s[i]
            return when {
                c == '{' -> obj(depth)
                c == '[' -> arr(depth)
                c == '"' -> str()
                c == 't' -> literal("true", true)
                c == 'f' -> literal("false", false)
                c == 'n' -> literal("null", null)
                c == '-' || c in '0'..'9' -> num()
                else -> fail("Geçersiz karakter.")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!s.startsWith(word, i)) fail("Geçersiz değer.")
            i += word.length
            return result
        }

        private fun obj(depth: Int): Map<String, Any?> {
            i++ // {
            val map = LinkedHashMap<String, Any?>()
            skip()
            if (!done() && s[i] == '}') { i++; return map }
            while (true) {
                skip()
                if (done() || s[i] != '"') fail("Anahtar bekleniyordu.")
                val key = str()
                skip()
                if (done() || s[i] != ':') fail("':' bekleniyordu.")
                i++
                skip()
                map[key] = value(depth + 1)
                skip()
                if (done()) fail("Beklenmedik son.")
                when (s[i++]) {
                    ',' -> Unit
                    '}' -> return map
                    else -> fail("',' veya '}' bekleniyordu.")
                }
            }
        }

        private fun arr(depth: Int): List<Any?> {
            i++ // [
            val list = ArrayList<Any?>()
            skip()
            if (!done() && s[i] == ']') { i++; return list }
            while (true) {
                skip()
                list.add(value(depth + 1))
                skip()
                if (done()) fail("Beklenmedik son.")
                when (s[i++]) {
                    ',' -> Unit
                    ']' -> return list
                    else -> fail("',' veya ']' bekleniyordu.")
                }
            }
        }

        private fun str(): String {
            i++ // açılış tırnağı
            val sb = StringBuilder()
            while (true) {
                if (done()) fail("Kapanmamış metin.")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (done()) fail("Kapanmamış kaçış.")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("Eksik \\u kaçışı.")
                                var code = 0
                                repeat(4) {
                                    val d = Character.digit(s[i + it], 16)
                                    if (d < 0) fail("Geçersiz \\u kaçışı.")
                                    code = code * 16 + d
                                }
                                i += 4
                                sb.append(code.toChar())
                            }
                            else -> fail("Geçersiz kaçış.")
                        }
                    }
                    c < ' ' -> fail("Metinde kontrol karakteri var.")
                    else -> sb.append(c)
                }
            }
        }

        private fun num(): Any {
            val start = i
            if (s[i] == '-') i++
            if (done() || s[i] !in '0'..'9') fail("Geçersiz sayı.")
            if (s[i] == '0') i++ else while (!done() && s[i] in '0'..'9') i++
            var integer = true
            if (!done() && s[i] == '.') {
                integer = false
                i++
                if (done() || s[i] !in '0'..'9') fail("Geçersiz sayı.")
                while (!done() && s[i] in '0'..'9') i++
            }
            if (!done() && (s[i] == 'e' || s[i] == 'E')) {
                integer = false
                i++
                if (!done() && (s[i] == '+' || s[i] == '-')) i++
                if (done() || s[i] !in '0'..'9') fail("Geçersiz sayı.")
                while (!done() && s[i] in '0'..'9') i++
            }
            val token = s.substring(start, i)
            return if (integer) token.toLongOrNull() ?: token.toDouble() else token.toDouble()
        }
    }
}
