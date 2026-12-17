package com.qdash.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.qdash.data.local.entities.AiChatMessageEntity
import kotlinx.coroutines.flow.Flow

data class AiSessionSummaryEntity(
    val sessionTitle: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val messageCount: Int
)

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages WHERE sessionTitle = :sessionTitle ORDER BY timestamp ASC, id ASC")
    fun getMessagesBySession(sessionTitle: String): Flow<List<AiChatMessageEntity>>

    @Query("SELECT sessionTitle FROM ai_chat_messages GROUP BY sessionTitle ORDER BY MAX(timestamp) DESC, MAX(id) DESC")
    fun getAllSessionTitles(): Flow<List<String>>

    @Query(
        """
        SELECT m.sessionTitle,
               m.message AS lastMessage,
               m.timestamp AS lastTimestamp,
               cnt.messageCount AS messageCount
        FROM ai_chat_messages m
        INNER JOIN (
            SELECT sessionTitle, COUNT(*) AS messageCount
            FROM ai_chat_messages
            GROUP BY sessionTitle
        ) cnt ON cnt.sessionTitle = m.sessionTitle
        WHERE m.id = (
            SELECT m2.id FROM ai_chat_messages m2
            WHERE m2.sessionTitle = m.sessionTitle
            ORDER BY m2.timestamp DESC, m2.id DESC
            LIMIT 1
        )
        ORDER BY m.timestamp DESC, m.id DESC
        """
    )
    fun getAllSessionSummaries(): Flow<List<AiSessionSummaryEntity>>

    @Query("SELECT * FROM ai_chat_messages ORDER BY timestamp ASC, id ASC")
    suspend fun getAllMessagesOnce(): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiChatMessageEntity): Long

    @Query("UPDATE ai_chat_messages SET draftStatus = :status WHERE id = :id")
    suspend fun updateDraftStatus(id: Long, status: String)

    @Query("UPDATE ai_chat_messages SET sessionTitle = :newTitle WHERE sessionTitle = :oldTitle")
    suspend fun renameSession(oldTitle: String, newTitle: String)

    @Query("DELETE FROM ai_chat_messages WHERE sessionTitle = :sessionTitle")
    suspend fun clearHistory(sessionTitle: String)

    @Query("DELETE FROM ai_chat_messages WHERE sessionTitle = :sessionTitle")
    suspend fun deleteSession(sessionTitle: String)

    @Query("DELETE FROM ai_chat_messages")
    suspend fun deleteAllSessions()
}
