package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Query(
        """
        SELECT s.id, s.title, s.modelId, s.startedAtMs, s.endedAtMs,
               s.framesProcessed, s.resumeToken,
               COUNT(t.id) AS messageCount
        FROM sessions s
        LEFT JOIN transcripts t ON t.sessionId = s.id
        GROUP BY s.id
        ORDER BY s.startedAtMs DESC
        """
    )
    fun observeSessionsWithCounts(): Flow<List<SessionWithCount>>

    @Query("SELECT * FROM transcripts WHERE sessionId = :sessionId ORDER BY timestampMs ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<TranscriptEntity>>

    @Query("SELECT * FROM sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: TranscriptEntity): Long

    @Query("UPDATE sessions SET title = :title WHERE id = :sessionId")
    suspend fun updateSessionTitle(sessionId: Long, title: String)

    @Query("UPDATE sessions SET modelId = :modelId WHERE id = :sessionId")
    suspend fun updateSessionModel(sessionId: Long, modelId: String)

    @Query("UPDATE sessions SET framesProcessed = :frames WHERE id = :sessionId")
    suspend fun updateSessionFrames(sessionId: Long, frames: Int)

    @Query("UPDATE sessions SET endedAtMs = :endedAtMs WHERE id = :sessionId")
    suspend fun markSessionEnded(sessionId: Long, endedAtMs: Long)

    @Query("UPDATE transcripts SET wasInterrupted = 1, content = :updatedContent WHERE id = :messageId")
    suspend fun markMessageInterrupted(messageId: Long, updatedContent: String)

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("DELETE FROM sessions")
    suspend fun clearAllSessions()

    @Query("SELECT * FROM companion_memories ORDER BY importance DESC, lastRecalledAtMs DESC, createdAtMs DESC")
    fun observeCompanionMemories(): Flow<List<CompanionMemoryEntity>>

    @Query("SELECT * FROM companion_memories ORDER BY importance DESC, lastRecalledAtMs DESC, createdAtMs DESC LIMIT :limit")
    suspend fun getTopCompanionMemories(limit: Int): List<CompanionMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompanionMemory(memory: CompanionMemoryEntity): Long

    @Query("UPDATE companion_memories SET lastRecalledAtMs = :timestampMs WHERE id = :memoryId")
    suspend fun touchCompanionMemory(memoryId: Long, timestampMs: Long)

    @Query("DELETE FROM companion_memories WHERE id = :memoryId")
    suspend fun deleteCompanionMemoryById(memoryId: Long)

    @Query("DELETE FROM companion_memories")
    suspend fun clearAllCompanionMemories()

    @Query("SELECT * FROM custom_sinhala_phrases ORDER BY createdAtMs DESC")
    fun observeCustomSinhalaPhrases(): Flow<List<CustomSinhalaPhraseEntity>>

    @Query("SELECT * FROM custom_sinhala_phrases ORDER BY createdAtMs DESC")
    suspend fun getAllCustomSinhalaPhrases(): List<CustomSinhalaPhraseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomSinhalaPhrase(phrase: CustomSinhalaPhraseEntity): Long

    @Query("DELETE FROM custom_sinhala_phrases WHERE id = :phraseId")
    suspend fun deleteCustomSinhalaPhraseById(phraseId: Long)
}
