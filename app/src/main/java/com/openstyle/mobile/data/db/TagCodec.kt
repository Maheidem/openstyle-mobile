package com.openstyle.mobile.data.db

/**
 * Dependency-free JSON codec for recording tag lists stored in Room (`tagsJson`).
 * Schema: ["Trabalho","Produto"]
 */
object TagCodec {
    fun normalize(raw: String): String? {
        val cleaned = raw
            .trim()
            .trimStart('#')
            .trim()
            .replace(Regex("\\s+"), " ")
        return cleaned.ifEmpty { null }
    }

    fun normalizeList(tags: List<String>): List<String> {
        if (tags.isEmpty()) return emptyList()
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>(tags.size)
        for (raw in tags) {
            val normalized = normalize(raw) ?: continue
            val key = normalized.lowercase()
            if (seen.add(key)) {
                result.add(normalized)
            }
        }
        return result
    }

    fun encode(tags: List<String>): String {
        val normalized = normalizeList(tags)
        if (normalized.isEmpty()) return "[]"
        val sb = StringBuilder(normalized.size * 16)
        sb.append('[')
        for (i in normalized.indices) {
            if (i > 0) sb.append(',')
            sb.append('"')
            appendEscaped(sb, normalized[i])
            sb.append('"')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decode(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        val s = json.trim()
        if (s.length < 2 || s[0] != '[') return emptyList()

        val rawList = ArrayList<String>()
        var i = 1
        val n = s.length
        while (i < n) {
            i = skipWs(s, i)
            if (i >= n || s[i] == ']') break
            if (s[i] == ',') {
                i++
                continue
            }
            if (s[i] != '"') break
            val (str, nextIdx) = readString(s, i)
            rawList.add(str)
            i = nextIdx
        }
        return normalizeList(rawList)
    }

    private fun appendEscaped(sb: StringBuilder, text: String) {
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
    }

    private fun skipWs(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun readString(s: String, start: Int): Pair<String, Int> {
        if (start >= s.length || s[start] != '"') return "" to start
        val sb = StringBuilder()
        var i = start + 1
        while (i < s.length) {
            val c = s[i++]
            if (c == '"') {
                return sb.toString() to i
            }
            if (c == '\\' && i < s.length) {
                when (val esc = s[i++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (i + 4 <= s.length) {
                            val hex = s.substring(i, i + 4)
                            sb.append(hex.toIntOrNull(16)?.toChar() ?: '?')
                            i += 4
                        }
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString() to i
    }
}
