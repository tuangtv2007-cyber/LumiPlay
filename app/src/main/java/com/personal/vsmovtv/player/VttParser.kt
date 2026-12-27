package com.personal.vsmovtv.player

import com.personal.vsmovtv.data.api.VsmovApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

object VttParser {

    suspend fun fetchAndParse(url: String, referer: String): List<SubtitleCue> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", VsmovApi.USER_AGENT)
                    .header("Referer", referer)
                    .build()
                val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (body.isBlank()) emptyList() else parse(body)
            } catch (_: Exception) {
                emptyList()
            }
        }

    fun parse(vttContent: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val lines = vttContent.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val timeRegex = Regex("""(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}""")

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (timeRegex.containsMatchIn(line)) {
                val parts = line.split("-->")
                if (parts.size >= 2) {
                    val startMs = parseTimestamp(parts[0].trim())
                    val endMs = parseTimestamp(parts[1].trim().substringBefore(" "))
                    val textBuilder = StringBuilder()
                    i++
                    while (i < lines.size && lines[i].isNotBlank()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                        textBuilder.append(lines[i].trim().replace(Regex("<[^>]*>"), ""))
                        i++
                    }
                    val cleanText = textBuilder.toString().trim()
                    if (cleanText.isNotEmpty() && endMs > startMs) {
                        cues.add(SubtitleCue(startMs, endMs, cleanText))
                    }
                    continue
                }
            }
            i++
        }
        return cues
    }

    fun findActiveText(cues: List<SubtitleCue>, positionMs: Long): String? {
        if (cues.isEmpty()) return null
        // Binary search for fast lookup every 250ms
        var low = 0
        var high = cues.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            when {
                positionMs < cue.startMs -> high = mid - 1
                positionMs > cue.endMs -> low = mid + 1
                else -> return cue.text
            }
        }
        return null
    }

    private fun parseTimestamp(ts: String): Long {
        val clean = ts.replace(',', '.')
        val parts = clean.split(":")
        return try {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val s = (parts[2].toDouble() * 1000).toLong()
                    (h * 3600 + m * 60) * 1000 + s
                }
                2 -> {
                    val m = parts[0].toLong()
                    val s = (parts[1].toDouble() * 1000).toLong()
                    m * 60_000 + s
                }
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }
}
