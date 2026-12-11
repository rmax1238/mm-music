package com.lzmhhh.music.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** 统一歌词解析：LRC 时间戳 + base64 嗅探解码 + 酷我 lrclist 转换 */
object LyricParser {
    private val timeRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

    fun parse(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val text = maybeBase64(raw.trim())
        val lines = mutableListOf<LyricLine>()
        for (line in text.lines()) {
            val matches = timeRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val content = line.substringAfterLast("]").trim()
            if (content.isBlank()) continue
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0
                val sec = m.groupValues[2].toLongOrNull() ?: 0
                val frac = m.groupValues[3].let { if (it.isEmpty()) 0 else it.padEnd(3, '0').toLongOrNull() ?: 0 }
                lines.add(LyricLine(min * 60_000 + sec * 1_000 + frac, content))
            }
        }
        return lines.sortedBy { it.startMs }
    }

    fun maybeBase64(s: String): String {
        val t = s.trim()
        // 已是 LRC 文本就不解码
        if (t.contains("[") && timeRegex.containsMatchIn(t)) return t
        return try {
            val cleaned = t.replace("\\s".toRegex(), "")
            if (cleaned.length < 8 || !cleaned.matches(Regex("[A-Za-z0-9+/=]+"))) return t
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            val decoded = String(bytes, Charsets.UTF_8)
            if (decoded.contains("[") || decoded.length > 10) decoded else t
        } catch (_: Exception) {
            t
        }
    }

    fun fromKuwoLrclist(arr: JSONArray?): String {
        if (arr == null) return ""
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val time = o.optDouble("time")
            val text = o.optString("lineLyric")
            if (text.isBlank()) continue
            val ms = if (time > 10000) time.toLong() else (time * 1000).toLong()
            val min = ms / 60000
            val sec = (ms % 60000) / 1000
            val frac = (ms % 1000) / 10
            sb.append("[%02d:%02d.%02d]%s\n".format(min, sec, frac, text))
        }
        return sb.toString()
    }

    /** 当前行下标（二分查找） */
    fun currentIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].startMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}
