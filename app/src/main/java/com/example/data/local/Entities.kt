package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modelId: String,
    val startedAtMs: Long = System.currentTimeMillis(),
    val endedAtMs: Long? = null,
    val framesProcessed: Int = 0,
    val resumeToken: String
)

@Entity(
    tableName = "transcripts",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class TranscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val modelId: String,
    val isPlaceholder: Boolean = false,
    val wasInterrupted: Boolean = false,
    val frameCountAtTurn: Int = 0
)

data class SessionWithCount(
    val id: Long,
    val title: String,
    val modelId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val framesProcessed: Int,
    val resumeToken: String,
    val messageCount: Int
)

@Entity(tableName = "companion_memories")
data class CompanionMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val content: String,
    val importance: Int = 3,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastRecalledAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_sinhala_phrases")
data class CustomSinhalaPhraseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sinhala: String,
    val singlish: String,
    val meaning: String,
    val note: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)
