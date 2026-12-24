package com.adrian.assistant.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Insert
    suspend fun insert(record: NotificationRecord)

    @Query("SELECT * FROM notifications ORDER BY receivedAt DESC LIMIT 1")
    fun observeLatest(): Flow<NotificationRecord?>

    @Query("SELECT * FROM notifications ORDER BY receivedAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<NotificationRecord>>

    @Query("SELECT * FROM notifications WHERE packageName IN (:packages) ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun recentFor(packages: List<String>, limit: Int): List<NotificationRecord>

    @Query("SELECT * FROM notifications ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<NotificationRecord>

    @Query("DELETE FROM notifications")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM notifications")
    fun observeCount(): Flow<Int>
}
