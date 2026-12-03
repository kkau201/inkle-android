package com.kaylakautai.inkle.ui.session.catchup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The reply as the AI writes it (and as it is kept in the device cache). */
@Serializable
private data class ChapterReplyDto(
    val matchedChapter: String? = null,
    val chapterEndPercent: Int? = null,
    val confidence: String = "",
    val summary: String = "",
    val latestEventPercent: Int? = null
)

private val json = Json {
    // The AI may add fields, and a model sometimes wraps numbers or leaves quotes off.
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Reads the AI's structured reply. Anything that isn't a JSON object of the expected shape throws,
 * which the sheet shows as "couldn't get a summary". A confidence that isn't clearly "high" is low.
 */
internal fun parseChapterReply(text: String): ChapterReply {
    val dto = json.decodeFromString<ChapterReplyDto>(text.trim())
    return ChapterReply(
        matchedChapter = dto.matchedChapter,
        chapterEndPercent = dto.chapterEndPercent,
        confidence = if (dto.confidence.trim().equals("high", ignoreCase = true)) RecapConfidence.HIGH else RecapConfidence.LOW,
        summary = dto.summary,
        latestEventPercent = dto.latestEventPercent
    )
}

/** [reply] as JSON, to be read back by [parseChapterReply]. */
internal fun ChapterReply.toJson(): String = json.encodeToString(
    ChapterReplyDto.serializer(),
    ChapterReplyDto(
        matchedChapter = matchedChapter,
        chapterEndPercent = chapterEndPercent,
        confidence = if (confidence == RecapConfidence.HIGH) "high" else "low",
        summary = summary,
        latestEventPercent = latestEventPercent
    )
)
