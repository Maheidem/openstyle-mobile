package com.openstyle.mobile.data.db

import com.openstyle.mobile.asr.WordTimestamp

/**
 * Dependency-free JSON codec for Cohere 2.0's 10 ms [WordTimestamp] lists.
 * Compact schema: [{"s":1480,"e":2010,"w":"Viajantes"}, ...]
 */
object WordTimestampCodec {
    fun encode(words: List<WordTimestamp>): String {
        if (words.isEmpty()) return "[]"
        val sb = StringBuilder(words.size * 28)
        sb.append('[')
        for (i in words.indices) {
            if (i > 0) sb.append(',')
            val w = words[i]
            sb.append("{\"s\":")
            sb.append(w.t0Ms)
            sb.append(",\"e\":")
            sb.append(w.t1Ms)
            sb.append(",\"w\":\"")
            appendEscaped(sb, w.text)
            sb.append("\"}")
        }
        sb.append(']')
        return sb.toString()
    }

    fun decode(json: String?): List<WordTimestamp> {
        if (json.isNullOrBlank()) return emptyList()
        val s = json.trim()
        if (s.length < 2 || s[0] != '[') return emptyList()

        val out = ArrayList<WordTimestamp>()
        var i = 1
        val n = s.length
        while (i < n) {
            i = skipWs(s, i)
            if (i >= n || s[i] == ']') break
            if (s[i] == ',') {
                i++
                continue
            }
            if (s[i] != '{') break
            i++

            var t0 = 0L
            var t1 = 0L
            var text = ""

            while (i < n) {
                i = skipWs(s, i)
                if (i >= n) break
                if (s[i] == '}') {
                    i++
                    break
                }
                if (s[i] == ',') {
                    i++
                    continue
                }
                if (s[i] != '"') break
                val (key, afterKey) = readString(s, i)
                i = skipWs(s, afterKey)
                if (i < n && s[i] == ':') i++
                i = skipWs(s, i)
                when (key) {
                    "s" -> {
                        val (num, nextIdx) = readLong(s, i)
                        t0 = num
                        i = nextIdx
                    }
                    "e" -> {
                        val (num, nextIdx) = readLong(s, i)
                        t1 = num
                        i = nextIdx
                    }
                    "w" -> {
                        val (str, nextIdx) = readString(s, i)
                        text = str
                        i = nextIdx
                    }
                    else -> {
                        i = skipValue(s, i)
                    }
                }
            }

            if (text.isNotEmpty()) {
                out.add(WordTimestamp(t0Ms = t0, t1Ms = maxOf(t0, t1), text = text))
            }
        }
        return out
    }

    /**
     * Binary search for the active word at [positionMs] with a 120 ms tail grace window
     * so visual highlight does not flicker across tight inter-word gaps.
     */
    fun findActiveWordIndex(words: List<WordTimestamp>, positionMs: Long): Int {
        if (words.isEmpty() || positionMs < 0L) return -1
        var lo = 0
        var hi = words.lastIndex
        var candidate = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val w = words[mid]
            if (w.t0Ms <= positionMs) {
                candidate = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (candidate < 0) return -1
        val w = words[candidate]
        val nextStart = if (candidate + 1 < words.size) words[candidate + 1].t0Ms else Long.MAX_VALUE
        val effectiveEnd = minOf(nextStart, w.t1Ms + 120L)
        return if (positionMs in w.t0Ms..effectiveEnd) candidate else -1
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

    private fun readLong(s: String, start: Int): Pair<Long, Int> {
        var i = start
        var neg = false
        if (i < s.length && s[i] == '-') {
            neg = true
            i++
        }
        var value = 0L
        while (i < s.length && s[i] in '0'..'9') {
            value = value * 10L + (s[i] - '0')
            i++
        }
        return (if (neg) -value else value) to i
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

    private fun skipValue(s: String, start: Int): Int {
        if (start >= s.length) return start
        if (s[start] == '"') return readString(s, start).second
        var i = start
        while (i < s.length && s[i] != ',' && s[i] != '}') i++
        return i
    }
}
