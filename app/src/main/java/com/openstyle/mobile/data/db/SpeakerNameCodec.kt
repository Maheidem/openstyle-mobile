package com.openstyle.mobile.data.db

/**
 * Dependency-free JSON codec for custom speaker names (`Map<Int, String>`), e.g. `{1: "Mari", 2: "Marcos"}`.
 */
object SpeakerNameCodec {
    fun defaultLabel(speakerId: Int): String = "Falante $speakerId"

    fun displayName(speakerId: Int, names: Map<Int, String>): String {
        val custom = names[speakerId]?.trim()
        return if (!custom.isNullOrEmpty()) custom else defaultLabel(speakerId)
    }

    fun encode(names: Map<Int, String>): String {
        val cleaned = names.entries
            .mapNotNull { (k, v) ->
                val trimmed = v.trim()
                if (k > 0 && trimmed.isNotEmpty()) k to trimmed else null
            }
            .sortedBy { it.first }
        if (cleaned.isEmpty()) return "{}"
        return buildString {
            append('{')
            cleaned.forEachIndexed { idx, (id, name) ->
                if (idx > 0) append(',')
                append('"').append(id).append("\":\"")
                append(escapeJson(name))
                append('"')
            }
            append('}')
        }
    }

    fun decode(json: String?): Map<Int, String> {
        if (json.isNullOrBlank()) return emptyMap()
        val trimmed = json.trim()
        if (trimmed.length < 2 || trimmed.first() != '{' || trimmed.last() != '}') {
            return emptyMap()
        }
        val result = LinkedHashMap<Int, String>()
        var i = 1
        val end = trimmed.length - 1
        while (i < end) {
            while (i < end && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= end) break
            val (keyStr, afterKey) = readJsonString(trimmed, i, end) ?: break
            i = afterKey
            while (i < end && (trimmed[i].isWhitespace() || trimmed[i] == ':')) i++
            if (i >= end) break
            val (valStr, afterVal) = readJsonString(trimmed, i, end) ?: break
            i = afterVal
            val id = keyStr.toIntOrNull()
            val cleanedVal = valStr.trim()
            if (id != null && id > 0 && cleanedVal.isNotEmpty()) {
                result[id] = cleanedVal
            }
        }
        return result
    }

    private fun readJsonString(src: String, start: Int, end: Int): Pair<String, Int>? {
        if (start >= end || src[start] != '"') return null
        val sb = StringBuilder()
        var i = start + 1
        while (i < end) {
            val ch = src[i]
            if (ch == '\\' && i + 1 < end) {
                i++
                when (val esc = src[i]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (i + 4 < end) {
                            val hex = src.substring(i + 1, i + 5)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 4
                            }
                        }
                    }
                    else -> sb.append(esc)
                }
            } else if (ch == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(ch)
            }
            i++
        }
        return null
    }

    private fun escapeJson(value: String): String = buildString(value.length + 4) {
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
