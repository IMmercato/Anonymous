package com.example.anonymous.repository

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.anonymous.network.model.Message
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "messages",
    indices = [Index("senderId"), Index("receiverId"), Index("timestamp")]
)
data class StoredMessage(
    @PrimaryKey val id: String,
    val content: String,
    val encryptedContent: String,
    val mediaId: String? = null,
    val senderId: String,
    val receiverId: String,
    val timestamp: Long,
    val isRead: Boolean,
    val iv: String? = null,
    val authTag: String = " ",
    val version: Int = 1,
    val dhPublicKey: String? = null
)

fun StoredMessage.toModel(): Message = Message(
    id, content, encryptedContent, mediaId, senderId, receiverId, timestamp, isRead, iv, authTag, version, dhPublicKey
)

fun Message.toEntity(): StoredMessage = StoredMessage(
    id, content, encryptedContent, mediaId, senderId, receiverId, timestamp, isRead, iv, authTag, version, dhPublicKey
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE senderId = :contactId OR receiverId = :contactId ORDER BY timestamp ASC, id ASC")
    fun messagesForContactFlow(contactId: String): Flow<List<StoredMessage>>

    @Query("SELECT * FROM messages WHERE senderId = :contactId OR receiverId = :contactId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesForContact(contactId: String): List<StoredMessage>

    @Query("SELECT * FROM messages ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<StoredMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: StoredMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<StoredMessage>)

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun count(): Int

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Database(entities = [StoredMessage::class], version = 1, exportSchema = true)
abstract class MessageDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var instance: MessageDatabase? = null

        fun getInstance(context: Context): MessageDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MessageDatabase::class.java,
                    "messages.db"
                ).build().also { instance = it }
            }
        }
    }
}

class MessageRepository(private val context: Context) {
    private val dao = MessageDatabase.getInstance(context).messageDao()

    suspend fun addMessage(message: Message) {
        dao.insert(message.toEntity())
    }

    suspend fun addMessages(messages: List<Message>) {
        dao.insertAll(messages.map { it.toEntity() })
    }

    suspend fun getMessagesForContact(contactId: String): List<Message> {
        return dao.getMessagesForContact(contactId).map { it.toModel() }
    }

    suspend fun messagesForContactFlow(contactId: String): Flow<List<Message>> {
        return dao.messagesForContactFlow(contactId).map { list -> list.map { it.toModel() } }
    }

    suspend fun clearAll() {
        dao.clear()
    }
}