package com.example.data.local

import com.example.data.model.ChatMessage
import com.example.data.model.CompanionMemory
import com.example.data.model.CompanionMemoryCategory
import com.example.data.model.MessageRole
import com.example.data.model.SessionSummary
import com.example.data.model.SinhalaCategory
import com.example.data.model.SinhalaPhraseEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SessionRepository(private val dao: SessionDao) {

    fun observeSessions(): Flow<List<SessionSummary>> =
        dao.observeSessionsWithCounts().map { list ->
            list.map { row ->
                SessionSummary(
                    id = row.id,
                    title = row.title,
                    modelId = row.modelId,
                    startedAtMs = row.startedAtMs,
                    endedAtMs = row.endedAtMs,
                    messageCount = row.messageCount,
                    framesProcessed = row.framesProcessed,
                    resumeToken = row.resumeToken
                )
            }
        }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessage>> =
        dao.observeMessagesForSession(sessionId).map { list ->
            list.map { entity ->
                ChatMessage(
                    id = entity.id,
                    sessionId = entity.sessionId,
                    role = runCatching { MessageRole.valueOf(entity.role) }
                        .getOrDefault(MessageRole.ASSISTANT),
                    content = entity.content,
                    timestampMs = entity.timestampMs,
                    modelId = entity.modelId,
                    isPlaceholder = entity.isPlaceholder,
                    wasInterrupted = entity.wasInterrupted,
                    frameCountAtTurn = entity.frameCountAtTurn
                )
            }
        }

    suspend fun createSession(title: String, modelId: String, resumeToken: String): Long =
        dao.insertSession(
            SessionEntity(
                title = title,
                modelId = modelId,
                resumeToken = resumeToken
            )
        )

    suspend fun appendMessage(message: ChatMessage): Long =
        dao.insertMessage(
            TranscriptEntity(
                sessionId = message.sessionId,
                role = message.role.name,
                content = message.content,
                timestampMs = message.timestampMs,
                modelId = message.modelId,
                isPlaceholder = message.isPlaceholder,
                wasInterrupted = message.wasInterrupted,
                frameCountAtTurn = message.frameCountAtTurn
            )
        )

    suspend fun updateTitle(sessionId: Long, title: String) =
        dao.updateSessionTitle(sessionId, title.take(56))

    suspend fun updateModel(sessionId: Long, modelId: String) =
        dao.updateSessionModel(sessionId, modelId)

    suspend fun updateFrameCount(sessionId: Long, frames: Int) =
        dao.updateSessionFrames(sessionId, frames)

    suspend fun endSession(sessionId: Long) =
        dao.markSessionEnded(sessionId, System.currentTimeMillis())

    suspend fun deleteSession(sessionId: Long) =
        dao.deleteSessionById(sessionId)

    suspend fun clearAllSessions() =
        dao.clearAllSessions()

    fun observeMemories(): Flow<List<CompanionMemory>> =
        dao.observeCompanionMemories().map { list ->
            list.map { row ->
                CompanionMemory(
                    id = row.id,
                    category = runCatching { CompanionMemoryCategory.valueOf(row.category) }
                        .getOrDefault(CompanionMemoryCategory.USER_FACT),
                    content = row.content,
                    importance = row.importance,
                    createdAtMs = row.createdAtMs,
                    lastRecalledAtMs = row.lastRecalledAtMs
                )
            }
        }

    suspend fun getTopMemories(limit: Int = 14): List<CompanionMemory> =
        dao.getTopCompanionMemories(limit).map { row ->
            CompanionMemory(
                id = row.id,
                category = runCatching { CompanionMemoryCategory.valueOf(row.category) }
                    .getOrDefault(CompanionMemoryCategory.USER_FACT),
                content = row.content,
                importance = row.importance,
                createdAtMs = row.createdAtMs,
                lastRecalledAtMs = row.lastRecalledAtMs
            )
        }

    suspend fun saveCompanionMemory(
        category: CompanionMemoryCategory,
        content: String,
        importance: Int = 3
    ): Long? {
        val clean = content.trim().take(220)
        if (clean.isEmpty()) return null
        val existing = dao.getTopCompanionMemories(40)
        val duplicate = existing.firstOrNull {
            it.content.equals(clean, ignoreCase = true) ||
                (clean.length > 16 && it.content.contains(clean, ignoreCase = true))
        }
        if (duplicate != null) {
            dao.touchCompanionMemory(duplicate.id, System.currentTimeMillis())
            return duplicate.id
        }
        val now = System.currentTimeMillis()
        return dao.insertCompanionMemory(
            CompanionMemoryEntity(
                category = category.name,
                content = clean,
                importance = importance.coerceIn(1, 5),
                createdAtMs = now,
                lastRecalledAtMs = now
            )
        )
    }

    suspend fun deleteCompanionMemory(memoryId: Long) =
        dao.deleteCompanionMemoryById(memoryId)

    suspend fun clearAllCompanionMemories() =
        dao.clearAllCompanionMemories()

    fun observeCustomSinhalaPhrases(): Flow<List<SinhalaPhraseEntry>> =
        dao.observeCustomSinhalaPhrases().map { list ->
            list.map { row ->
                SinhalaPhraseEntry(
                    id = "custom_${row.id}",
                    category = SinhalaCategory.CUSTOM,
                    sinhala = row.sinhala,
                    singlish = row.singlish,
                    englishMeaning = row.meaning,
                    pronunciationTip = row.note.ifBlank { "Custom user phrase — speak naturally." },
                    customId = row.id
                )
            }
        }

    suspend fun getCustomSinhalaPhrases(): List<SinhalaPhraseEntry> =
        dao.getAllCustomSinhalaPhrases().map { row ->
            SinhalaPhraseEntry(
                id = "custom_${row.id}",
                category = SinhalaCategory.CUSTOM,
                sinhala = row.sinhala,
                singlish = row.singlish,
                englishMeaning = row.meaning,
                pronunciationTip = row.note.ifBlank { "Custom user phrase — speak naturally." },
                customId = row.id
            )
        }

    suspend fun saveCustomSinhalaPhrase(
        sinhala: String,
        singlish: String,
        meaning: String,
        note: String = ""
    ): Long? {
        val cleanSi = sinhala.trim().take(160)
        val cleanSg = singlish.trim().take(160)
        val cleanMean = meaning.trim().take(160)
        if (cleanSi.isEmpty() && cleanSg.isEmpty()) return null
        return dao.insertCustomSinhalaPhrase(
            CustomSinhalaPhraseEntity(
                sinhala = cleanSi.ifBlank { cleanSg },
                singlish = cleanSg.ifBlank { cleanSi },
                meaning = cleanMean.ifBlank { "Casual Sinhala phrase" },
                note = note.trim().take(180)
            )
        )
    }

    suspend fun deleteCustomSinhalaPhrase(phraseId: Long) =
        dao.deleteCustomSinhalaPhraseById(phraseId)
}
