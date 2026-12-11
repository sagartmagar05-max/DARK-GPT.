package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val sourceLabel: String, // "OFFLINE", "GEMINI AI", "DEVICE"
    val actionType: String? = null, // "CALL", "SMS", "TELEMETRY", "CONTROL", "APP"
    val actionTitle: String? = null,
    val actionPayload: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_shortcuts")
data class VoiceShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val commandText: String,
    val category: String
)

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestampMillis ASC, id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET text = :text WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface VoiceShortcutDao {
    @Query("SELECT * FROM voice_shortcuts ORDER BY id DESC")
    fun observeAll(): Flow<List<VoiceShortcutEntity>>

    @Query("SELECT * FROM voice_shortcuts")
    suspend fun getAllOnce(): List<VoiceShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(shortcut: VoiceShortcutEntity): Long

    @Query("DELETE FROM voice_shortcuts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [ChatMessageEntity::class, VoiceShortcutEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AssistantDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun voiceShortcutDao(): VoiceShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: AssistantDatabase? = null

        fun getInstance(context: Context): AssistantDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AssistantDatabase::class.java,
                    "dark_gpt_assistant.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
