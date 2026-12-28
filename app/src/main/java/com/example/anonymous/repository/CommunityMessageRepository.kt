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
import com.example.anonymous.network.model.CommunityMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "community_messages",
    indices = [Index("communityB32"), Index("timestamp")]
)
data class StoredCommunityMessage(
    @PrimaryKey val id: String,
    val senderB32: String,
    val senderName: String,
    val content: String,
    val timestamp: Long,
    val communityB32: String,
    val mediaId: String? = null
)

fun StoredCommunityMessage.toModel(): CommunityMessage = CommunityMessage(
    id, senderB32, senderName, content, timestamp, communityB32, mediaId
)

fun CommunityMessage.toEntity(): StoredCommunityMessage = StoredCommunityMessage(
    id, senderB32, senderName, content, timestamp, communityB32, mediaId
)

@Dao
interface CommunityMessageDao {
    @Query("SELECT * FROM community_messages WHERE communityB32 = :communityB32 ORDER BY timestamp ASC, id ASC")
    fun messagesForCommunityFlow(communityB32: String): Flow<List<StoredCommunityMessage>>

    @Query("SELECT * FROM community_messages WHERE communityB32 = :communityB32 ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesForCommunity(communityB32: String): List<StoredCommunityMessage>

    @Query("SELECT * FROM community_messages ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<StoredCommunityMessage>

    // { it.id }
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: StoredCommunityMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<StoredCommunityMessage>)

    @Query("SELECT COUNT(*) FROM community_messages")
    suspend fun count(): Int

    @Query("DELETE FROM community_messages WHERE communityB32 = :communityB32")
    suspend fun deleteForCommunity(communityB32: String)

    @Query("DELETE FROM community_messages")
    suspend fun clear()
}

@Database(entities = [StoredCommunityMessage::class], version = 1, exportSchema = true)
abstract class CommunityMessageDatabase: RoomDatabase() {
    abstract fun communityMessageDao(): CommunityMessageDao

    companion object {
        @Volatile
        private var instance: CommunityMessageDatabase? = null

        fun getInstance(context: Context): CommunityMessageDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CommunityMessageDatabase::class.java,
                    "community_messages.db"
                ).build().also { instance = it }
            }
        }
    }
}

class CommunityMessageRepository(private val context: Context) {
    private val dao = CommunityMessageDatabase.getInstance(context).communityMessageDao()

    suspend fun addMessage(message: CommunityMessage) {
        dao.insert(message.toEntity())
    }

    suspend fun addMessages(messages: List<CommunityMessage>) {
        dao.insertAll(messages.map { it.toEntity() })
    }

    suspend fun getMessagesForCommunity(communityB32: String): List<CommunityMessage> {
        return dao.getMessagesForCommunity(communityB32).map { it.toModel() }
    }

    fun getMessagesFlow(communityB32: String): Flow<List<CommunityMessage>> {
        return dao.messagesForCommunityFlow(communityB32).map { list -> list.map { it.toModel() } }
    }

    suspend fun deleteForCommunity(communityB32: String) {
        dao.deleteForCommunity(communityB32)
    }

    suspend fun clearAll() {
        dao.clear()
    }
}