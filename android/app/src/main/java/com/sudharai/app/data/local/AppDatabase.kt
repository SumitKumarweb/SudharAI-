package com.sudharai.app.data.local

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

/** Practice questions cached for offline mode (only practice items, which include answers). */
@Entity(tableName = "cached_questions")
data class CachedQuestionEntity(
    @PrimaryKey val questionId: String,
    val topic: String,
    val json: String,
    val cachedAt: Long,
    val attempted: Boolean = false,
)

/** Submissions made while offline; synced by SyncWorker with the same clientSubmissionId. */
@Entity(tableName = "pending_submissions")
data class PendingSubmissionEntity(
    @PrimaryKey val clientSubmissionId: String,
    val json: String,
    val createdAt: Long,
)

/** Mid-test auto-save, written on every answer tap. */
@Entity(tableName = "test_progress")
data class TestProgressEntity(
    @PrimaryKey val key: String,
    val json: String,
    val updatedAt: Long,
)

@Dao
interface StudyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheQuestions(items: List<CachedQuestionEntity>)

    @Query("SELECT * FROM cached_questions WHERE attempted = 0 AND (:topic IS NULL OR topic = :topic) ORDER BY cachedAt DESC LIMIT :limit")
    suspend fun unattempted(topic: String?, limit: Int): List<CachedQuestionEntity>

    @Query("UPDATE cached_questions SET attempted = 1 WHERE questionId IN (:ids)")
    suspend fun markAttempted(ids: List<String>)

    @Query("DELETE FROM cached_questions WHERE cachedAt < :before")
    suspend fun pruneOlderThan(before: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPending(item: PendingSubmissionEntity)

    @Query("SELECT * FROM pending_submissions ORDER BY createdAt")
    suspend fun pending(): List<PendingSubmissionEntity>

    @Query("DELETE FROM pending_submissions WHERE clientSubmissionId = :id")
    suspend fun deletePending(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(item: TestProgressEntity)

    @Query("SELECT * FROM test_progress WHERE `key` = :key")
    suspend fun progress(key: String): TestProgressEntity?

    @Query("DELETE FROM test_progress WHERE `key` = :key")
    suspend fun clearProgress(key: String)

    @Query("DELETE FROM test_progress")
    suspend fun clearAllProgress()

    @Query("DELETE FROM cached_questions")
    suspend fun clearCache()
}

@Database(
    entities = [CachedQuestionEntity::class, PendingSubmissionEntity::class, TestProgressEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "sudharai.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
