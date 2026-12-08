package com.example.mpa_android.data

import com.example.mpa_android.data.local.HomeAITextDao
import com.example.mpa_android.data.local.HomeAITextEntity
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIFeedback
import com.example.mpa_android.model.AIText
import javax.inject.Inject
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** The AI cards on 오늘 that keep their last text between launches. */
enum class HomeAITextKind { ADVICE, PROMPT, SUMMARY }

/** Keeps the last text of each home AI card, one per [HomeAITextKind]. Saving replaces the old one. */
interface HomeAITextStore {
    suspend fun all(): Map<HomeAITextKind, AIText>
    suspend fun save(kind: HomeAITextKind, text: AIText)
}

class InMemoryHomeAITextStore(initial: Map<HomeAITextKind, AIText> = emptyMap()) : HomeAITextStore {
    private val texts = initial.toMutableMap()

    override suspend fun all(): Map<HomeAITextKind, AIText> = texts.toMap()

    override suspend fun save(kind: HomeAITextKind, text: AIText) {
        texts[kind] = text
    }
}

class RoomHomeAITextStore @Inject constructor(private val dao: HomeAITextDao) : HomeAITextStore {

    /** A row this version cannot read is skipped, so the card is written again. */
    override suspend fun all(): Map<HomeAITextKind, AIText> = dao.all().mapNotNull { entity ->
        runCatching { HomeAITextKind.valueOf(entity.kind) to entity.toDomain() }.getOrNull()
    }.toMap()

    override suspend fun save(kind: HomeAITextKind, text: AIText) = dao.upsert(text.toEntity(kind))
}

private fun AIText.toEntity(kind: HomeAITextKind) = HomeAITextEntity(
    kind = kind.name,
    text = text,
    engine = engine.name,
    generatedAt = generatedAt.toString(),
    sourceIds = sourceJournalIds.joinToString(",") { it.toString() },
    feedback = feedback?.name,
)

private fun HomeAITextEntity.toDomain() = AIText(
    text = text,
    engine = AIEngine.valueOf(engine),
    generatedAt = Instant.parse(generatedAt),
    sourceJournalIds = sourceIds.split(",").filter { it.isNotBlank() }.map { Uuid.parse(it) },
    feedback = feedback?.let { AIFeedback.valueOf(it) },
)
