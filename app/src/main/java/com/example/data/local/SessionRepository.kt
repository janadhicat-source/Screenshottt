package com.example.data.local

import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.data.model.SessionSummary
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
}
