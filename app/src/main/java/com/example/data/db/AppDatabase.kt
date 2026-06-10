package com.example.data.db

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val role: String, // "user" or "assistant"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isVoice: Boolean = false,
    val imagePath: String? = null
)

@Entity(tableName = "user_insights")
data class UserInsightEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "saved_solutions")
data class SavedSolutionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val category: String,
    val title: String,
    val problem: String,
    val solutionText: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_tools")
data class CustomToolEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val inputsJson: String, // Stringified list of inputs to dynamically show custom fields
    val instructions: String,
    val category: String = "Utility",
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY timestamp ASC")
    fun getAllChatsFlow(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentChats(limit: Int): List<ChatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: ChatEntity)

    @Query("DELETE FROM chats")
    suspend fun clearHistory()
}

@Dao
interface UserInsightDao {
    @Query("SELECT * FROM user_insights")
    fun getAllInsightsFlow(): Flow<List<UserInsightEntity>>

    @Query("SELECT value FROM user_insights WHERE `key` = :key LIMIT 1")
    suspend fun getInsight(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setInsight(insight: UserInsightEntity)
    
    @Query("DELETE FROM user_insights WHERE `key` = :key")
    suspend fun deleteInsight(key: String)
}

@Dao
interface SavedSolutionDao {
    @Query("SELECT * FROM saved_solutions ORDER BY timestamp DESC")
    fun getAllSolutionsFlow(): Flow<List<SavedSolutionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolution(solution: SavedSolutionEntity)

    @Query("DELETE FROM saved_solutions WHERE id = :id")
    suspend fun deleteSolution(id: Int)
}

@Dao
interface CustomToolDao {
    @Query("SELECT * FROM custom_tools ORDER BY timestamp DESC")
    fun getAllToolsFlow(): Flow<List<CustomToolEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTool(tool: CustomToolEntity)

    @Query("DELETE FROM custom_tools WHERE id = :id")
    suspend fun deleteTool(id: Int)
}

@Database(
    entities = [
        ChatEntity::class, 
        UserInsightEntity::class, 
        SavedSolutionEntity::class, 
        CustomToolEntity::class
    ], 
    version = 3, 
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun userInsightDao(): UserInsightDao
    abstract fun savedSolutionDao(): SavedSolutionDao
    abstract fun customToolDao(): CustomToolDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kamran_khan_db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
